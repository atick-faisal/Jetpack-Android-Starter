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

package dev.atick.core.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Checks how long a destination's ViewModel and saved UI state live, which only shows up with a
 * real `NavDisplay` — [NavigatorTest] sees the stacks but not the state attached to them.
 */
@RunWith(RobolectricTestRunner::class)
class NavigationEntriesTest {

    class ScreenViewModel : ViewModel() {
        var cleared = false
            private set

        override fun onCleared() {
            cleared = true
        }
    }

    /** What a screen held the last time it was composed. */
    private class Screen(val viewModel: ScreenViewModel, val savedId: Int)

    @get:Rule
    val composeTestRule = createComposeRule()

    private val screens = mutableMapOf<NavKey, Screen>()
    private lateinit var navigator: Navigator
    private var showGraph by mutableStateOf(true)
    private var nextId = 0

    private fun setContent() = composeTestRule.setContent {
        if (showGraph) {
            val state = rememberNavigationState(
                startKey = RestoreHome,
                topLevelKeys = setOf(RestoreHome, RestoreProfile),
            )
            navigator = remember(state) { Navigator(state) }
            NavDisplay(
                entries = state.toEntries(
                    entryProvider(
                        fallback = { key ->
                            NavEntry(key) {
                                val savedId = rememberSaveable { nextId++ }
                                screens[key] = Screen(viewModel { ScreenViewModel() }, savedId)
                            }
                        },
                    ) {},
                ),
                onBack = {},
            )
        }
    }

    private fun navigate(key: NavKey): Screen {
        composeTestRule.runOnIdle { navigator.navigate(key) }
        composeTestRule.waitForIdle()
        return screens.getValue(key)
    }

    @Test
    fun `a tab keeps its state after returning to the start destination`() {
        setContent()
        navigate(RestoreProfile)
        val before = navigate(RestoreDetail)

        navigate(RestoreHome)
        screens.clear()
        composeTestRule.runOnIdle { navigator.navigate(RestoreProfile) }
        composeTestRule.waitForIdle()

        val after = screens.getValue(RestoreDetail)
        assertThat(after.viewModel).isSameInstanceAs(before.viewModel)
        assertThat(after.savedId).isEqualTo(before.savedId)
        assertThat(before.viewModel.cleared).isFalse()
    }

    @Test
    fun `a popped destination loses its state`() {
        setContent()
        val before = navigate(RestoreDetail)

        composeTestRule.runOnIdle { navigator.goBack() }
        composeTestRule.waitForIdle()
        assertThat(before.viewModel.cleared).isTrue()

        assertThat(navigate(RestoreDetail).savedId).isNotEqualTo(before.savedId)
    }

    @Test
    fun `removing the graph clears the tabs that are not on screen`() {
        // Signing out removes the signed-in graph, and no tab may carry one account's data over
        // to the next.
        setContent()
        val profile = navigate(RestoreProfile)
        navigate(RestoreHome)
        assertThat(profile.viewModel.cleared).isFalse()

        composeTestRule.runOnIdle { showGraph = false }
        composeTestRule.waitForIdle()

        assertThat(profile.viewModel.cleared).isTrue()
    }
}
