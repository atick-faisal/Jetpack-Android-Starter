/*
 * Copyright 2026 Atick Faisal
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
import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.test.core.app.ApplicationProvider
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.common.truth.Truth.assertThat
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertFailsWith

/**
 * Covers what happens when the credential picker returns no credential. Nothing here reaches the
 * Firebase backend; the [FirebaseAuth] instance only satisfies the constructor.
 */
@RunWith(RobolectricTestRunner::class)
class AuthDataSourceImplTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val activity = Robolectric.buildActivity(Activity::class.java).get()
    private val firebaseApp = FirebaseApp.initializeApp(
        context,
        FirebaseOptions.Builder().setApplicationId("test-app").setApiKey("test-key").build(),
        "auth-test",
    )
    private val credentialManager = FailingCredentialManager(CredentialManager.create(context))
    private val dataSource = AuthDataSourceImpl(
        firebaseAuth = FirebaseAuth.getInstance(firebaseApp),
        credentialManager = credentialManager,
        ioDispatcher = Dispatchers.Unconfined,
    )

    @After
    fun tearDown() = firebaseApp.delete()

    @Test
    fun `dismissing the picker returns no user`() = runTest {
        credentialManager.error = GetCredentialCancellationException()

        assertThat(dataSource.signInWithSavedCredentials(activity)).isNull()
        assertThat(dataSource.signInWithGoogle(activity)).isNull()
        assertThat(dataSource.registerWithGoogle(activity)).isNull()
    }

    @Test
    fun `having no saved credentials returns no user`() = runTest {
        credentialManager.error = NoCredentialException()

        assertThat(dataSource.signInWithSavedCredentials(activity)).isNull()
    }

    @Test
    fun `tapping a Google button without a Google account is an error`() = runTest {
        credentialManager.error = NoCredentialException()

        assertFailsWith<NoCredentialException> { dataSource.signInWithGoogle(activity) }
        assertFailsWith<NoCredentialException> { dataSource.registerWithGoogle(activity) }
    }

    @Test
    fun `signInWithGoogle offers every Google account and no passwords`() = runTest {
        credentialManager.error = GetCredentialCancellationException()

        dataSource.signInWithGoogle(activity)

        val option = credentialManager.lastRequest!!.credentialOptions.single() as GetGoogleIdOption
        assertThat(option.filterByAuthorizedAccounts).isFalse()
    }

    private class FailingCredentialManager(
        delegate: CredentialManager,
    ) : CredentialManager by delegate {
        lateinit var error: GetCredentialException
        var lastRequest: GetCredentialRequest? = null

        override suspend fun getCredential(
            context: Context,
            request: GetCredentialRequest,
        ): GetCredentialResponse {
            lastRequest = request
            throw error
        }
    }
}
