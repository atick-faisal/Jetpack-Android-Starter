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

package dev.atick.core.extensions

import android.content.Context
import android.net.Uri
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.IOException
import java.io.InputStream
import kotlin.test.assertFailsWith

@RunWith(RobolectricTestRunner::class)
class ContextExtensionsTest {

    private val context: Context = RuntimeEnvironment.getApplication()
    private val uri = Uri.parse("content://dev.atick.test/file")

    @Test
    fun `getFileFromContentUri copies each pick into its own file`() {
        register("first".byteInputStream())
        val first = context.getFileFromContentUri(uri)
        register("second".byteInputStream())
        val second = context.getFileFromContentUri(uri)

        assertThat(first.readText()).isEqualTo("first")
        assertThat(second.readText()).isEqualTo("second")
    }

    @Test
    fun `getFileFromContentUri leaves nothing behind when the copy fails`() {
        register(
            object : InputStream() {
                override fun read(): Int = throw IOException("disconnected")
            },
        )

        assertFailsWith<IOException> { context.getFileFromContentUri(uri) }

        assertThat(context.cacheDir.listFiles().orEmpty()).isEmpty()
    }

    private fun register(stream: InputStream) {
        shadowOf(context.contentResolver).registerInputStream(uri, stream)
    }
}
