package com.streakforces.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.streakforces.app.R
import com.streakforces.app.domain.calc.CleanTime
import com.streakforces.app.domain.calc.Milestone
import com.streakforces.app.ui.theme.habitColors
import com.streakforces.app.ui.today.QuitHabitRow

/** A Quit habit on Today: icon, name, "X days clean", latest badge, "I slipped" and a ⋮ menu. */
@Composable
fun QuitHabitCard(
    row: QuitHabitRow,
    onSlip: () -> Unit,
    modifier: Modifier = Modifier,
    menu: HabitMenuActions = HabitMenuActions(),
    onOpen: () -> Unit = {},
) {
    val colors = habitColors(row.colorKey)
    // With large text the "I slipped" button moves under the name, so the name keeps its width.
    val stacked = isLargeFont()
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
                    text = cleanText(row.clean),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.main,
                )
                row.latestBadge?.let { BadgeChip(it, modifier = Modifier.padding(top = 4.dp)) }
                if (stacked) SlipButton(onSlip, modifier = Modifier.padding(top = 8.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!stacked) SlipButton(onSlip)
                HabitMenu(habitName = row.name, actions = menu)
            }
        }
    }
}

@Composable
private fun SlipButton(onSlip: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick = onSlip, modifier = modifier) {
        Text(stringResource(R.string.i_slipped))
    }
}

/** "3 days clean"; on the same date as the start or last slip: "Clean since today" (days only, no hours). */
@Composable
fun cleanText(clean: CleanTime): String =
    if (clean.days >= 1) {
        pluralStringResource(R.plurals.clean_days, clean.days.toInt(), clean.days.toInt())
    } else {
        stringResource(R.string.clean_today)
    }

@Composable
fun milestoneLabel(milestone: Milestone): String = stringResource(
    when (milestone) {
        Milestone.DAY_1 -> R.string.milestone_day_1
        Milestone.DAYS_3 -> R.string.milestone_days_3
        Milestone.WEEK_1 -> R.string.milestone_week_1
        Milestone.WEEKS_2 -> R.string.milestone_weeks_2
        Milestone.MONTH_1 -> R.string.milestone_month_1
        Milestone.MONTHS_3 -> R.string.milestone_months_3
        Milestone.MONTHS_6 -> R.string.milestone_months_6
        Milestone.YEAR_1 -> R.string.milestone_year_1
    },
)

@Composable
private fun BadgeChip(milestone: Milestone, modifier: Modifier = Modifier) {
    val label = milestoneLabel(milestone)
    val description = stringResource(R.string.badge_description, label)
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
    ) {
        Text(
            text = "🏅 $label",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}
