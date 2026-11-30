package com.streakforces.app.ui.settings

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streakforces.app.ui.theme.StreakforcesTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Archived habits with fake state (never the app's real data). */
@RunWith(AndroidJUnit4::class)
class ArchivedHabitsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val today = LocalDate.of(2026, 11, 28)

    private fun row(id: Long, name: String, archivedOn: LocalDate) =
        ArchivedHabitRow(id = id, name = name, emoji = null, colorKey = "teal", archivedOn = archivedOn)

    @Test
    fun emptyArchiveExplainsItself() {
        compose.setContent {
            StreakforcesTheme {
                ArchivedHabitsScreen(ArchivedHabitsUiState(today = today, isLoading = false), ArchivedHabitsActions())
            }
        }
        compose.onNodeWithText("No archived habits").assertExists()
    }

    @Test
    fun listsArchivedHabitsWithRestoreAndDelete() {
        val calls = mutableListOf<String>()
        val state = ArchivedHabitsUiState(
            today = today,
            habits = listOf(row(1, "Read", today), row(2, "Gym", LocalDate.of(2026, 11, 20))),
            isLoading = false,
        )
        compose.setContent {
            StreakforcesTheme {
                ArchivedHabitsScreen(
                    state,
                    ArchivedHabitsActions(onRestore = { calls += "restore $it" }, onDelete = { calls += "delete $it" }),
                )
            }
        }
        compose.onNodeWithText("Archived today").assertExists()
        compose.onNodeWithText("Archived Fri, Nov 20").assertExists()
        compose.onNodeWithContentDescription("Delete Gym?").performClick()
        compose.onAllNodesWithText("Restore").onFirst().performClick()
        assertEquals(listOf("delete 2", "restore 1"), calls)
    }

    @Test
    fun deleteFromTheArchiveIsConfirmedFirst() {
        var confirmed = false
        val read = row(1, "Read", today)
        compose.setContent {
            StreakforcesTheme {
                ArchivedHabitsScreen(
                    ArchivedHabitsUiState(today = today, habits = listOf(read), isLoading = false, pendingDelete = read),
                    ArchivedHabitsActions(onDeleteConfirm = { confirmed = true }),
                )
            }
        }
        compose.onNodeWithText("Delete Read?").assertExists()
        compose.onNodeWithText("Delete for good").performClick()
        assertEquals(true, confirmed)
    }
}
