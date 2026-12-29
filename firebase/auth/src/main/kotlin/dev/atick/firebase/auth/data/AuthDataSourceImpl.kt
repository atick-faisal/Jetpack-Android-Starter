/*
 * Copyright 2025 Atick Faisal
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.atick.firebase.auth.data

import android.app.Activity
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.GetPasswordOption
import androidx.credentials.PasswordCredential
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import dev.atick.core.di.IoDispatcher
import dev.atick.core.utils.suspendRunCatching
import dev.atick.firebase.auth.config.Config
import dev.atick.firebase.auth.model.AuthUser
import dev.atick.firebase.auth.model.asAuthUser
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/**
 * Implementation of the [AuthDataSource] interface responsible for handling authentication data operations.
 *
 * @param firebaseAuth The Firebase Authentication instance for performing authentication operations.
 * @param credentialManager The [CredentialManager] for handling credential operations.
 * @param ioDispatcher The [CoroutineDispatcher] for executing suspend functions in an IO context.
 */
internal class AuthDataSourceImpl @Inject constructor(
    private val firebaseAuth: FirebaseAuth,
    private val credentialManager: CredentialManager,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : AuthDataSource {

    /**
     * Gets the currently authenticated user, if any.
     *
     * @return The currently authenticated [AuthUser], or null if not signed in.
     */
    override fun getCurrentUser(): AuthUser? = firebaseAuth.currentUser?.run { asAuthUser() }

    /**
     * Look for saved credentials.
     *
     * @param activity The activity instance.
     * @return The authenticated [AuthUser], or null if nothing is saved or the user dismissed the picker.
     */
    override suspend fun signInWithSavedCredentials(activity: Activity): AuthUser? {
        return try {
            signInWithCredentialManager(activity, getSignInRequest())
        } catch (_: NoCredentialException) {
            // The app looks for saved credentials unprompted, so finding none is not an error.
            null
        }
    }

    /**
     * Sign in with an email and password.
     *
     * @param email The user's email address.
     * @param password The user's password.
     * @return The authenticated [AuthUser] upon successful sign-in.
     */
    override suspend fun signInWithEmailAndPassword(
        email: String,
        password: String,
    ): AuthUser {
        return withContext(ioDispatcher) {
            val user = firebaseAuth.signInWithEmailAndPassword(email, password).await().user!!
            user.asAuthUser()
        }
    }

    /**
     * Register a new user with an email and password.
     *
     * @param name The user's name.
     * @param email The user's email address.
     * @param password The user's password.
     * @param activity The activity instance.
     * @return The authenticated [AuthUser] upon successful registration.
     */
    override suspend fun registerWithEmailAndPassword(
        name: String,
        email: String,
        password: String,
        activity: Activity,
    ): AuthUser {
        return withContext(ioDispatcher) {
            val user = firebaseAuth.createUserWithEmailAndPassword(email, password).await().user!!

            // The account exists from here on, so a failure below must not fail the registration:
            // retrying would be rejected because the email is already in use.
            suspendRunCatching {
                user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build())
                    .await()
            }.onFailure { Timber.w(it, "Could not set the display name of the new account") }

            suspendRunCatching {
                credentialManager.createCredential(activity, CreatePasswordRequest(email, password))
            }.onFailure { Timber.w(it, "Password was not saved to Credential Manager") }

            user.asAuthUser()
        }
    }

    /**
     * Sign in with Google.
     *
     * @param activity The activity context.
     * @return The authenticated [AuthUser], or null if the user dismissed the picker.
     */
    override suspend fun signInWithGoogle(activity: Activity): AuthUser? =
        signInWithCredentialManager(activity, getGoogleRequest())

    /**
     * Register with Google.
     *
     * @param activity The activity context.
     * @return The authenticated [AuthUser], or null if the user dismissed the picker.
     */
    override suspend fun registerWithGoogle(activity: Activity): AuthUser? =
        signInWithCredentialManager(activity, getGoogleRequest())

    /**
     * Sign out the currently authenticated user.
     */
    override suspend fun signOut() {
        withContext(ioDispatcher) {
            firebaseAuth.signOut()
        }
    }

    /**
     * Ask the user to pick a credential and sign in to Firebase with it.
     *
     * @param activity The activity instance.
     * @param request The credentials to offer.
     * @return The authenticated [AuthUser], or null if the user dismissed the picker.
     */
    private suspend fun signInWithCredentialManager(
        activity: Activity,
        request: GetCredentialRequest,
    ): AuthUser? {
        return withContext(ioDispatcher) {
            val result = try {
                credentialManager.getCredential(
                    request = request,
                    context = activity,
                )
            } catch (_: GetCredentialCancellationException) {
                // Despite its name this is not a CancellationException; the coroutine is still active.
                return@withContext null
            }
            handleAuthResult(result)
        }
    }

    /**
     * Get the request for credentials the user has already used with this app.
     *
     * @return The [GetCredentialRequest] for saved passwords and authorized Google accounts.
     */
    private fun getSignInRequest(): GetCredentialRequest {
        val getPasswordOption = GetPasswordOption()
        // Offer only Google accounts previously authorized for this app, alongside saved passwords.
        val getGoogleIdOption = GetGoogleIdOption.Builder().setFilterByAuthorizedAccounts(true)
            .setServerClientId(Config.WEB_CLIENT_ID).setAutoSelectEnabled(false).build()
        return GetCredentialRequest
            .Builder()
            .addCredentialOption(getPasswordOption)
            .addCredentialOption(getGoogleIdOption)
            .build()
    }

    /**
     * Get the request behind the "Sign in with Google" and "Sign up with Google" buttons.
     *
     * @return The [GetCredentialRequest] for any Google account on the device.
     */
    private fun getGoogleRequest(): GetCredentialRequest {
        // Include Google accounts that have not previously authorized this app.
        val signInRequestOptions = GetGoogleIdOption.Builder().setFilterByAuthorizedAccounts(false)
            .setServerClientId(Config.WEB_CLIENT_ID).setAutoSelectEnabled(false).build()
        return GetCredentialRequest.Builder().addCredentialOption(signInRequestOptions).build()
    }

    /**
     * Handle the result of Google authentication.
     *
     * @param result The result of Google authentication.
     * @return The authenticated [AuthUser] upon successful authentication.
     */
    private suspend fun handleAuthResult(result: GetCredentialResponse): AuthUser {
        return when (val credential = result.credential) {
            is CustomCredential -> {
                if (credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleIdTokenCredential =
                        GoogleIdTokenCredential.createFrom(credential.data)
                    val googleCredentials =
                        GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)

                    val user = firebaseAuth.signInWithCredential(googleCredentials).await().user!!
                    user.asAuthUser()
                } else {
                    throw Exception(
                        "Something went wrong when signing in with Google",
                    )
                }
            }

            is PasswordCredential -> {
                signInWithEmailAndPassword(
                    email = credential.id,
                    password = credential.password,
                )
            }

            else -> {
                throw Exception(
                    "Something went wrong when signing in",
                )
            }
        }
    }
}
