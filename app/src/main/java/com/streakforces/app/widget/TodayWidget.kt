package com.streakforces.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.streakforces.app.MainActivity
import com.streakforces.app.R
import com.streakforces.app.StreakforcesApp
import com.streakforces.app.di.AppContainer
import com.streakforces.app.ui.today.QuitHabitRow
import com.streakforces.app.ui.today.TodayHabitRow
import com.streakforces.app.ui.today.formatDayHeader
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/** The "Today" home-screen widget (M9, SPEC.md "Rules added in M9"). */
class TodayWidget : GlanceAppWidget() {

    // Redrawn for each size it's placed at, so narrow widgets can drop the second line.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val container = (context.applicationContext as StreakforcesApp).container
        // Every redraw makes sure the next midnight's refresh is booked (also after a restart).
        MidnightRefresh.schedule(context, container.timeSource)
        val states = widgetStates(container)
        val initial = states.first()
        provideContent {
            val state by states.collectAsState(initial)
            TodayWidgetContent(state)
        }
    }

    companion object {
        /** Live widget state: habits, settings, and the date (re-read at midnight and on time changes). */
        fun widgetStates(container: AppContainer): Flow<TodayWidgetState> = combine(
            container.habitRepository.observeActiveHabitsWithHistory(),
            container.settings.filterNotNull(),
            container.firstDayOfWeek,
            container.now,
        ) { habits, settings, firstDay, now ->
            TodayWidgetState.build(habits, settings, firstDay, now)
        }
    }
}

/** Below this width each habit shows its name only. */
private val NARROW_WIDTH = 220.dp

@Composable
fun TodayWidgetContent(state: TodayWidgetState) {
    val palette = WidgetPalette(state.theme)
    val openApp = actionStartActivity<MainActivity>()
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(ImageProvider(R.drawable.widget_background), colorFilter = ColorFilter.tint(palette.background))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Header(state, palette, openApp)
        Spacer(GlanceModifier.height(6.dp))
        if (state.isEmpty) {
            EmptyMessage(palette, openApp)
        } else {
            HabitList(state, palette, openApp)
        }
    }
}

@Composable
private fun Header(state: TodayWidgetState, palette: WidgetPalette, openApp: Action) {
    val resources = LocalContext.current.resources
    Column(modifier = GlanceModifier.fillMaxWidth().clickable(openApp)) {
        Text(
            text = formatDayHeader(state.date),
            style = TextStyle(color = palette.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
        if (state.showSummary) {
            Text(
                text = if (state.showCelebration) {
                    resources.getString(R.string.celebration_title)
                } else {
                    resources.getString(R.string.summary_done, state.summary.done, state.summary.total)
                },
                style = TextStyle(
                    color = if (state.showCelebration) palette.primary else palette.onSurfaceVariant,
                    fontSize = 13.sp,
                    fontWeight = if (state.showCelebration) FontWeight.Medium else FontWeight.Normal,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun EmptyMessage(palette: WidgetPalette, openApp: Action) {
    val resources = LocalContext.current.resources
    Column(
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = GlanceModifier.fillMaxSize().clickable(openApp),
    ) {
        Text(
            text = resources.getString(R.string.today_empty_title),
            style = TextStyle(color = palette.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium),
        )
        Text(
            text = resources.getString(R.string.widget_empty),
            style = TextStyle(color = palette.onSurfaceVariant, fontSize = 13.sp),
        )
    }
}

@Composable
private fun HabitList(state: TodayWidgetState, palette: WidgetPalette, openApp: Action) {
    val resources = LocalContext.current.resources
    val showDetails = LocalSize.current.width >= NARROW_WIDTH
    LazyColumn(modifier = GlanceModifier.fillMaxSize()) {
        if (state.showSections) {
            item(itemId = BUILD_TITLE_ID) { SectionTitle(resources.getString(R.string.section_build), palette) }
        }
        items(state.habits, itemId = { it.id }) { row ->
            BuildRow(state, row, palette, showDetails, openApp)
        }
        if (state.showSections) {
            item(itemId = QUIT_TITLE_ID) { SectionTitle(resources.getString(R.string.section_quit), palette) }
        }
        // Negative IDs keep Quit rows apart from Build rows in the list's bookkeeping.
        items(state.quitHabits, itemId = { -it.id }) { row ->
            QuitRow(row, palette, openApp)
        }
    }
}

// Row IDs for the section titles; habit IDs start at 1, so these never clash.
private const val BUILD_TITLE_ID = 0L
private const val QUIT_TITLE_ID = Long.MIN_VALUE

@Composable
private fun SectionTitle(text: String, palette: WidgetPalette) {
    Text(
        text = text,
        style = TextStyle(color = palette.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium),
        modifier = GlanceModifier.padding(top = 6.dp, bottom = 2.dp),
    )
}

@Composable
private fun BuildRow(
    state: TodayWidgetState,
    row: TodayHabitRow,
    palette: WidgetPalette,
    showDetails: Boolean,
    openApp: Action,
) {
    val resources = LocalContext.current.resources
    val colors = palette.habit(row.colorKey)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = GlanceModifier.defaultWeight().clickable(openApp),
        ) {
            Avatar(row.name, row.emoji, colors)
            Spacer(GlanceModifier.width(10.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = row.name,
                    style = TextStyle(color = palette.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
                if (showDetails) {
                    Text(
                        text = resources.widgetSubtitle(row),
                        style = TextStyle(color = palette.onSurfaceVariant, fontSize = 12.sp),
                        maxLines = 1,
                    )
                }
            }
        }
        CheckButton(state, row, colors)
    }
}

@Composable
private fun CheckButton(state: TodayWidgetState, row: TodayHabitRow, colors: HabitColorProviders) {
    val resources = LocalContext.current.resources
    val label = resources.getString(R.string.mark_done, row.name) + ", " +
        resources.getString(if (row.isDone) R.string.state_done else R.string.state_not_done)
    Box(
        contentAlignment = Alignment.Center,
        modifier = GlanceModifier
            .size(48.dp)
            .clickable(
                actionRunCallback<ToggleHabitAction>(
                    actionParametersOf(
                        ToggleHabitAction.HabitId to row.id,
                        ToggleHabitAction.ShownDate to state.date.toEpochDay(),
                        ToggleHabitAction.Done to !row.isDone,
                    ),
                ),
            )
            .semantics { contentDescription = label },
    ) {
        Image(
            provider = ImageProvider(if (row.isDone) R.drawable.widget_check_fill else R.drawable.widget_check_ring),
            contentDescription = null,
            colorFilter = ColorFilter.tint(colors.main),
            modifier = GlanceModifier.size(34.dp),
        )
        if (row.isDone) {
            Image(
                provider = ImageProvider(R.drawable.widget_check_mark),
                contentDescription = null,
                colorFilter = ColorFilter.tint(colors.onMain),
                modifier = GlanceModifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun QuitRow(row: QuitHabitRow, palette: WidgetPalette, openApp: Action) {
    val resources = LocalContext.current.resources
    val colors = palette.habit(row.colorKey)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        // As tall as a Build row (its check button is 48 dp), so the list keeps one rhythm.
        modifier = GlanceModifier.fillMaxWidth().height(52.dp).clickable(openApp),
    ) {
        Avatar(row.name, row.emoji, colors)
        Spacer(GlanceModifier.width(10.dp))
        Text(
            text = row.name,
            style = TextStyle(color = palette.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(
            text = resources.widgetCleanText(row.clean),
            style = TextStyle(color = colors.main, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
    }
}

/** The habit's round icon: its emoji, or the first letter of its name, on its color. */
@Composable
private fun Avatar(name: String, emoji: String?, colors: HabitColorProviders) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = GlanceModifier
            .size(36.dp)
            .background(ImageProvider(R.drawable.widget_check_fill), colorFilter = ColorFilter.tint(colors.container)),
    ) {
        Text(
            text = emoji ?: name.take(1).uppercase(),
            style = TextStyle(
                color = colors.main,
                fontSize = if (emoji != null) 18.sp else 15.sp,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}
