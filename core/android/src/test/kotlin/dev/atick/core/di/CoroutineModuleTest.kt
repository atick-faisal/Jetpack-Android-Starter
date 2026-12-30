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

package dev.atick.core.di

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class CoroutineModuleTest {

    @Test
    fun `a failed coroutine neither crashes the app nor stops the others`() = runTest {
        // runTest fails on any exception that would reach the thread's default handler.
        val scope = CoroutineModule.providesCoroutineScope(StandardTestDispatcher(testScheduler))
        var otherFinished = false

        scope.launch { throw IOException("offline") }
        scope.launch {
            delay(1.seconds)
            otherFinished = true
        }
        advanceUntilIdle()

        assertThat(otherFinished).isTrue()
    }
}
