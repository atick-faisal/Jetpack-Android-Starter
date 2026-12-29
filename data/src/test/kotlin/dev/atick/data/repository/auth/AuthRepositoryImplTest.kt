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

package dev.atick.data.repository.auth

import android.app.Activity
import com.google.common.truth.Truth.assertThat
import dev.atick.core.preferences.model.UserDataPreferences
import dev.atick.core.testing.data.FakeAuthDataSource
import dev.atick.core.testing.data.FakeUserPreferencesDataSource
import dev.atick.firebase.auth.data.AuthDataSource
import dev.atick.firebase.auth.model.AuthUser
import kotlinx.coroutines.test.runTest
import org.junit.Test

class AuthRepositoryImplTest {

    private val preferences = FakeUserPreferencesDataSource()

    @Test
    fun `signing in stores the user profile`() = runTest {
        val repository = repositoryReturning(AuthUser("user-1", "Ada", null))

        val result = repository.signInWithGoogle(Activity())

        assertThat(result.isSuccess).isTrue()
        assertThat(preferences.current.id).isEqualTo("user-1")
    }

    @Test
    fun `dismissing the picker succeeds without storing a profile`() = runTest {
        val repository = repositoryReturning(null)

        val results = listOf(
            repository.signInWithSavedCredentials(Activity()),
            repository.signInWithGoogle(Activity()),
            repository.registerWithGoogle(Activity()),
        )

        assertThat(results.all { it.isSuccess }).isTrue()
        assertThat(preferences.current).isEqualTo(UserDataPreferences())
    }

    private fun repositoryReturning(user: AuthUser?) = AuthRepositoryImpl(
        authDataSource = object : AuthDataSource by FakeAuthDataSource() {
            override suspend fun signInWithSavedCredentials(activity: Activity) = user
            override suspend fun signInWithGoogle(activity: Activity) = user
            override suspend fun registerWithGoogle(activity: Activity) = user
        },
        userPreferencesDataSource = preferences,
    )
}
