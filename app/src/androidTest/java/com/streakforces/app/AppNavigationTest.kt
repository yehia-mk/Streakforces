package com.streakforces.app

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.streakforces.app.domain.time.SystemTimeSource
import com.streakforces.app.ui.today.formatDayHeader
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppNavigationTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    /** A bottom-bar tab (screen titles use the same words, so match only selectable items). */
    private fun tab(label: String): SemanticsNodeInteraction =
        compose.onNode(hasText(label) and isSelectable())

    @Test
    fun opensOnTodayWithTodaysDate() {
        compose.onNodeWithText(formatDayHeader(SystemTimeSource.today())).assertExists()
        tab("Today").assertIsSelected()
    }

    @Test
    fun bottomBarSwitchesBetweenTabs() {
        tab("Stats").performClick()
        compose.onNode(hasText("Stats") and isHeading()).assertExists()
        tab("Stats").assertIsSelected()

        tab("Settings").performClick()
        compose.onNodeWithText("Archived habits").assertExists()
        tab("Settings").assertIsSelected()

        tab("Today").performClick()
        compose.onNodeWithText(formatDayHeader(SystemTimeSource.today())).assertExists()
        tab("Today").assertIsSelected()
    }

    /** Opens the Add form full screen and closes it again without saving (no data is written). */
    @Test
    fun addFormOpensFullScreenAndCloses() {
        compose.onNodeWithContentDescription("Add habit").performClick()
        compose.onNodeWithText("New habit").assertExists()
        tab("Stats").assertDoesNotExist()

        compose.onNodeWithContentDescription("Close").performClick()
        compose.onNodeWithText("New habit").assertDoesNotExist()
        tab("Today").assertIsSelected()
    }

    /** Settings → Archived habits opens full screen and Back returns (nothing is changed). */
    @Test
    fun archivedHabitsOpenFromSettingsAndGoBack() {
        tab("Settings").performClick()
        compose.onNodeWithText("Archived habits").performClick()
        compose.onNodeWithContentDescription("Back").assertExists()
        tab("Stats").assertDoesNotExist()

        compose.onNodeWithContentDescription("Back").performClick()
        tab("Settings").assertIsSelected()
    }
}
