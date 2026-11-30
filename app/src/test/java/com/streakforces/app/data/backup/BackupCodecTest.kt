package com.streakforces.app.data.backup

import com.streakforces.app.domain.model.AppSettings
import com.streakforces.app.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class BackupCodecTest {

    private fun decodeOk(text: String): BackupData {
        val result = BackupCodec.decode(text)
        assertTrue("expected a valid backup, got $result", result is BackupReadResult.Ok)
        return (result as BackupReadResult.Ok).data
    }

    private fun assertBroken(text: String) = assertEquals(BackupReadResult.Broken, BackupCodec.decode(text))

    // ---- Small hand-written files ----

    private fun file(
        habits: String = "[]",
        settings: String = """{"theme":"SYSTEM","firstDayOfWeek":null}""",
        version: String = "1",
        app: String = "\"Streakforces\"",
    ) = """{"app":$app,"formatVersion":$version,"appVersion":"0.1.0","exportedAt":"2026-11-29T10:00:00Z",""" +
        """"settings":$settings,"habits":$habits}"""

    private fun build(
        id: String = "1",
        goals: String = """[{"from":"2026-11-01","period":"DAY","times":1}]""",
        completions: String = "[]",
        name: String = "\"Read\"",
        extra: String = "",
    ) = """{"id":$id,"type":"BUILD","name":$name,"emoji":null,"color":"teal","sortOrder":0,""" +
        """"createdAt":"2026-11-01T08:00:00Z"$extra,"goals":$goals,"completions":$completions}"""

    private fun quit(
        id: String = "2",
        cleanSince: String = "\"2026-11-01T08:00:00Z\"",
        zone: String = "\"Africa/Cairo\"",
        slips: String = "[]",
        extra: String = "",
    ) = """{"id":$id,"type":"QUIT","name":"Smoking","color":"red","sortOrder":1,"createdAt":"2026-11-01T08:00:00Z",""" +
        """"cleanSince":$cleanSince,"cleanSinceZone":$zone,"slips":$slips$extra}"""

    private fun slip(id: String = "1", at: String = "2026-11-10T20:00:00Z", zone: String = "Africa/Cairo") =
        """{"id":$id,"at":"$at","zone":"$zone","note":null}"""

    // ---- Round trip ----

    @Test
    fun `export then import gives back exactly the same data`() {
        val text = BackupCodec.encode(BackupSamples.data)
        assertEquals(BackupSamples.data, decodeOk(text))
    }

    @Test
    fun `round trip keeps default settings (follow the phone) as they are`() {
        val data = BackupSamples.data.copy(settings = AppSettings())
        assertEquals(data, decodeOk(BackupCodec.encode(data)))
    }

    @Test
    fun `an empty app exports and imports as an empty backup`() {
        val data = BackupSamples.data.copy(habits = emptyList())
        assertEquals(data, decodeOk(BackupCodec.encode(data)))
    }

    @Test
    fun `encoding twice gives the same text`() {
        assertEquals(BackupCodec.encode(BackupSamples.data), BackupCodec.encode(decodeOk(BackupCodec.encode(BackupSamples.data))))
    }

    @Test
    fun `the file is readable JSON with its version, plain dates and UTC times`() {
        val text = BackupCodec.encode(BackupSamples.data)
        assertTrue(text.contains("\"app\": \"Streakforces\""))
        assertTrue(text.contains("\"formatVersion\": 1"))
        assertTrue(text.contains("\"appVersion\": \"0.1.0\""))
        assertTrue(text.contains("\"2024-02-29\""))
        assertTrue(text.contains("\"2026-11-20T21:30:00Z\""))
        assertTrue(text.contains("\"2026-10-01T09:15:30.123Z\""))
        assertTrue(text.contains("\"zone\": \"America/Los_Angeles\""))
        assertTrue(text.contains("\"theme\": \"DARK\""))
        assertTrue(text.contains("\"firstDayOfWeek\": \"SATURDAY\""))
        assertTrue(text.contains("\"archivedAt\": null"))
    }

    @Test
    fun `history is written oldest first whatever order it was in`() {
        val read = BackupSamples.read.copy(goals = BackupSamples.read.goals.reversed())
        val text = BackupCodec.encode(BackupSamples.data.copy(habits = listOf(read)))
        assertTrue(text.indexOf("\"2024-02-28\"") < text.indexOf("\"2025-01-01\""))
        assertTrue(text.indexOf("\"from\": \"2024-02-20\"") < text.indexOf("\"from\": \"2024-04-01\""))
        assertEquals(BackupSamples.read, decodeOk(text).habits.single())
    }

    // ---- Small valid files ----

    @Test
    fun `a minimal hand-written file is accepted`() {
        val data = decodeOk(file(habits = "[${build()},${quit(slips = "[${slip()}]")}]"))
        assertEquals(2, data.habits.size)
        assertEquals(AppSettings(), data.settings)
        assertEquals(1, data.habits[1].slips.size)
    }

    @Test
    fun `fields this version doesn't know are skipped`() {
        val text = file(habits = "[${build(extra = ""","reminder":"08:00"""")}]")
            .replace("\"habits\"", "\"mood\":{\"x\":1},\"habits\"")
        assertEquals(1, decodeOk(text).habits.size)
    }

    @Test
    fun `a slip's time zone this phone doesn't know becomes UTC instead of rejecting the file`() {
        val data = decodeOk(file(habits = "[${quit(slips = "[${slip(zone = "Mars/Olympus_Mons")}]")}]"))
        assertEquals(ZoneOffset.UTC, data.habits.single().slips.single().zone)
    }

    @Test
    fun `a missing settings block means the defaults`() {
        val text = """{"app":"Streakforces","formatVersion":1,"exportedAt":"2026-11-29T10:00:00Z","habits":[]}"""
        assertEquals(AppSettings(), decodeOk(text).settings)
    }

    @Test
    fun `settings are read back`() {
        val data = decodeOk(file(settings = """{"theme":"LIGHT","firstDayOfWeek":"SUNDAY"}"""))
        assertEquals(ThemeMode.LIGHT, data.settings.theme)
        assertEquals(java.time.DayOfWeek.SUNDAY, data.settings.firstDayOfWeek)
    }

    // ---- Newer files ----

    @Test
    fun `a file from a newer format is recognised as newer, even if its contents are unfamiliar`() {
        assertEquals(BackupReadResult.Newer, BackupCodec.decode(file(version = "2")))
        assertEquals(BackupReadResult.Newer, BackupCodec.decode("""{"app":"Streakforces","formatVersion":7,"data":"zzz"}"""))
    }

    // ---- Broken files ----

    @Test
    fun `text that isn't JSON is rejected`() {
        assertBroken("")
        assertBroken("hello")
        assertBroken("{\"app\":\"Streakforces\",")
        assertBroken(BackupCodec.encode(BackupSamples.data).dropLast(20))
    }

    @Test
    fun `JSON that isn't a Streakforces backup is rejected`() {
        assertBroken("[]")
        assertBroken("42")
        assertBroken("""{"name":"something else"}""")
        assertBroken(file(app = "\"OtherApp\""))
        assertBroken(file(app = "null"))
    }

    @Test
    fun `a missing or odd format version is rejected`() {
        assertBroken(file(version = "0"))
        assertBroken(file(version = "-1"))
        assertBroken(file(version = "\"1\""))
        assertBroken(file(version = "1.5"))
        assertBroken(file(version = "null"))
        assertBroken("""{"app":"Streakforces","exportedAt":"2026-11-29T10:00:00Z","habits":[]}""")
    }

    @Test
    fun `missing required parts are rejected`() {
        assertBroken("""{"app":"Streakforces","formatVersion":1,"exportedAt":"2026-11-29T10:00:00Z"}""")
        assertBroken("""{"app":"Streakforces","formatVersion":1,"habits":[]}""")
        assertBroken(file(habits = """[{"id":1,"type":"BUILD","name":"Read"}]"""))
    }

    @Test
    fun `wrong value types are rejected`() {
        assertBroken(file(habits = "{}"))
        assertBroken(file(habits = "[${build(id = "\"one\"")}]"))
        assertBroken(file(habits = "[${build(completions = "[20261101]")}]"))
    }

    @Test
    fun `impossible dates and times are rejected`() {
        assertBroken(file(habits = "[${build(completions = "[\"2026-02-30\"]")}]"))
        assertBroken(file(habits = "[${build(completions = "[\"2025-02-29\"]")}]"))
        assertBroken(file(habits = "[${quit(cleanSince = "\"yesterday\"")}]"))
        assertBroken(file().replace("2026-11-29T10:00:00Z", "2026-11-29 10:00"))
    }

    @Test
    fun `unknown habit types, goal units, themes and week starts are rejected`() {
        assertBroken(file(habits = "[${build().replace("\"BUILD\"", "\"MAYBE\"")}]"))
        assertBroken(file(habits = "[${build(goals = """[{"from":"2026-11-01","period":"YEAR","times":1}]""")}]"))
        assertBroken(file(settings = """{"theme":"SEPIA","firstDayOfWeek":null}"""))
        assertBroken(file(settings = """{"theme":"SYSTEM","firstDayOfWeek":"FRIDAY"}"""))
    }

    @Test
    fun `goals outside the allowed range are rejected`() {
        assertBroken(file(habits = "[${build(goals = """[{"from":"2026-11-01","period":"WEEK","times":7}]""")}]"))
        assertBroken(file(habits = "[${build(goals = """[{"from":"2026-11-01","period":"MONTH","times":29}]""")}]"))
        assertBroken(file(habits = "[${build(goals = """[{"from":"2026-11-01","period":"DAY","times":2}]""")}]"))
        assertBroken(file(habits = "[${build(goals = """[{"from":"2026-11-01","period":"WEEK","times":0}]""")}]"))
    }

    @Test
    fun `a Build habit needs a goal, and only one goal per start day`() {
        assertBroken(file(habits = "[${build(goals = "[]")}]"))
        val twice = """[{"from":"2026-11-01","period":"DAY","times":1},{"from":"2026-11-01","period":"WEEK","times":3}]"""
        assertBroken(file(habits = "[${build(goals = twice)}]"))
    }

    @Test
    fun `a day checked off twice is rejected`() {
        assertBroken(file(habits = "[${build(completions = "[\"2026-11-02\",\"2026-11-02\"]")}]"))
    }

    @Test
    fun `a Quit habit needs a start and its time zone`() {
        assertBroken(file(habits = "[${quit(cleanSince = "null")}]"))
        assertBroken(file(habits = "[${quit(zone = "null")}]"))
        assertBroken(file(habits = "[${quit(zone = "\" \"")}]"))
    }

    @Test
    fun `Build and Quit data can't be mixed`() {
        assertBroken(file(habits = "[${build(extra = ""","cleanSince":"2026-11-01T08:00:00Z","cleanSinceZone":"UTC"""")}]"))
        assertBroken(file(habits = "[${quit(extra = ""","completions":["2026-11-02"]""")}]"))
        assertBroken(file(habits = "[${quit(extra = ""","goals":[{"from":"2026-11-01","period":"DAY","times":1}]""")}]"))
        assertBroken(file(habits = "[${build(extra = ""","slips":[${slip()}]""")}]"))
    }

    @Test
    fun `a slip before the habit's start is rejected`() {
        assertBroken(file(habits = "[${quit(slips = "[${slip(at = "2026-10-31T23:59:59Z")}]")}]"))
    }

    @Test
    fun `a slip right at the start is fine`() {
        decodeOk(file(habits = "[${quit(slips = "[${slip(at = "2026-11-01T08:00:00Z")}]")}]"))
    }

    @Test
    fun `IDs must be positive and unique`() {
        assertBroken(file(habits = "[${build(id = "0")}]"))
        assertBroken(file(habits = "[${build(id = "-3")}]"))
        assertBroken(file(habits = "[${build(id = "1")},${quit(id = "1")}]"))
        assertBroken(file(habits = "[${quit(slips = "[${slip(id = "0")}]")}]"))
        assertBroken(file(habits = "[${quit(slips = "[${slip(id = "5")},${slip(id = "5", at = "2026-11-11T20:00:00Z")}]")}]"))
        val otherQuit = quit(id = "3", slips = "[${slip(id = "5", at = "2026-11-11T20:00:00Z")}]")
        assertBroken(file(habits = "[${quit(slips = "[${slip(id = "5")}]")},$otherQuit]"))
    }

    @Test
    fun `a habit needs a name and a color`() {
        assertBroken(file(habits = "[${build(name = "\"  \"")}]"))
        assertBroken(file(habits = "[${build().replace("\"teal\"", "\"\"")}]"))
    }

    @Test
    fun `one bad habit rejects the whole file`() {
        val good = build()
        val bad = quit(slips = "[${slip(at = "2020-01-01T00:00:00Z")}]")
        assertBroken(file(habits = "[$good,$bad]"))
    }
}
