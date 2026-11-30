package com.streakforces.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.streakforces.app.R
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.ui.theme.habitColors
import com.streakforces.app.ui.today.RowProgress
import com.streakforces.app.ui.today.TodayHabitRow

/** A Build habit on Today: icon, name, streak / progress, a big check button and a ⋮ menu. */
@Composable
fun BuildHabitCard(
    row: TodayHabitRow,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    menu: HabitMenuActions = HabitMenuActions(),
    onOpen: () -> Unit = {},
) {
    val colors = habitColors(row.colorKey)
    Card(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(start = 14.dp, end = 0.dp, top = 12.dp, bottom = 12.dp),
        ) {
            HabitAvatar(name = row.name, emoji = row.emoji, colorKey = row.colorKey)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle(row),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // The ⋮ sits right next to the check button, without the usual gap.
            Row(verticalAlignment = Alignment.CenterVertically) {
                CheckButton(
                    isDone = row.isDone,
                    main = colors.main,
                    onMain = colors.onMain,
                    label = stringResource(R.string.mark_done, row.name),
                    onToggle = onToggle,
                )
                HabitMenu(habitName = row.name, actions = menu)
            }
        }
    }
}

/** "🔥 3 weeks  ·  1 of 3 this week"; with large text, each part gets its own line instead. */
@Composable
private fun subtitle(row: TodayHabitRow): String {
    val streak = streakText(row.streak, row.streakUnit)
    val progress = row.progress?.let { progressText(it) }
    return listOfNotNull(streak, progress).joinToString(if (isLargeFont()) "\n" else "  ·  ")
}

@Composable
fun streakText(streak: Int, unit: GoalPeriod): String = when {
    streak <= 0 -> stringResource(R.string.streak_none)
    unit == GoalPeriod.DAY -> pluralStringResource(R.plurals.streak_days, streak, streak)
    unit == GoalPeriod.WEEK -> pluralStringResource(R.plurals.streak_weeks, streak, streak)
    else -> pluralStringResource(R.plurals.streak_months, streak, streak)
}

@Composable
private fun progressText(progress: RowProgress): String {
    val res = when (progress.period) {
        GoalPeriod.WEEK -> if (progress.isCurrentPeriod) R.string.progress_this_week else R.string.progress_that_week
        else -> if (progress.isCurrentPeriod) R.string.progress_this_month else R.string.progress_that_month
    }
    return stringResource(res, progress.done, progress.target)
}

@Composable
private fun CheckButton(
    isDone: Boolean,
    main: Color,
    onMain: Color,
    label: String,
    onToggle: (Boolean) -> Unit,
) {
    val fill by animateColorAsState(if (isDone) main else Color.Transparent, label = "checkFill")
    val scale by animateFloatAsState(
        targetValue = if (isDone) 1f else 0.6f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "checkScale",
    )
    val stateText = stringResource(if (isDone) R.string.state_done else R.string.state_not_done)
    val haptics = LocalHapticFeedback.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .toggleable(value = isDone, role = Role.Checkbox) { done ->
                // A light tick under the finger (only if the phone's touch feedback is on).
                haptics.performHapticFeedback(if (done) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                onToggle(done)
            }
            .semantics {
                contentDescription = label
                stateDescription = stateText
            }
            .padding(4.dp)
            .clip(CircleShape)
            .background(fill)
            .border(2.dp, main, CircleShape),
    ) {
        if (isDone) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = onMain,
                modifier = Modifier.size(28.dp).scale(scale),
            )
        }
    }
}
