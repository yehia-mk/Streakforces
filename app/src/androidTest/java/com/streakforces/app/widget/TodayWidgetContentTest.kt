package com.streakforces.app.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.testing.unit.hasRunCallbackClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasAnyDescendant
import androidx.glance.testing.unit.hasContentDescription
import androidx.glance.testing.unit.hasStartActivityClickAction
import androidx.glance.testing.unit.hasText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.streakforces.app.MainActivity
import com.streakforces.app.domain.calc.CleanTime
import com.streakforces.app.domain.calc.DaySummary
import com.streakforces.app.domain.calc.Moment
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.ThemeMode
import com.streakforces.app.ui.today.QuitHabitRow
import com.streakforces.app.ui.today.RowProgress
import com.streakforces.app.ui.today.TodayHabitRow
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The widget's layout, drawn from fake state (no database, nothing placed on the home screen).
 * The state itself is unit-tested in TodayWidgetStateTest.
 */
@RunWith(AndroidJUnit4::class)
class TodayWidgetContentTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val today = LocalDate.parse("2026-11-30")
    private val wide = DpSize(320.dp, 260.dp)
    private val narrow = DpSize(180.dp, 260.dp)

    private fun row(
        id: Long,
        name: String,
        isDone: Boolean = false,
        streak: Int = 0,
        progress: RowProgress? = null,
    ) = TodayHabitRow(
        id = id,
        name = name,
        emoji = null,
        colorKey = "teal",
        isDone = isDone,
        streak = streak,
        streakUnit = progress?.period ?: GoalPeriod.DAY,
        progress = progress,
    )

    private fun quit(id: Long, name: String, days: Long): QuitHabitRow {
        val since = Moment(Instant.parse("2026-11-27T20:00:00Z"), ZoneId.of("Africa/Cairo"))
        return QuitHabitRow(
            id = id,
            name = name,
            emoji = "🚬",
            colorKey = "red",
            clean = CleanTime(since = since, days = days, elapsed = Duration.ofDays(days)),
            cleanSince = since.at,
            latestBadge = null,
        )
    }

    private fun state(
        habits: List<TodayHabitRow> = emptyList(),
        quitHabits: List<QuitHabitRow> = emptyList(),
        summary: DaySummary = DaySummary.of(emptyList()),
    ) = TodayWidgetState(today, ThemeMode.SYSTEM, habits, quitHabits, summary)

    @Test
    fun showsTheDateTheCountAndEachHabitWithItsCheckButton() = runGlanceAppWidgetUnitTest {
        setContext(context)
        setAppWidgetSize(wide)
        val swim = RowProgress(done = 1, target = 3, period = GoalPeriod.WEEK, isCurrentPeriod = true)
        provideComposable {
            TodayWidgetContent(
                state(
                    habits = listOf(row(1, "Read", isDone = true, streak = 4), row(2, "Swim", progress = swim)),
                    summary = DaySummary(done = 1, total = 1, allEveryDayDone = false),
                ),
            )
        }
        onNode(hasText("Monday, November 30")).assertExists()
        onNode(hasText("1 of 1 done")).assertExists()
        onNode(hasText("Read")).assertExists()
        onNode(hasText("🔥 4 days")).assertExists()
        onNode(hasText("Start a streak  ·  1 of 3 this week")).assertExists()
        // Read is done: its button unticks it. Swim isn't: its button ticks it. Both for today.
        onNode(hasContentDescription("Mark Read done, Done")).assert(
            hasRunCallbackClickAction<ToggleHabitAction>(
                actionParametersOf(
                    ToggleHabitAction.HabitId to 1L,
                    ToggleHabitAction.ShownDate to today.toEpochDay(),
                    ToggleHabitAction.Done to false,
                ),
            ),
        )
        onNode(hasContentDescription("Mark Swim done, Not done")).assert(
            hasRunCallbackClickAction<ToggleHabitAction>(
                actionParametersOf(
                    ToggleHabitAction.HabitId to 2L,
                    ToggleHabitAction.ShownDate to today.toEpochDay(),
                    ToggleHabitAction.Done to true,
                ),
            ),
        )
        // Only one kind of habit: no section titles.
        onNode(hasText("Build")).assertDoesNotExist()
    }

    @Test
    fun narrowWidgetShowsNamesOnly() = runGlanceAppWidgetUnitTest {
        setContext(context)
        setAppWidgetSize(narrow)
        provideComposable {
            TodayWidgetContent(state(habits = listOf(row(1, "Read", streak = 4)), summary = DaySummary(0, 1, false)))
        }
        onNode(hasText("Read")).assertExists()
        onNode(hasText("🔥 4 days")).assertDoesNotExist()
        onNode(hasContentDescription("Mark Read done, Not done")).assertExists()
    }

    @Test
    fun allDoneShowsTheCelebration() = runGlanceAppWidgetUnitTest {
        setContext(context)
        setAppWidgetSize(wide)
        provideComposable {
            TodayWidgetContent(
                state(habits = listOf(row(1, "Read", isDone = true)), summary = DaySummary(1, 1, allEveryDayDone = true)),
            )
        }
        onNode(hasText("All done for today!")).assertExists()
        onNode(hasText("1 of 1 done")).assertDoesNotExist()
    }

    @Test
    fun quitHabitsShowCleanDaysUnderTheirOwnTitle() = runGlanceAppWidgetUnitTest {
        setContext(context)
        setAppWidgetSize(wide)
        provideComposable {
            TodayWidgetContent(
                state(
                    habits = listOf(row(1, "Read")),
                    quitHabits = listOf(quit(2, "Smoking", days = 3), quit(3, "Soda", days = 0)),
                    summary = DaySummary(0, 1, false),
                ),
            )
        }
        onNode(hasText("Build")).assertExists()
        onNode(hasText("Quit")).assertExists()
        onNode(hasText("Smoking")).assertExists()
        onNode(hasText("3 days clean")).assertExists()
        onNode(hasText("Clean since today")).assertExists()
        // No "I slipped" on the widget (SPEC.md M9 rule 2).
        onNode(hasText("I slipped")).assertDoesNotExist()
    }

    @Test
    fun noHabitsOpensTheApp() = runGlanceAppWidgetUnitTest {
        setContext(context)
        setAppWidgetSize(wide)
        provideComposable { TodayWidgetContent(state()) }
        onNode(hasText("No habits yet")).assertExists()
        onNode(hasText("Tap to add one.")).assertExists()
        onNode(hasText("done")).assertDoesNotExist()
        onNode(hasText("Monday, November 30")).assertExists()
    }

    @Test
    fun theHeaderTheNamesAndTheEmptyMessageOpenTheApp() {
        val opensApp = hasStartActivityClickAction<MainActivity>()
        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(wide)
            provideComposable {
                TodayWidgetContent(
                    state(habits = listOf(row(1, "Read")), quitHabits = listOf(quit(2, "Smoking", 3)), summary = DaySummary(0, 1, false)),
                )
            }
            onNode(opensApp and hasAnyDescendant(hasText("Monday, November 30"))).assertExists()
            onNode(opensApp and hasAnyDescendant(hasText("Read"))).assertExists()
            onNode(opensApp and hasAnyDescendant(hasText("Smoking"))).assertExists()
        }
        runGlanceAppWidgetUnitTest {
            setContext(context)
            setAppWidgetSize(wide)
            provideComposable { TodayWidgetContent(state()) }
            onNode(opensApp and hasAnyDescendant(hasText("No habits yet"))).assertExists()
        }
    }
}
