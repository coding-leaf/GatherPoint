package com.gatherpoint.mvp

import com.gatherpoint.mvp.core.work.EscortActionPayload
import com.gatherpoint.mvp.core.work.computeEscortReminderDelay
import com.gatherpoint.mvp.core.work.parseEscortActionExtras
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class EscortReminderBehaviorTest {

    @Test
    fun futureTwoHourPartyReturnsExactLeadDelayAndLabel() {
        val now = OffsetDateTime.parse("2026-12-24T16:30:00+08:00")
        val target = now.plusHours(2)
        val expectedReminder = target.minusMinutes(35)
        val expectedDelayMillis = (120L - 35L) * 60_000L
        val expectedLabelTime = Instant.ofEpochMilli(expectedReminder.toInstant().toEpochMilli())
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("HH:mm"))

        val schedule = computeEscortReminderDelay(
            targetTimeIso = target.toString(),
            nowMillis = now.toInstant().toEpochMilli(),
            leadMinutes = 35L,
        )

        assertFalse(schedule.fireImmediately)
        assertEquals(expectedDelayMillis, schedule.delayMillis)
        assertEquals("预计 $expectedLabelTime 提醒", schedule.scheduledLabel)
    }

    @Test
    fun partyWithinTwentyMinutesFiresImmediately() {
        val now = OffsetDateTime.parse("2026-12-24T18:10:00+08:00")
        val target = now.plusMinutes(20)

        val schedule = computeEscortReminderDelay(
            targetTimeIso = target.toString(),
            nowMillis = now.toInstant().toEpochMilli(),
            leadMinutes = 35L,
        )

        assertTrue(schedule.fireImmediately)
        assertEquals(0L, schedule.delayMillis)
        assertEquals("立即提醒", schedule.scheduledLabel)
    }

    @Test
    fun partyAtExactLeadWindowBoundaryFiresImmediately() {
        val now = OffsetDateTime.parse("2026-12-24T17:55:00+08:00")
        val target = now.plusMinutes(35)

        val schedule = computeEscortReminderDelay(
            targetTimeIso = target.toString(),
            nowMillis = now.toInstant().toEpochMilli(),
            leadMinutes = 35L,
        )

        assertTrue(schedule.fireImmediately)
        assertEquals(0L, schedule.delayMillis)
        assertEquals("立即提醒", schedule.scheduledLabel)
    }

    @Test
    fun expiredAndInvalidTimestampsDegradeSafelyToImmediateReminder() {
        val nowMillis = OffsetDateTime.parse("2026-12-24T20:00:00+08:00").toInstant().toEpochMilli()
        val inputs = listOf(
            "2026-12-24T18:30:00+08:00",
            "",
            "   ",
            "not-a-timestamp",
            "2026-12-24 18:30",
        )

        inputs.forEach { raw ->
            val schedule = computeEscortReminderDelay(
                targetTimeIso = raw,
                nowMillis = nowMillis,
            )
            assertTrue("Expected immediate fire for '$raw'", schedule.fireImmediately)
            assertEquals("Expected zero delay for '$raw'", 0L, schedule.delayMillis)
            assertEquals("立即提醒", schedule.scheduledLabel)
        }
    }

    @Test
    fun parseEscortActionExtrasHandlesValidBlankAndUnknownPayloads() {
        assertEquals(
            EscortActionPayload(action = "ON_THE_WAY", sessionId = "sess_123"),
            parseEscortActionExtras(action = "ON_THE_WAY", sessionId = "sess_123"),
        )
        assertEquals(
            EscortActionPayload(action = "ON_THE_WAY", sessionId = null),
            parseEscortActionExtras(action = "ON_THE_WAY", sessionId = ""),
        )
        assertEquals(
            EscortActionPayload(action = "ON_THE_WAY", sessionId = null),
            parseEscortActionExtras(action = "ON_THE_WAY", sessionId = "   "),
        )
        assertEquals(
            EscortActionPayload(action = "ON_THE_WAY", sessionId = null),
            parseEscortActionExtras(action = "ON_THE_WAY", sessionId = null),
        )

        assertNull(parseEscortActionExtras(action = "NAVIGATE", sessionId = "sess_123"))
        assertNull(parseEscortActionExtras(action = "", sessionId = "sess_123"))
        assertNull(parseEscortActionExtras(action = "   ", sessionId = "sess_123"))
        assertNull(parseEscortActionExtras(action = null, sessionId = "sess_123"))
    }
}
