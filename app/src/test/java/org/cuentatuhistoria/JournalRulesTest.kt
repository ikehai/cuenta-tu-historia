package org.cuentatuhistoria
import org.junit.Assert.*
import org.junit.Test

class JournalRulesTest {
    @Test fun recordingClockDoesNotWrapAfterAnHour() {
        assertEquals("00:00", elapsedTime(0))
        assertEquals("01:05", elapsedTime(65))
        assertEquals("59:59", elapsedTime(3599))
        assertEquals("1:00:00", elapsedTime(3600))
        assertEquals("12:00:01", elapsedTime(43201))
    }
    @Test fun questionsHavePermanentUniqueIdsAndExactEndpoints() {
        assertEquals((1..120).toList(), Questions.all.map { it.id })
        assertEquals("¿Cuál es el primer recuerdo que tienes de tu vida?", Questions.get(1).text)
        assertEquals("Si alguien ve este video dentro de muchos años, ¿qué te gustaría decirle directamente?", Questions.get(120).text)
        assertTrue(Questions.all.all { it.text.length > 20 })
    }
    @Test fun spaceBudgetReservesCapturedCopyAndRollover() {
        val gb = 1024L * 1024 * 1024
        assertTrue(StorageBudget.canStart(gb, 0))
        assertFalse(StorageBudget.canStart(80L * 1024 * 1024, 0))
        assertTrue(StorageBudget.mustStop(gb, gb))
        assertTrue(StorageBudget.minutes(gb, gb / 2) < StorageBudget.minutes(gb, 0))
        assertEquals(0L, StorageBudget.minutes(0, 0))
    }
    @Test fun filenameIdentitySurvivesTimezoneChange() {
        val original = java.util.TimeZone.getDefault()
        try {
            val a = Answer("synthetic-id", 12, 1, 0, "pending", null, false)
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Pacific/Auckland"))
            val first = a.filename
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/Los_Angeles"))
            assertEquals(first, a.filename)
        } finally { java.util.TimeZone.setDefault(original) }
    }
    @Test fun rolloverContinuesAudioWithoutPaddingForVideoFrameTail() {
        val step = 23_219L
        val shift = Timeline.shift(0, 5_000, step, 990_000, 1_000_000)
        assertEquals(990_000 + step, shift)
        assertTrue(shift + 5_000 > 1_000_000)
        // Padding for a nominal 33ms video tail would add unnecessary silence.
        assertTrue(shift < 1_033_333)
        val clamped = Timeline.shift(0, 5_000, step, 990_000, 1_040_000)
        assertEquals(1_040_001, clamped + 5_000)
    }
    @Test fun filenamesUseFullRandomIdentityAndStableQuestion() {
        val a = Answer("00000000-0000-4000-8000-000000000001", 12, 2, 0, "pending", null, false)
        assertTrue(a.filename.startsWith("Pregunta 012 - Video 02 - "))
        assertTrue(a.filename.endsWith(" - ${a.id}.mp4"))
        assertNotEquals(a.filename, a.copy(id = "00000000-0000-4000-8000-000000000002").filename)
    }
}
