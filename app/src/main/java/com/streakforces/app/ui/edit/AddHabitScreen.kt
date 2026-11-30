package com.streakforces.app.ui.edit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.streakforces.app.R
import com.streakforces.app.domain.calc.TimeProblem
import com.streakforces.app.domain.model.Goal
import com.streakforces.app.domain.model.GoalPeriod
import com.streakforces.app.domain.model.HabitType
import com.streakforces.app.ui.components.ArchiveHabitDialog
import com.streakforces.app.ui.components.DateTimeField
import com.streakforces.app.ui.components.DeleteHabitDialog
import com.streakforces.app.ui.components.isLargeFont
import com.streakforces.app.ui.theme.HabitColor
import com.streakforces.app.ui.theme.habitColors
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun AddHabitRoute(viewModel: AddHabitViewModel, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.isSaved) { if (state.isSaved) onClose() }
    AddHabitScreen(
        state = state,
        actions = AddHabitActions(
            onTypeChange = viewModel::setType,
            onNameChange = viewModel::setName,
            onEmojiChange = viewModel::setEmoji,
            onColorChange = viewModel::setColor,
            onPeriodChange = viewModel::setPeriod,
            onStepTimes = viewModel::stepTimes,
            onCleanSinceDateChange = viewModel::setCleanSinceDate,
            onCleanSinceTimeChange = viewModel::setCleanSinceTime,
            onSave = viewModel::save,
            onClose = onClose,
            onArchive = viewModel::archive,
            onDelete = viewModel::delete,
        ),
        modifier = modifier,
    )
}

/** Everything the Add screen can ask for, in one place. */
data class AddHabitActions(
    val onTypeChange: (HabitType) -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onEmojiChange: (String?) -> Unit = {},
    val onColorChange: (String) -> Unit = {},
    val onPeriodChange: (GoalPeriod) -> Unit = {},
    val onStepTimes: (Int) -> Unit = {},
    val onCleanSinceDateChange: (LocalDate) -> Unit = {},
    val onCleanSinceTimeChange: (LocalTime) -> Unit = {},
    val onSave: () -> Unit = {},
    val onClose: () -> Unit = {},
    /** Editing only: archive or delete (each is confirmed in a dialog first). */
    val onArchive: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

@Composable
fun AddHabitScreen(state: AddHabitUiState, actions: AddHabitActions, modifier: Modifier = Modifier) {
    val form = state.form
    Column(modifier = modifier.fillMaxSize().imePadding()) {
        FormTopBar(
            title = stringResource(if (state.isEditing) R.string.edit_habit else R.string.new_habit),
            canSave = state.canSave,
            onClose = actions.onClose,
            onSave = actions.onSave,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
        ) {
            if (state.isLoading) return@Column
            // A habit's type is fixed once it exists (its history only makes sense for that type).
            if (!state.isEditing) TypePicker(type = form.type, onTypeChange = actions.onTypeChange)

            OutlinedTextField(
                value = form.name,
                onValueChange = actions.onNameChange,
                label = { Text(stringResource(R.string.habit_name)) },
                placeholder = {
                    Text(
                        stringResource(
                            if (form.type == HabitType.BUILD) R.string.habit_name_hint else R.string.habit_name_hint_quit,
                        ),
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            SectionTitle(stringResource(R.string.section_icon))
            EmojiPicker(
                selected = form.emoji,
                suggestions = suggestedEmoji(form.type),
                accentKey = form.colorKey,
                onSelect = actions.onEmojiChange,
            )

            SectionTitle(stringResource(R.string.section_color))
            ColorPicker(selectedKey = form.colorKey, onSelect = actions.onColorChange)

            when (form.type) {
                HabitType.BUILD -> {
                    SectionTitle(stringResource(R.string.section_goal))
                    GoalPicker(form = form, onPeriodChange = actions.onPeriodChange, onStepTimes = actions.onStepTimes)
                    if (state.goalChanged) GoalChangeNote(state)
                }
                HabitType.QUIT -> {
                    SectionTitle(stringResource(R.string.section_clean_since))
                    DateTimeField(
                        value = form.cleanSince,
                        today = state.today,
                        onDateChange = actions.onCleanSinceDateChange,
                        onTimeChange = actions.onCleanSinceTimeChange,
                    )
                    Text(
                        text = stringResource(
                            when (state.cleanSinceProblem) {
                                null -> if (state.isEditing) R.string.clean_since_help_edit else R.string.clean_since_help
                                TimeProblem.AFTER_SLIP -> R.string.clean_since_after_slip
                                else -> R.string.time_in_future
                            },
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state.cleanSinceProblem == null) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }

            state.editing?.let { ManageSection(habitName = it.savedName, enabled = !state.isSaving, actions = actions) }
        }
    }
}

/** Editing a goal: when the new goal starts, and whether the streak starts over. */
@Composable
private fun GoalChangeNote(state: AddHabitUiState) {
    val original = state.editing?.originalGoal ?: return
    val text = buildString {
        append(
            stringResource(
                when (original.period) {
                    GoalPeriod.DAY -> R.string.goal_change_day
                    GoalPeriod.WEEK -> R.string.goal_change_week
                    GoalPeriod.MONTH -> R.string.goal_change_month
                },
            ),
        )
        if (state.unitChanged) append(" ").append(stringResource(R.string.goal_change_unit))
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
    }
}

/** Editing: Archive and Delete at the bottom of the form, each confirmed first. */
@Composable
private fun ManageSection(habitName: String, enabled: Boolean, actions: AddHabitActions) {
    var confirm by rememberSaveable { mutableStateOf<String?>(null) }
    SectionTitle(stringResource(R.string.section_manage))
    Text(
        text = stringResource(R.string.manage_help),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.padding(top = 12.dp),
    ) {
        OutlinedButton(onClick = { confirm = CONFIRM_ARCHIVE }, enabled = enabled) {
            Text(stringResource(R.string.action_archive))
        }
        OutlinedButton(
            onClick = { confirm = CONFIRM_DELETE },
            enabled = enabled,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
            Text(stringResource(R.string.action_delete))
        }
    }
    when (confirm) {
        CONFIRM_ARCHIVE -> ArchiveHabitDialog(
            habitName = habitName,
            onConfirm = {
                confirm = null
                actions.onArchive()
            },
            onDismiss = { confirm = null },
        )
        CONFIRM_DELETE -> DeleteHabitDialog(
            habitName = habitName,
            onConfirm = {
                confirm = null
                actions.onDelete()
            },
            onDismiss = { confirm = null },
        )
    }
}

private const val CONFIRM_ARCHIVE = "archive"
private const val CONFIRM_DELETE = "delete"

@Composable
private fun FormTopBar(title: String, canSave: Boolean, onClose: () -> Unit, onSave: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp)
                .semantics { heading() },
        )
        TextButton(onClick = onSave, enabled = canSave, modifier = Modifier.padding(end = 8.dp)) {
            Text(stringResource(R.string.save), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Emoji and color grids: 6 evenly spread cells per row (24 emoji cells, 12 colors). */
private const val GRID_COLUMNS = 6

@Composable
private fun TypePicker(type: HabitType, onTypeChange: (HabitType) -> Unit) {
    val options = listOf(
        HabitType.BUILD to stringResource(R.string.type_build),
        HabitType.QUIT to stringResource(R.string.type_quit),
    )
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (option, label) ->
            SegmentedButton(
                selected = type == option,
                onClick = { onTypeChange(option) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                label = { Text(label, maxLines = 1) },
            )
        }
    }
    Text(
        text = stringResource(if (type == HabitType.BUILD) R.string.type_build_help else R.string.type_quit_help),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, bottom = 20.dp),
    )
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(top = 28.dp, bottom = 12.dp)
            .semantics { heading() },
    )
}

@Composable
private fun EmojiPicker(
    selected: String?,
    suggestions: List<String>,
    accentKey: String,
    onSelect: (String?) -> Unit,
) {
    val accent = habitColors(accentKey)
    val noIcon = stringResource(R.string.emoji_none)
    FlowRow(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        maxItemsInEachRow = GRID_COLUMNS,
        modifier = Modifier.fillMaxWidth(),
    ) {
        EmojiCell(
            isSelected = selected == null,
            selectedColor = accent.main,
            onClick = { onSelect(null) },
            description = noIcon,
        ) {
            Text("–", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        suggestions.forEach { emoji ->
            EmojiCell(
                isSelected = selected == emoji,
                selectedColor = accent.main,
                onClick = { onSelect(emoji) },
                description = emoji,
            ) {
                Text(emoji, fontSize = 24.sp)
            }
        }
    }

    // A typed emoji that isn't in the grid shows up in this field.
    var custom by rememberSaveable { mutableStateOf(selected?.takeIf { it !in suggestions } ?: "") }
    LaunchedEffect(selected, suggestions) {
        custom = if (selected == null || selected in suggestions) "" else selected
    }
    OutlinedTextField(
        value = custom,
        onValueChange = { text ->
            val emoji = firstGrapheme(text)
            custom = emoji ?: ""
            if (emoji != null) onSelect(emoji)
        },
        label = { Text(stringResource(R.string.emoji_custom)) },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
    )
}

@Composable
private fun EmojiCell(
    isSelected: Boolean,
    selectedColor: Color,
    onClick: () -> Unit,
    description: String,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(
                if (isSelected) Modifier.border(BorderStroke(2.dp, selectedColor), shape) else Modifier,
            )
            .selectable(selected = isSelected, onClick = onClick, role = Role.RadioButton)
            .semantics { contentDescription = description },
    ) {
        content()
    }
}

@Composable
private fun ColorPicker(selectedKey: String, onSelect: (String) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        maxItemsInEachRow = GRID_COLUMNS,
        modifier = Modifier.fillMaxWidth(),
    ) {
        HabitColor.entries.forEach { color ->
            val colors = habitColors(color.key)
            val isSelected = color.key == selectedKey
            val label = stringResource(color.label)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.main)
                    .selectable(selected = isSelected, onClick = { onSelect(color.key) }, role = Role.RadioButton)
                    .semantics { contentDescription = label },
            ) {
                if (isSelected) {
                    Icon(Icons.Filled.Check, contentDescription = null, tint = colors.onMain)
                }
            }
        }
    }
}

@Composable
private fun GoalPicker(form: HabitForm, onPeriodChange: (GoalPeriod) -> Unit, onStepTimes: (Int) -> Unit) {
    val options = listOf(
        GoalPeriod.DAY to stringResource(R.string.goal_every_day),
        GoalPeriod.WEEK to stringResource(R.string.goal_per_week),
        GoalPeriod.MONTH to stringResource(R.string.goal_per_month),
    )
    if (isLargeFont()) {
        // With large text, three buttons side by side would cut "Every day" short, so they become a list.
        Column(modifier = Modifier.fillMaxWidth().selectableGroup()) {
            options.forEach { (period, label) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(selected = form.period == period, role = Role.RadioButton, onClick = { onPeriodChange(period) })
                        .padding(vertical = 6.dp),
                ) {
                    RadioButton(selected = form.period == period, onClick = null)
                    Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
    } else {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (period, label) ->
                SegmentedButton(
                    selected = form.period == period,
                    onClick = { onPeriodChange(period) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    label = { Text(label, maxLines = 1) },
                )
            }
        }
    }

    if (form.period != GoalPeriod.DAY) {
        val range = Goal.timesRange(form.period)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                val fewer = stringResource(R.string.goal_fewer)
                FilledTonalIconButton(
                    onClick = { onStepTimes(-1) },
                    enabled = form.times > range.first,
                    modifier = Modifier.semantics { contentDescription = fewer },
                ) {
                    // There's no "minus" icon in the core icon set, so a minus sign is drawn as text.
                    Text(
                        text = "−",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
                Text(
                    text = goalTimesText(form.period, form.times),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalIconButton(
                    onClick = { onStepTimes(1) },
                    enabled = form.times < range.last,
                ) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.goal_more))
                }
            }
        }
    }

    Spacer(Modifier.height(12.dp))
    Text(
        text = stringResource(
            when (form.period) {
                GoalPeriod.DAY -> R.string.goal_help_every_day
                GoalPeriod.WEEK -> R.string.goal_help_week
                GoalPeriod.MONTH -> R.string.goal_help_month
            },
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun goalTimesText(period: GoalPeriod, times: Int): String = when (period) {
    GoalPeriod.DAY -> stringResource(R.string.goal_every_day)
    GoalPeriod.WEEK -> pluralStringResource(R.plurals.goal_times_week, times, times)
    GoalPeriod.MONTH -> pluralStringResource(R.plurals.goal_times_month, times, times)
}
