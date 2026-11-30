package com.streakforces.app.ui.edit

import com.streakforces.app.domain.model.GoalPeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitFormTest {

    @Test
    fun `needs a name that is not just spaces`() {
        assertFalse(HabitForm().canSave)
        assertFalse(HabitForm().withName("   ").canSave)
        assertTrue(HabitForm().withName(" Read ").canSave)
        assertEquals("Read", HabitForm().withName(" Read ").trimmedName)
    }

    @Test
    fun `long names are cut to the limit`() {
        assertEquals(MAX_NAME_LENGTH, HabitForm().withName("x".repeat(100)).name.length)
    }

    @Test
    fun `every day is once a day`() {
        val form = HabitForm()
        assertEquals(GoalPeriod.DAY, form.period)
        assertEquals(1, form.times)
        assertEquals(1, form.stepTimes(5).times)
    }

    @Test
    fun `weekly goal stays between 1 and 6`() {
        val weekly = HabitForm().withPeriod(GoalPeriod.WEEK)
        assertEquals(3, weekly.times)
        assertEquals(6, weekly.stepTimes(10).times)
        assertEquals(1, weekly.stepTimes(-10).times)
        assertEquals(4, weekly.stepTimes(1).times)
    }

    @Test
    fun `monthly goal stays between 1 and 28`() {
        val monthly = HabitForm().withPeriod(GoalPeriod.MONTH)
        assertEquals(10, monthly.times)
        assertEquals(28, monthly.stepTimes(100).times)
        assertEquals(1, monthly.stepTimes(-100).times)
    }

    @Test
    fun `each period remembers its own number`() {
        val form = HabitForm()
            .withPeriod(GoalPeriod.WEEK).stepTimes(2) // 5 a week
            .withPeriod(GoalPeriod.MONTH).stepTimes(-2) // 8 a month
            .withPeriod(GoalPeriod.WEEK)
        assertEquals(5, form.times)
        assertEquals(8, form.withPeriod(GoalPeriod.MONTH).times)
    }

    @Test
    fun `typed emoji keeps only the first one`() {
        assertEquals("📚", firstGrapheme("📚🏃"))
        assertEquals("👍🏽", firstGrapheme("👍🏽ok")) // skin tone stays attached
        assertEquals("🇪🇬", firstGrapheme("🇪🇬")) // a flag is two code points
        assertEquals("👨‍👩‍👧", firstGrapheme("👨‍👩‍👧")) // family joined with zero-width joiners
        assertEquals("✍️", firstGrapheme("✍️")) // emoji with variation selector
        assertEquals("R", firstGrapheme(" Read"))
        assertNull(firstGrapheme("   "))
        assertNull(firstGrapheme(""))
    }
}
