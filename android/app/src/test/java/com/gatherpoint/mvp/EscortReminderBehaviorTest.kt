package com.gatherpoint.mvp

import androidx.sqlite.db.SupportSQLiteDatabase
import com.gatherpoint.mvp.core.database.GatherPointDatabase
import com.gatherpoint.mvp.core.database.LocalSessionEntity
import com.gatherpoint.mvp.core.database.MerchantPreferenceEntity
import com.gatherpoint.mvp.core.ui.NativeHelpers
import com.gatherpoint.mvp.core.work.EscortActionPayload
import com.gatherpoint.mvp.core.work.EscortReminderSchedule
import com.gatherpoint.mvp.core.work.computeEscortReminderDelay
import com.gatherpoint.mvp.core.work.parseEscortActionExtras
import com.gatherpoint.mvp.core.work.resolveEscortCheckinNickname
import com.gatherpoint.mvp.core.work.shouldEnqueueEscortWork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy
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

    @Test
    fun immediateReminderSkipsWorkManagerEnqueueToPreventDoubleNotification() {
        val now = OffsetDateTime.parse("2026-12-24T18:10:00+08:00")
        val immediate = computeEscortReminderDelay(
            targetTimeIso = now.plusMinutes(15).toString(),
            nowMillis = now.toInstant().toEpochMilli(),
            leadMinutes = 35L,
        )
        val future = computeEscortReminderDelay(
            targetTimeIso = now.plusHours(2).toString(),
            nowMillis = now.toInstant().toEpochMilli(),
            leadMinutes = 35L,
        )
        val zeroDelayGuard = EscortReminderSchedule(
            delayMillis = 0L,
            fireImmediately = false,
            scheduledLabel = "立即提醒",
        )

        assertFalse(shouldEnqueueEscortWork(immediate))
        assertTrue(shouldEnqueueEscortWork(future))
        assertFalse(shouldEnqueueEscortWork(zeroDelayGuard))
    }

    @Test
    fun escortNotificationIdsAndRequestCodesAreUniquePerSession() {
        val fallbackId = NativeHelpers.escortNotificationId(null)
        val blankId = NativeHelpers.escortNotificationId("   ")
        val alphaId = NativeHelpers.escortNotificationId("sess_alpha_001")
        val alphaIdRepeat = NativeHelpers.escortNotificationId(" sess_alpha_001 ")
        val betaId = NativeHelpers.escortNotificationId("sess_beta_002")

        assertEquals(2201, fallbackId)
        assertEquals(fallbackId, blankId)
        assertEquals(alphaId, alphaIdRepeat)
        assertNotEquals(fallbackId, alphaId)
        assertNotEquals(alphaId, betaId)

        val alphaCodes = setOf(
            NativeHelpers.escortPendingIntentRequestCode(alphaId, 0),
            NativeHelpers.escortPendingIntentRequestCode(alphaId, 1),
            NativeHelpers.escortPendingIntentRequestCode(alphaId, 2),
        )
        val betaCodes = setOf(
            NativeHelpers.escortPendingIntentRequestCode(betaId, 0),
            NativeHelpers.escortPendingIntentRequestCode(betaId, 1),
            NativeHelpers.escortPendingIntentRequestCode(betaId, 2),
        )
        assertEquals(3, alphaCodes.size)
        assertTrue(alphaCodes.intersect(betaCodes).isEmpty())
    }

    @Test
    fun resolveEscortCheckinNicknameUsesPersistedMemberIdentityWithSafeFallback() {
        assertEquals("阿明", resolveEscortCheckinNickname("阿明"))
        assertEquals("阿明", resolveEscortCheckinNickname("  阿明  "))
        assertEquals("团长", resolveEscortCheckinNickname(null))
        assertEquals("团长", resolveEscortCheckinNickname(""))
        assertEquals("团长", resolveEscortCheckinNickname("   "))
    }

    @Test
    fun migration1To2ExecutesNonDestructiveAlterStatementsMatchingEntities() {
        val migration = GatherPointDatabase.MIGRATION_1_2
        assertEquals(1, migration.startVersion)
        assertEquals(2, migration.endVersion)

        val executedSql = mutableListOf<String>()
        val recordingDb = Proxy.newProxyInstance(
            SupportSQLiteDatabase::class.java.classLoader,
            arrayOf(SupportSQLiteDatabase::class.java),
        ) { _, method, args ->
            if (method.name == "execSQL" && args != null && args.isNotEmpty()) {
                executedSql.add(args[0] as String)
                return@newProxyInstance null
            }
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> false
                Int::class.javaPrimitiveType -> 0
                Long::class.javaPrimitiveType -> 0L
                else -> null
            }
        } as SupportSQLiteDatabase

        migration.migrate(recordingDb)

        assertEquals(
            listOf(
                "ALTER TABLE merchant_preferences ADD COLUMN city TEXT",
                "ALTER TABLE merchant_preferences ADD COLUMN address TEXT",
                "ALTER TABLE merchant_preferences ADD COLUMN gcj02Lat REAL",
                "ALTER TABLE merchant_preferences ADD COLUMN gcj02Lng REAL",
                "ALTER TABLE local_sessions ADD COLUMN myNickname TEXT",
            ),
            executedSql,
        )
        executedSql.forEach { sql ->
            val upper = sql.uppercase()
            assertFalse("Migration must never drop tables: $sql", upper.contains("DROP "))
            assertFalse("Migration must never delete rows: $sql", upper.contains("DELETE "))
            assertFalse("New columns must remain nullable for v1 rows: $sql", upper.contains("NOT NULL"))
        }

        // Verify new entity fields default cleanly to null for backward compatibility
        val pref = MerchantPreferenceEntity(
            poiId = "poi_1",
            poiName = "潮汕牛肉锅",
            categoryGroup = "DINING",
            verdict = "WISHLIST",
            updatedAt = "2026-12-26T12:00:00+08:00",
        )
        assertNull(pref.city)
        assertNull(pref.address)
        assertNull(pref.gcj02Lat)
        assertNull(pref.gcj02Lng)

        val session = LocalSessionEntity(
            sessionId = "sess_1",
            shareCode = "ABC1234567",
            joinUrl = "https://example.com/s/ABC1234567",
            organizerToken = "tok_1",
            title = "周五小聚",
            city = "杭州市",
            targetTime = "2026-12-26T18:30:00+08:00",
            timeSlot = "DINNER",
            mode = "COMBO",
            status = "CONFIRMED",
            lastOpenedAt = "2026-12-26T12:00:00+08:00",
            createdAt = "2026-12-26T11:00:00+08:00",
            updatedAt = "2026-12-26T12:00:00+08:00",
        )
        assertNull(session.myNickname)
    }
}
