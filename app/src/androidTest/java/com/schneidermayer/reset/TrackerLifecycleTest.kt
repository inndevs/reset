package com.schneidermayer.reset

import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.schneidermayer.reset.data.ResetDatabase
import com.schneidermayer.reset.data.RoomResetRepository
import com.schneidermayer.reset.domain.Category
import com.schneidermayer.reset.domain.ResetRepository
import com.schneidermayer.reset.domain.TrackerDraft
import com.schneidermayer.reset.widget.WidgetUpdates
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@HiltAndroidTest
@UninstallModules(PersistenceModule::class)
class TrackerLifecycleTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val databaseName = "tracker-lifecycle-${UUID.randomUUID()}.db"
    private val database = Room.databaseBuilder(context, ResetDatabase::class.java, databaseName).build()

    @BindValue @JvmField
    var repository: ResetRepository = RoomResetRepository(database)

    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    @After
    fun removeTestDatabase() {
        database.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun retryAfterFailedReadLoadsDashboardWithoutRestarting() {
        val room = repository
        var firstRead = true
        repository = object : ResetRepository by room {
            override val records = room.records.onStart {
                if (firstRead) {
                    firstRead = false
                    throw android.database.sqlite.SQLiteException("First open failed")
                }
            }
        }
        hilt.inject()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText(label(R.string.data_error))
            compose.onNodeWithText(label(R.string.retry)).performClick()
            waitForText(label(R.string.first_run_title))
            compose.onNodeWithText(label(R.string.data_error)).assertDoesNotExist()
        }
    }

    @Test
    fun creatingTrackerAndRestartingKeepsThePreviousNoteAfterRelaunch() {
        hilt.inject()
        val name = "Evening walk"
        val note = "Kept a reminder for the next period."
        // Not the category the editor falls back to, so a tile that loses its category on the way fails here.
        val category = label(R.string.tracker_cat_caffeine)
        val trackerRow = hasText(name) and hasText(category) and hasClickAction()

        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText(category)
            compose.onNodeWithText(category).performSemanticsAction(SemanticsActions.OnClick)
            compose.onNodeWithText(label(R.string.tracker_editor_name)).performTextReplacement(name)
            // Text replacement can show the keyboard and move the submit buttons during inset animation.
            compose.onNodeWithText(label(R.string.tracker_editor_create))
                .performSemanticsAction(SemanticsActions.OnClick)

            waitForText(label(R.string.your_trackers))
            compose.onNode(trackerRow).performClick()
            compose.onNodeWithText(label(R.string.tracker_restart)).performSemanticsAction(SemanticsActions.OnClick)
            waitForText(label(R.string.tracker_restart_note))
            compose.onNodeWithText(label(R.string.tracker_restart_note)).performTextReplacement(note)
            compose.onNode(
                hasText(label(R.string.tracker_restart)) and hasClickAction() and hasAnyAncestor(isDialog()),
            ).performSemanticsAction(SemanticsActions.OnClick)
            waitForText(label(R.string.session_restarted))
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText(label(R.string.your_trackers))
            compose.onNode(trackerRow).performClick()
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
                .performScrollToNode(hasText(note))
            compose.onNodeWithText(note).assertIsDisplayed()
        }

        val stored = runBlocking { repository.snapshot().single() }
        assertEquals(2, stored.sessions.size)
        assertNotNull(stored.sessions.first().endedAt)
        assertEquals(stored.sessions.first().endedAt, stored.activeSession?.startedAt)
        assertEquals(Category.CAFFEINE, stored.tracker.category)
    }

    @Test
    fun leavingTheEditorWithChangesAsksBeforeDiscardingThem() {
        hilt.inject()

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitForText(label(R.string.tracker_cat_caffeine))
            compose.onNodeWithText(label(R.string.tracker_cat_caffeine)).performSemanticsAction(SemanticsActions.OnClick)
            compose.onNodeWithText(label(R.string.tracker_editor_name)).performTextReplacement("Half a thought")

            // Through the dispatcher: the system back key would only close the keyboard first.
            // Idle first, so the editor has seen the change and taken over the back gesture.
            compose.waitForIdle()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            waitForText(label(R.string.discard_title))
            compose.onNodeWithText(label(R.string.discard_keep)).performClick()
            compose.onNodeWithText(label(R.string.discard_title)).assertDoesNotExist()
            compose.onNodeWithText(label(R.string.tracker_editor_create)).assertExists()

            compose.waitForIdle()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            waitForText(label(R.string.discard_title))
            compose.onNodeWithText(label(R.string.discard_confirm)).performClick()
            waitForText(label(R.string.first_run_title))
        }

        assertTrue(runBlocking { repository.snapshot().isEmpty() })
    }

    @Test
    fun tappingWidgetOpensTheSelectedTracker() {
        hilt.inject()
        val now = Instant.now()
        val first = TrackerDraft(
            name = "First tracker",
            category = Category.CUSTOM,
            icon = "spark",
            color = "#886EFA",
            startedAt = now.minusSeconds(600),
        )
        val selected = runBlocking {
            repository.create(first, now)
            repository.create(first.copy(name = "Selected tracker"), now)
        }
        val widgetIntent = Intent(context, MainActivity::class.java)
            .putExtra(WidgetUpdates.EXTRA_TRACKER_ID, selected.toString())

        ActivityScenario.launch<MainActivity>(widgetIntent).use {
            waitForText(label(R.string.tracker_restart))
            compose.onNodeWithText("Selected tracker").assertIsDisplayed()
            compose.onNodeWithText("First tracker").assertDoesNotExist()
        }
    }

    @Test
    fun scheduledTrackerCanBeDeletedAndSourcesAreInAbout() {
        hilt.inject()
        val name = "Scheduled tracker"
        val now = Instant.now()
        val id = runBlocking {
            repository.create(TrackerDraft(
                name = name,
                category = Category.CUSTOM,
                icon = "spark",
                color = "#886EFA",
                startedAt = now.plusSeconds(86_400),
            ), now)
        }
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(WidgetUpdates.EXTRA_TRACKER_ID, id.toString())

        ActivityScenario.launch<MainActivity>(intent).use {
            waitForText(name)
            // A period that has not begun cannot be restarted.
            compose.onNodeWithText(label(R.string.tracker_restart)).assertDoesNotExist()
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
                .performScrollToNode(hasText(label(R.string.tracker_delete)))
            compose.onNodeWithText(label(R.string.tracker_delete)).performClick()
            compose.onNode(hasText(label(R.string.delete)) and hasAnyAncestor(isDialog())).performClick()

            waitForText(label(R.string.first_run_title))
            assertTrue(runBlocking { repository.snapshot().isEmpty() })

            compose.onNodeWithText(label(R.string.tab_settings)).performClick()
            compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
                .performScrollToNode(hasText(label(R.string.about)))
            compose.onNodeWithText(label(R.string.about)).performClick()
            waitForText(label(R.string.recovery_sources))
            compose.onNodeWithText("WHO — Tobacco cessation").assertIsDisplayed()
        }
    }

    private fun label(@StringRes res: Int) = context.getString(res)

    private fun waitForText(text: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }
}
