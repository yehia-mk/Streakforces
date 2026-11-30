package com.streakforces.app.ui.today

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streakforces.app.domain.calc.DayHabitState
import com.streakforces.app.domain.calc.CleanTime
import com.streakforces.app.domain.calc.DaySummary
import com.streakforces.app.domain.calc.Milestone
import com.streakforces.app.domain.calc.Moment
import com.streakforces.app.domain.calc.TimeProblem
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.ui.theme.StreakforcesTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Today screen UI with fake state, so tests never touch the app's real data. */
@RunWith(AndroidJUnit4::class)
class TodayScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val date = LocalDate.of(2026, 11, 28)

    private fun row(
        id: Long,
        name: String,
        isDone: Boolean = false,
        streak: Int = 0,
        progress: RowProgress? = null,
    ) = TodayHabitRow(
        id = id, name = name, emoji = "📚", colorKey = "teal", isDone = isDone,
        streak = streak, streakUnit = if (progress == null) GoalPeriod.DAY else progress.period,
        progress = progress,
    )

    private fun state(rows: List<TodayHabitRow>, selected: LocalDate = date) = TodayUiState(
        today = date,
        selectedDate = selected,
        habits = rows,
        summary = DaySummary.of(rows.map { DayHabitState(it.progress == null, it.isDone) }),
        isLoading = false,
    )

    @Test
    fun emptyStateInvitesToAddAHabit() {
        compose.setContent { StreakforcesTheme { TodayScreen(state(emptyList()), TodayActions()) } }
        compose.onNodeWithText("Saturday, November 28").assertExists()
        compose.onNodeWithText("No habits yet").assertExists()
    }

    @Test
    fun emptyStateButtonOpensTheAddForm() {
        var opened = false
        compose.setContent {
            StreakforcesTheme { TodayScreen(state(emptyList()), TodayActions(onAddHabit = { opened = true })) }
        }
        compose.onNodeWithText("Add your first habit").performClick()
        assertTrue(opened)
    }

    @Test
    fun plusButtonOpensTheAddForm() {
        var opened = false
        compose.setContent {
            StreakforcesTheme { TodayScreen(state(emptyList()), TodayActions(onAddHabit = { opened = true })) }
        }
        compose.onNodeWithContentDescription("Add habit").performClick()
        assertEquals(true, opened)
    }

    @Test
    fun cardsShowStreakAndWeeklyProgress() {
        val rows = listOf(
            row(1, "Read", isDone = true, streak = 12),
            row(2, "Gym", progress = RowProgress(1, 3, GoalPeriod.WEEK, isCurrentPeriod = true)),
            row(3, "Budget", streak = 2, progress = RowProgress(4, 10, GoalPeriod.MONTH, isCurrentPeriod = true)),
        )
        compose.setContent { StreakforcesTheme { TodayScreen(state(rows), TodayActions()) } }

        compose.onNodeWithText("🔥 12 days").assertExists()
        compose.onNodeWithText("Start a streak  ·  1 of 3 this week").assertExists()
        compose.onNodeWithText("🔥 2 months  ·  4 of 10 this month").assertExists()
        compose.onNodeWithText("1 of 1 done. Nice work.").assertExists()
        compose.onNodeWithText("All done for today!").assertExists()
        compose.onNodeWithContentDescription("Mark Read done").assertIsOn()
        compose.onNodeWithContentDescription("Mark Gym done").assertIsOff()
    }

    @Test
    fun tappingTheCheckTogglesTheHabit() {
        compose.setContent {
            var rows by remember { mutableStateOf(listOf(row(1, "Read"))) }
            StreakforcesTheme {
                TodayScreen(
                    state = state(rows),
                    actions = TodayActions(
                        onToggle = { id, done ->
                            rows = rows.map { if (it.id == id) it.copy(isDone = done, streak = if (done) 1 else 0) else it }
                        },
                    ),
                )
            }
        }

        compose.onNodeWithText("0 of 1 done").assertExists()
        compose.onNodeWithText("All done for today!").assertDoesNotExist()

        compose.onNodeWithContentDescription("Mark Read done").performClick()
        compose.onNodeWithContentDescription("Mark Read done").assertIsOn()
        compose.onNodeWithText("🔥 1 day").assertExists()
        compose.onNodeWithText("1 of 1 done. Nice work.").assertExists()
        compose.onNodeWithText("All done for today!").assertExists()

        compose.onNodeWithContentDescription("Mark Read done").performClick()
        compose.onNodeWithContentDescription("Mark Read done").assertIsOff()
        compose.onNodeWithText("Start a streak").assertExists()
    }

    @Test
    fun dateArrowsMoveBetweenDays() {
        compose.setContent {
            var selected by remember { mutableStateOf(date) }
            StreakforcesTheme {
                TodayScreen(
                    state = state(listOf(row(1, "Read")), selected),
                    actions = TodayActions(
                        onPreviousDay = { selected = selected.minusDays(1) },
                        onNextDay = { selected = selected.plusDays(1) },
                        onBackToToday = { selected = date },
                    ),
                )
            }
        }
        compose.onNodeWithContentDescription("Next day").assertIsNotEnabled()

        compose.onNodeWithContentDescription("Previous day").performClick()
        compose.onNodeWithText("Yesterday").assertExists()
        compose.onNodeWithText("Friday, November 27").assertExists()
        compose.onNodeWithContentDescription("Next day").assertIsEnabled()

        compose.onNodeWithContentDescription("Previous day").performClick()
        compose.onNodeWithText("2 days ago").assertExists()

        compose.onNodeWithText("Back to today").performClick()
        compose.onNodeWithText("Saturday, November 28").assertExists()
        compose.onNodeWithText("Back to today").assertDoesNotExist()
    }

    @Test
    fun cannotGoBackMoreThanSevenDays() {
        compose.setContent {
            StreakforcesTheme { TodayScreen(state(emptyList(), date.minusDays(7)), TodayActions()) }
        }
        compose.onNodeWithText("7 days ago").assertExists()
        compose.onNodeWithContentDescription("Previous day").assertIsNotEnabled()
    }

    @Test
    fun noCelebrationOnPastDays() {
        compose.setContent {
            StreakforcesTheme {
                TodayScreen(state(listOf(row(1, "Read", isDone = true)), date.minusDays(1)), TodayActions())
            }
        }
        compose.onNodeWithText("1 of 1 done").assertExists()
        compose.onNodeWithText("All done for today!").assertDoesNotExist()
    }

    // ---- Quit habits (M3) -------------------------------------------------------------------

    private val cairo = ZoneId.of("Africa/Cairo")
    private val start = Instant.parse("2026-11-25T08:00:00Z")

    private fun quitRow(id: Long, name: String, days: Long, elapsed: Duration, badge: Milestone? = null) = QuitHabitRow(
        id = id, name = name, emoji = "🚬", colorKey = "red",
        clean = CleanTime(Moment(start, cairo), days, elapsed),
        cleanSince = start,
        latestBadge = badge,
    )

    @Test
    fun quitCardShowsCleanTimeBadgeAndSlipButton() {
        var slipped: Long? = null
        val rows = listOf(quitRow(7, "Smoking", days = 3, elapsed = Duration.ofHours(74), badge = Milestone.DAYS_3))
        compose.setContent {
            StreakforcesTheme {
                TodayScreen(state(emptyList()).copy(quitHabits = rows), TodayActions(onSlip = { slipped = it }))
            }
        }
        compose.onNodeWithText("No habits yet").assertDoesNotExist()
        compose.onNodeWithText("3 days clean").assertExists()
        compose.onNodeWithContentDescription("Badge: 3 days").assertExists()
        compose.onNodeWithText("Build").assertDoesNotExist() // no section titles with only one kind
        compose.onNodeWithText("I slipped").performClick()
        assertEquals(7L, slipped)
    }

    @Test
    fun cleanTimeOnTheSameDateShowsDaysOnly() {
        val rows = listOf(
            quitRow(1, "Smoking", days = 0, elapsed = Duration.ofMinutes(5 * 60 + 40)),
            quitRow(2, "Sugar", days = 0, elapsed = Duration.ofMinutes(20)),
            quitRow(3, "Scrolling", days = 0, elapsed = Duration.ofSeconds(30)),
            quitRow(4, "Soda", days = 1, elapsed = Duration.ofHours(9)),
        )
        compose.setContent { StreakforcesTheme { TodayScreen(state(emptyList()).copy(quitHabits = rows), TodayActions()) } }
        // No hours or minutes, whatever the time since the slip (owner's choice, 2026-11-28).
        compose.onAllNodesWithText("Clean since today").assertCountEquals(3)
        compose.onNodeWithText("1 day clean").assertExists()
    }

    @Test
    fun bothKindsGetSectionTitles() {
        compose.setContent {
            StreakforcesTheme {
                TodayScreen(
                    state(listOf(row(1, "Read"))).copy(quitHabits = listOf(quitRow(2, "Smoking", 3, Duration.ofDays(3)))),
                    TodayActions(),
                )
            }
        }
        compose.onNodeWithText("Build").assertExists()
        compose.onNodeWithText("Quit").assertExists()
    }

    private fun draft(problem: TimeProblem? = null) = SlipDraft(
        habitId = 2, habitName = "Smoking", at = LocalDateTime.of(2026, 11, 28, 18, 5),
        minDate = LocalDate.of(2026, 11, 25), problem = problem,
    )

    @Test
    fun slipDialogTakesANoteAndSaves() {
        var note = ""
        var saved = false
        compose.setContent {
            var current by remember { mutableStateOf(draft()) }
            StreakforcesTheme {
                TodayScreen(
                    state(emptyList()).copy(slipDraft = current),
                    TodayActions(
                        onSlipNote = { note = it; current = current.copy(note = it) },
                        onSlipSave = { saved = true },
                    ),
                )
            }
        }
        compose.onNodeWithText("Smoking: I slipped").assertExists()
        compose.onNodeWithContentDescription("Date: Today").assertExists()
        compose.onNodeWithText("What triggered it? (optional)").performTextInput("stress")
        assertEquals("stress", note)
        compose.onNodeWithText("Save").performClick()
        assertTrue(saved)
    }

    @Test
    fun slipInTheFutureCannotBeSaved() {
        compose.setContent {
            StreakforcesTheme { TodayScreen(state(emptyList()).copy(slipDraft = draft(TimeProblem.IN_FUTURE)), TodayActions()) }
        }
        compose.onNodeWithText("That time hasn't come yet.").assertExists()
        compose.onNodeWithText("Save").assertIsNotEnabled()
    }

    @Test
    fun slipBeforeTheStartIsExplained() {
        compose.setContent {
            StreakforcesTheme { TodayScreen(state(emptyList()).copy(slipDraft = draft(TimeProblem.BEFORE_START)), TodayActions()) }
        }
        compose.onNodeWithText("That's before you started quitting this habit.").assertExists()
    }

    @Test
    fun freshStartMessageOffersUndo() {
        var undone: Long? = null
        compose.setContent {
            StreakforcesTheme {
                TodayScreen(
                    state(emptyList()).copy(freshStart = FreshStart(slipId = 42, habitName = "Smoking")),
                    TodayActions(onUndoSlip = { undone = it }),
                )
            }
        }
        compose.onNodeWithText("Fresh start. You've got this.").assertExists()
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertEquals(42L, undone)
    }

    // ---- ⋮ menu (M4) --------------------------------------------------------------------------

    @Test
    fun menuOffersEditArchiveAndDelete() {
        val calls = mutableListOf<String>()
        compose.setContent {
            StreakforcesTheme {
                TodayScreen(
                    state = state(listOf(row(1, "Read"), row(2, "Gym"))),
                    actions = TodayActions(
                        onEdit = { calls += "edit $it" },
                        onArchive = { calls += "archive $it" },
                        onDelete = { calls += "delete $it" },
                    ),
                )
            }
        }
        compose.onNodeWithContentDescription("Options for Gym").performClick()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithContentDescription("Options for Read").performClick()
        compose.onNodeWithText("Archive").performClick()
        compose.onNodeWithContentDescription("Options for Read").performClick()
        compose.onNodeWithText("Delete").performClick()
        assertEquals(listOf("edit 2", "archive 1", "delete 1"), calls)
        compose.onNodeWithText("Edit").assertDoesNotExist() // the menu closed
    }

    @Test
    fun deleteDialogNeedsAConfirmation() {
        var confirmed = 0
        var cancelled = 0
        compose.setContent {
            StreakforcesTheme {
                TodayScreen(
                    state = state(listOf(row(1, "Read"))).copy(pendingDelete = PendingDelete(1, "Read")),
                    actions = TodayActions(onDeleteConfirm = { confirmed++ }, onDeleteCancel = { cancelled++ }),
                )
            }
        }
        compose.onNodeWithText("Delete Read?").assertExists()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Delete for good").performClick()
        assertEquals(1 to 1, confirmed to cancelled)
    }

    @Test
    fun archivingShowsAMessageWithUndo() {
        var undone: Long? = null
        compose.setContent {
            StreakforcesTheme {
                TodayScreen(
                    state = state(listOf(row(2, "Gym"))).copy(archived = ArchivedNotice(1, "Read")),
                    actions = TodayActions(onUndoArchive = { undone = it }),
                )
            }
        }
        compose.onNodeWithText("Read archived. Restore it any time in Settings.").assertExists()
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertEquals(1L, undone)
    }

    @Test
    fun tappingACardOpensTheHabitButTheCheckOnlyToggles() {
        val opened = mutableListOf<Long>()
        val toggled = mutableListOf<Long>()
        compose.setContent {
            StreakforcesTheme {
                TodayScreen(
                    state = state(listOf(row(1, "Read"))).copy(quitHabits = listOf(quitRow(5, "Smoking", 3, Duration.ofDays(3)))),
                    actions = TodayActions(onOpen = { opened += it }, onToggle = { id, _ -> toggled += id }),
                )
            }
        }
        compose.onNodeWithText("Read").performClick()
        compose.onNodeWithText("Smoking").performClick()
        compose.onNodeWithContentDescription("Mark Read done").performClick()
        assertEquals(listOf(1L, 5L), opened)
        assertEquals(listOf(1L), toggled)
    }
}
