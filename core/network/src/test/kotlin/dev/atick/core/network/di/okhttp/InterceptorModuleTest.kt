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

package dev.atick.core.network.di.okhttp

import com.google.common.truth.Truth.assertThat
import dev.atick.core.network.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import timber.log.Timber

/**
 * Checks that redacted headers and query parameters never reach the log. A second interceptor answers
 * the request, so nothing is sent over the network.
 */
class InterceptorModuleTest {

    private val logs = mutableListOf<String>()
    private val tree = object : Timber.Tree() {
        override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
            logs += message
        }
    }

    @Before
    fun setUp() = Timber.plant(tree)

    @After
    fun tearDown() = Timber.uproot(tree)

    @Test
    fun `redacts credential headers and query parameters in the debug log`() {
        // Release builds log nothing, so there would be nothing to check.
        assumeTrue(BuildConfig.DEBUG)

        val client = OkHttpClient.Builder()
            .addInterceptor(InterceptorModule.provideLoggingInterceptor())
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .header("Set-Cookie", "session=$SECRET")
                    .body("{}".toResponseBody())
                    .build()
            }
            .build()
        val request = Request.Builder()
            .url("https://example.com/?token=$SECRET&access_token=$SECRET&key=$SECRET&api_key=$SECRET&page=2")
            .header("Authorization", "Bearer $SECRET")
            .header("Proxy-Authorization", "Basic $SECRET")
            .header("Cookie", "session=$SECRET")
            .header("X-Api-Key", SECRET)
            .build()

        client.newCall(request).execute().close()

        val log = logs.joinToString("\n")
        assertThat(log).contains("Authorization: ")
        assertThat(log).contains("Proxy-Authorization: ")
        assertThat(log).contains("Cookie: ")
        assertThat(log).contains("Set-Cookie: ")
        assertThat(log).contains("X-Api-Key: ")
        assertThat(log).contains("page=2")
        assertThat(log).doesNotContain(SECRET)
    }

    private companion object {
        const val SECRET = "fake-token"
    }
}
