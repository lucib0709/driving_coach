package ro.drivingcoach

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runners.model.Statement

// Each test starts with an empty garage database. Synthetic data only; no VIN, address or adapter identity is used.
class GarageUiTest {
    private val compose = createAndroidComposeRule<MainActivity>()

    // Runs before the activity launches, so every test starts from an empty garage.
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

    @Before
    fun openGarage() {
        compose.onNodeWithTag("start").performScrollTo().performClick()
        // The catalog loads asynchronously. Wait for the section heading, which renders once the catalog is ready.
        compose.waitUntil(30_000) { exists(hasText("Add a vehicle")) }
    }

    @Test
    fun pickerCancellationReturnsToTheSameVehicleWithoutStartingSetup() {
        save(catalogId = "generic-obd2", nickname = "Synthetic", engine = null)
        val id = owned().single()
        tap("owned-$id")
        compose.waitUntil(30_000) { exists(hasTestTag("confirm-identity")) }
        tap("confirm-identity")
        tap("adapter-setup")
        compose.onNodeWithTag("connection").assertIsDisplayed()
        compose.onNodeWithTag("close-connection").performScrollTo().performClick()
        compose.waitUntil(30_000) { exists(hasTestTag("catalog")) }
        assertEquals(listOf(id), owned())
    }

    @Test
    fun everySeedAndGenericIsReachable() {
        listOf(
            "audi-a4-b9-2017-20-tdi",
            "volkswagen-golf-v-2009",
            "opel-astra-k-2021-12-turbo",
            "hyundai-santa-fe-cm-2011-22-crdi",
            "dacia-spring-i-2021",
            "generic-obd2",
        ).forEach { id ->
            compose.onNodeWithTag("catalog").performScrollToKey(id)
            compose.onNodeWithTag(id).assertIsDisplayed()
        }
    }

    @Test
    fun unknownEngineStaysUnknownAndGenericReadable() {
        save(catalogId = "generic-obd2", nickname = null, engine = null)
        compose.waitUntil(30_000) { exists(ownedMatcher) }
        compose.onNodeWithTag("catalog").performScrollToNode(hasText("Engine unknown")).assertIsDisplayed()
        compose.onNodeWithTag("catalog").performScrollToNode(hasText("Unknown capability", substring = true)).assertIsDisplayed()
    }

    @Test
    fun cancelingTheEditorSavesNothing() {
        tap("generic-obd2")
        tap("cancel")
        assertFalse("editor still open after cancel: ${snapshot()}", exists(hasTestTag("save")))
        assertEquals(0, owned().size)
    }

    @Test
    fun saveRequiresPrivacyAcknowledgement() {
        tap("generic-obd2")
        tap("save")
        // The list is lazy, so the button can scroll out of the composed window. The editor container is at the top.
        scrollToTop()
        assertTrue("editor closed without a saved vehicle: ${snapshot()}", exists(hasTestTag("editor")))
        // The save outcome is delivered asynchronously, so wait for the message before asserting it.
        compose.waitUntil(30_000) { exists(hasText("Confirm the privacy", substring = true)) }
        compose
            .onNodeWithTag("catalog")
            .performScrollToNode(hasText("Confirm the privacy", substring = true))
            .assertIsDisplayed()
        assertEquals(0, owned().size)
    }

    @Test
    fun vehicleSurvivesRecreation() {
        save(catalogId = "volkswagen-golf-v-2009", nickname = "Golf", engine = "1.9 TDI")
        compose.activityRule.scenario.recreate()
        scrollToTop()
        compose.waitUntil(30_000) { exists(ownedMatcher) }
        compose.onNodeWithText("Golf").assertIsDisplayed()
    }

    @Test
    fun electricSeedShowsSpringNoteAndInapplicablePowertrain() {
        compose.onNodeWithTag("catalog").performScrollToKey("dacia-spring-i-2021")
        compose.onNodeWithText("Electric: combustion-only signals do not apply").assertIsDisplayed()
        compose.onNodeWithText("Series seed year", substring = true).assertIsDisplayed()
    }

    @Test
    fun duplicateNicknamesAreFlagged() {
        save(catalogId = "generic-obd2", nickname = "Work", engine = null)
        save(catalogId = "generic-obd2", nickname = "work", engine = null)
        assertEquals(2, compose.onAllNodes(hasText("Another vehicle already uses this nickname.")).fetchSemanticsNodes().size)
    }

    @Test
    fun editingOneVehicleLeavesTheOtherUnchanged() {
        save(catalogId = "generic-obd2", nickname = "Car A", engine = null)
        save(catalogId = "generic-obd2", nickname = "Car B", engine = null)
        val (first, second) = owned().sorted()
        tap("edit-$first")
        type("nickname", "!")
        tap("privacy")
        assertPrivacyTicked()
        tap("save")
        val closed = runCatching { compose.waitUntil(30_000) { !exists(hasTestTag("save")) } }
        assertTrue("editor still open after save: ${snapshot()}", closed.isSuccess)
        scrollToTop()
        // The vehicle that was not edited keeps its original nickname. IDs are sorted, so either "Car A" or "Car B" was edited.
        assertTrue("edited vehicle missing: ${snapshot()}", exists(hasText("!", substring = true)))
        val untouched = listOf("Car A", "Car B").count { exists(hasText(it, substring = true)) }
        assertEquals("untouched nickname lost: ${snapshot()}", 1, untouched)
    }

    @Test
    fun driverNeedsConsentThenCanBeSelectedAndWithdrawn() {
        save(catalogId = "volkswagen-golf-v-2009", nickname = "Golf", engine = null)
        type("driver-name", "Ana")
        tap("driver-add")
        waitForNode(hasText("Confirm this person's consent to add them."))
        assertFalse(textVisibleAfterScroll("Drive as this person"))
        tap("driver-consent")
        tap("driver-add")
        waitForNode(hasText("Drive as this person"))
        tap("driver-select-" + driverId())
        waitForNode(hasText("Drive without a profile"))
        tap("driver-revoke-" + driverId())
        waitForNode(hasText("No driver profiles yet."))
        assertFalse(textVisibleAfterScroll("Drive without a profile"))
    }

    // Lazy rows appear after an asynchronous reload, so retry the scroll until the node is composed.
    private fun waitForNode(matcher: SemanticsMatcher) {
        compose.waitUntil(30_000) {
            runCatching { compose.onNodeWithTag("catalog").performScrollToNode(matcher) }.isSuccess && exists(matcher)
        }
    }

    private fun textVisibleAfterScroll(text: String): Boolean {
        runCatching { compose.onNodeWithTag("catalog").performScrollToNode(hasText(text)) }
        compose.waitForIdle()
        return exists(hasText(text))
    }

    private fun driverId(): String =
        compose
            .onAllNodes(
                SemanticsMatcher("driver card") {
                    it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("driver-") == true &&
                        it.config
                            .getOrNull(SemanticsProperties.TestTag)
                            ?.removePrefix("driver-")
                            ?.length == 36
                },
            ).fetchSemanticsNodes()
            .first()
            .config
            .getOrNull(SemanticsProperties.TestTag)!!
            .removePrefix("driver-")

    private fun save(
        catalogId: String,
        nickname: String?,
        engine: String?,
    ) {
        compose.onNodeWithTag("catalog").performScrollToKey(catalogId)
        tap(catalogId)
        if (engine != null) type("engine-code", engine)
        if (nickname != null) type("nickname", nickname)
        tap("privacy")
        assertPrivacyTicked()
        tap("save")
        val closed = runCatching { compose.waitUntil(30_000) { !exists(hasTestTag("save")) } }
        assertTrue("editor still open after save: ${snapshot()}", closed.isSuccess)
        scrollToTop()
        val listed = runCatching { compose.waitUntil(30_000) { exists(ownedMatcher) } }
        assertTrue("saved vehicle not listed: ${snapshot()}", listed.isSuccess)
    }

    // The garage is one lazy list. Rows and editor fields outside the viewport are not composed,
    // so every interaction first scrolls the list to the node.
    // Scrolling is applied on a later frame. Waiting for idle keeps the click on the node's settled position.
    private fun tap(tag: String) {
        compose.onNodeWithTag("catalog").performScrollToNode(hasTestTag(tag))
        compose.waitForIdle()
        compose.onNodeWithTag(tag).performClick()
    }

    private fun type(
        tag: String,
        text: String,
    ) {
        compose.onNodeWithTag("catalog").performScrollToNode(hasTestTag(tag))
        compose.waitForIdle()
        // The editable node is the SetText node below the tagged field container, not the container itself.
        val editable = SemanticsMatcher.keyIsDefined(SemanticsActions.SetText)
        val nodes = compose.onAllNodes(editable, useUnmergedTree = true).fetchSemanticsNodes()
        val index =
            nodes.indexOfFirst { node ->
                generateSequence(node) { it.parent }.any { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
            }
        check(index >= 0) { "no editable node under $tag" }
        compose
            .onAllNodes(editable, useUnmergedTree = true)[index]
            .performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(text)) }
    }

    // The owned vehicles sit above the catalog in the same lazy list. Scroll to the top first, or their rows are not composed.
    private fun scrollToTop() {
        compose.onNodeWithTag("catalog").performScrollToIndex(0)
        compose.waitForIdle()
    }

    private fun owned(): List<String> {
        scrollToTop()
        return compose
            .onAllNodes(ownedMatcher)
            .fetchSemanticsNodes()
            .mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag)?.removePrefix("owned-") }
    }

    private fun assertPrivacyTicked() {
        val state =
            compose
                .onNodeWithTag("privacy")
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsProperties.ToggleableState)
        assertTrue("privacy checkbox is not ticked: $state", state == ToggleableState.On)
    }

    // Flat list of every tag and text on screen, so a failure shows what the user would actually see.
    // Only used in failure messages. It scrolls to the top first so a message shown above the viewport is not missed.
    private fun snapshot(): String {
        runCatching { scrollToTop() }
        val out = mutableListOf<String>()

        fun walk(node: SemanticsNode) {
            node.config.getOrNull(SemanticsProperties.TestTag)?.let { out += "tag:$it" }
            node.config.getOrNull(SemanticsProperties.Text)?.let { out += "text:" + it.joinToString("/") { t -> t.text } }
            node.children.forEach(::walk)
        }
        walk(compose.onRoot().fetchSemanticsNode())
        return out.joinToString(" | ").take(6000)
    }

    private fun exists(matcher: SemanticsMatcher): Boolean = compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()

    private val ownedMatcher =
        SemanticsMatcher("owned vehicle tag") { node ->
            node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("owned-") == true
        }
}
