package com.streakforces.app.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streakforces.app.domain.model.ThemeMode
import com.streakforces.app.ui.theme.StreakforcesTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.LocalDate

/** The Settings tab with fake state (never the app's real data or settings). */
@RunWith(AndroidJUnit4::class)
class SettingsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val loaded = SettingsUiState(
        isLoading = false,
        theme = ThemeMode.SYSTEM,
        firstDayOfWeek = DayOfWeek.SUNDAY,
        firstDayFromRegion = true,
        archivedCount = 2,
        appVersion = "0.1.0",
    )

    private fun show(state: SettingsUiState = loaded, backup: BackupUi = BackupUi(), actions: SettingsActions = SettingsActions()) {
        compose.setContent { StreakforcesTheme { SettingsScreen(state = state, backup = backup, actions = actions) } }
    }

    private fun option(label: String) = compose.onNode(hasText(label) and isSelectable())

    @Test
    fun showsTheCurrentChoicesAndTheVersion() {
        show()
        compose.onNodeWithText("System default").assertExists()
        compose.onNodeWithText("Sunday (your phone's region)").assertExists()
        compose.onNodeWithText("2 habits").assertExists()
        compose.onNodeWithText("Version 0.1.0").performScrollTo().assertExists()
    }

    @Test
    fun aPickedFirstDayIsShownWithoutTheRegionNote() {
        show(loaded.copy(firstDayOfWeek = DayOfWeek.SATURDAY, firstDayFromRegion = false))
        compose.onNodeWithText("Saturday").assertExists()
        compose.onNodeWithText("(your phone's region)", substring = true).assertDoesNotExist()
    }

    @Test
    fun themeDialogOffersThreeChoicesAndPickingOneClosesIt() {
        var picked: ThemeMode? = null
        var state by mutableStateOf(loaded)
        compose.setContent {
            StreakforcesTheme {
                SettingsScreen(
                    state = state,
                    actions = SettingsActions(onThemeChange = { picked = it; state = state.copy(theme = it) }),
                )
            }
        }
        compose.onNodeWithText("Theme").performClick()
        option("System default").assertIsSelected()
        option("Light").assertExists()
        option("Dark").performClick()

        assertEquals(ThemeMode.DARK, picked)
        option("Light").assertDoesNotExist()
        compose.onNodeWithText("Dark").assertExists()
    }

    @Test
    fun firstDayDialogOffersSaturdaySundayMonday() {
        var picked: DayOfWeek? = null
        show(actions = SettingsActions(onFirstDayChange = { picked = it }))
        compose.onNodeWithText("First day of the week").performClick()
        option("Sunday").assertIsSelected()
        option("Monday").assertExists()
        option("Tuesday").assertDoesNotExist()
        compose.onNodeWithText("Past weeks are regrouped too", substring = true).assertExists()
        option("Saturday").performClick()
        assertEquals(DayOfWeek.SATURDAY, picked)
    }

    @Test
    fun cancellingTheDialogChangesNothing() {
        var picked: DayOfWeek? = null
        show(actions = SettingsActions(onFirstDayChange = { picked = it }))
        compose.onNodeWithText("First day of the week").performClick()
        compose.onNodeWithText("Cancel").performClick()
        option("Saturday").assertDoesNotExist()
        assertEquals(null, picked)
    }

    @Test
    fun exportImportAndArchivedRowsDoTheirThing() {
        var exported = false
        var imported = false
        var archived = false
        show(
            actions = SettingsActions(
                onExport = { exported = true },
                onImport = { imported = true },
                onOpenArchived = { archived = true },
            ),
        )
        compose.onNodeWithText("Export backup").performClick()
        compose.onNodeWithText("Import backup").performClick()
        compose.onNodeWithText("Archived habits").performScrollTo().performClick()
        assertEquals(listOf(true, true, true), listOf(exported, imported, archived))
    }

    @Test
    fun importAsksBeforeReplacingAllData() {
        var confirmed = false
        var cancelled = false
        val backup = BackupUi(pendingImport = ImportPreview(exportedOn = LocalDate.of(2026, 11, 29), habitCount = 5))
        show(backup = backup, actions = SettingsActions(onConfirmImport = { confirmed = true }, onCancelImport = { cancelled = true }))

        compose.onNodeWithText("Replace all data?").assertExists()
        compose.onNodeWithText("backup from Nov 29, 2026 (5 habits)", substring = true).assertExists()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(true, cancelled)
        compose.onNodeWithText("Replace").performClick()
        assertEquals(true, confirmed)
    }

    @Test
    fun aRejectedFileIsExplained() {
        show(backup = BackupUi(message = BackupMessage.Broken))
        compose.onNodeWithText("isn't a Streakforces backup", substring = true).assertExists()
        compose.onNodeWithText("Nothing was changed", substring = true).assertExists()
    }

    @Test
    fun aNewerFileAsksToUpdateTheApp() {
        show(backup = BackupUi(message = BackupMessage.Newer))
        compose.onNodeWithText("newer version of Streakforces", substring = true).assertExists()
    }

    @Test
    fun aSuccessfulImportSaysHowManyHabitsCameBack() {
        show(backup = BackupUi(message = BackupMessage.Imported(1)))
        compose.onNodeWithText("Backup imported: 1 habit.").assertExists()
    }

    @Test
    fun rowsWaitWhileABackupIsBeingWritten() {
        var exported = false
        show(backup = BackupUi(isWorking = true), actions = SettingsActions(onExport = { exported = true }))
        compose.onNodeWithText("Export backup").performClick()
        assertEquals(false, exported)
    }

    @Test
    fun aMessageCountsAsSeenEvenIfSettingsIsLeftWhileItShows() {
        var seen: BackupMessage? = null
        var visible by mutableStateOf(true)
        compose.setContent {
            StreakforcesTheme {
                if (visible) {
                    SettingsScreen(
                        state = loaded,
                        backup = BackupUi(message = BackupMessage.Exported),
                        actions = SettingsActions(onBackupMessageShown = { seen = it }),
                    )
                }
            }
        }
        compose.onNodeWithText("Backup saved.").assertExists()
        visible = false
        compose.waitForIdle()
        assertEquals(BackupMessage.Exported, seen)
    }
}
