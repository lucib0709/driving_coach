package ro.drivingcoach

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runners.model.Statement

class SmokeTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    // Each test starts from an empty garage. Leftover vehicles push the catalog heading below the fold.
    @get:Rule
    val chain: RuleChain =
        RuleChain
            .outerRule(
                TestRule { base, _ ->
                    object : Statement() {
                        override fun evaluate() {
                            InstrumentationRegistry.getInstrumentation().targetContext.deleteDatabase("coach.db")
                            base.evaluate()
                        }
                    }
                },
            ).around(compose)

    @Test
    fun catalogAndNavigationSurviveRecreation() {
        compose.onNodeWithTag("start").performScrollTo().performClick()
        // The catalog loads asynchronously. Wait for the section heading, which renders once the catalog is ready.
        compose.waitUntil(
            30_000,
        ) {
            compose
                .onAllNodes(
                    androidx.compose.ui.test
                        .hasText("Add a vehicle"),
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        // Owned vehicles sit above the catalog in the same list, so scroll to the seed rather than assume it is composed.
        compose.onNodeWithTag("catalog").performScrollToKey("audi-a4-b9-2017-20-tdi")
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
        compose.waitUntil(30_000) {
            compose
                .onAllNodes(
                    androidx.compose.ui.test
                        .hasText("38 → — → 41 km/h"),
                ).fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithTag("start").performScrollTo().assertIsDisplayed()
    }
}
