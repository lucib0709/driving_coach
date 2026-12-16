package ro.drivingcoach

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import org.junit.Rule
import org.junit.Test

class SmokeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun catalogAndNavigationSurviveRecreation() {
        compose.onNodeWithTag("start").performScrollTo().performClick()
        compose.waitUntil(10000) {
            compose
                .onAllNodes(
                    androidx.compose.ui.test
                        .hasTestTag("audi-a4-b9-2017-20-tdi"),
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNodeWithTag("catalog").performScrollToKey("generic-obd2")
        compose.onNodeWithTag("generic-obd2").performClick()
        compose.onNodeWithTag("HISTORY").performClick()
        compose.activityRule.scenario.recreate()
        compose.onNodeWithTag("HISTORY").assertIsSelected().assertIsDisplayed()
    }

    @Test
    fun syntheticDemoIsIsolated() {
        compose.onNodeWithTag("demo").performScrollTo().performClick()
        compose.onNodeWithTag("synthetic").assertIsDisplayed()
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("start").performScrollTo().assertIsDisplayed()
    }
}
