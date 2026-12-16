package com.lolerco.oledoro.data

import com.lolerco.oledoro.domain.TimerEngine
import com.lolerco.oledoro.domain.TimerPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionLogTest {

    @Test
    fun `start pause resume updates same log without duplicating`() {
        val store = SessionLogStore()
        assertNull(store.getHighlightedLogId())

        // Start new Focus session
        val flushedOnStart = store.onSessionStarted(TimerPhase.FOCUS, isResume = false, nowMs = 1000L, date = "2026-12-16")
        assertFalse(flushedOnStart)
        assertEquals(1, store.getLogs().size)
        val initialId = store.getLogs().first().id
        assertEquals(SessionLogStatus.ACTIVE, store.getLogs().first().status)
        assertEquals(initialId, store.getHighlightedLogId())

        // Tick 10 seconds
        store.onSessionTick(TimerPhase.FOCUS, deltaMs = 10_000L, nowMs = 11_000L, date = "2026-12-16")
        assertEquals(10_000L, store.getLogs().first().durationMs)

        // Pause
        store.onSessionPaused(nowMs = 12_000L)
        assertEquals(1, store.getLogs().size)
        assertEquals(SessionLogStatus.PAUSED, store.getLogs().first().status)
        assertEquals(initialId, store.getHighlightedLogId())

        // Resume same session
        val flushedOnResume = store.onSessionStarted(TimerPhase.FOCUS, isResume = true, nowMs = 20_000L, date = "2026-12-16")
        assertFalse(flushedOnResume)
        assertEquals(1, store.getLogs().size)
        assertEquals(initialId, store.getLogs().first().id)
        assertEquals(SessionLogStatus.ACTIVE, store.getLogs().first().status)

        // Tick 5 more seconds
        store.onSessionTick(TimerPhase.FOCUS, deltaMs = 5_000L, nowMs = 25_000L, date = "2026-12-16")
        assertEquals(15_000L, store.getLogs().first().durationMs)
    }

    @Test
    fun `skip finalizes active log and fast-forward starts next log`() {
        val store = SessionLogStore()
        store.onSessionStarted(TimerPhase.FOCUS, isResume = false, nowMs = 1000L, date = "2026-12-16")
        store.onSessionTick(TimerPhase.FOCUS, deltaMs = 30_000L, nowMs = 31_000L, date = "2026-12-16")

        // Fast-forward from Focus to Short Break (autoStart = true)
        val shouldFlush = store.onSessionSkipped(
            previousPhase = TimerPhase.FOCUS,
            nextPhase = TimerPhase.SHORT_BREAK,
            autoStart = true,
            wasCompleted = false,
            nowMs = 32_000L,
            date = "2026-12-16"
        )
        assertTrue(shouldFlush)
        assertEquals(2, store.getLogs().size)

        val activeBreak = store.getLogs()[0]
        val doneFocus = store.getLogs()[1]
        assertEquals(TimerPhase.SHORT_BREAK, activeBreak.phase)
        assertEquals(SessionLogStatus.ACTIVE, activeBreak.status)
        assertEquals(activeBreak.id, store.getHighlightedLogId())

        assertEquals(TimerPhase.FOCUS, doneFocus.phase)
        assertEquals(SessionLogStatus.DONE, doneFocus.status)
        assertTrue(doneFocus.wasSkipped)
        assertEquals(30_000L, doneFocus.durationMs)
    }

    @Test
    fun `skip from idle adds 0ms skipped log and highlights last log`() {
        val store = SessionLogStore()
        val shouldFlush = store.onSessionSkipped(
            previousPhase = TimerPhase.SHORT_BREAK,
            nextPhase = TimerPhase.FOCUS,
            autoStart = false,
            wasCompleted = false,
            nowMs = 5000L,
            date = "2026-12-16"
        )
        assertTrue(shouldFlush)
        assertEquals(1, store.getLogs().size)
        val log = store.getLogs().first()
        assertEquals(TimerPhase.SHORT_BREAK, log.phase)
        assertEquals(0L, log.durationMs)
        assertEquals(SessionLogStatus.DONE, log.status)
        assertTrue(log.wasSkipped)
        assertEquals(log.id, store.getHighlightedLogId())
    }

    @Test
    fun `reset keeps non-zero log and drops zero-duration log`() {
        val store = SessionLogStore()
        store.onSessionStarted(TimerPhase.FOCUS, isResume = false, nowMs = 1000L, date = "2026-12-16")
        assertFalse(store.onSessionReset(nowMs = 2000L))
        assertTrue(store.getLogs().isEmpty())

        store.onSessionStarted(TimerPhase.FOCUS, isResume = false, nowMs = 3000L, date = "2026-12-16")
        store.onSessionTick(TimerPhase.FOCUS, deltaMs = 45_000L, nowMs = 48_000L, date = "2026-12-16")
        assertTrue(store.onSessionReset(nowMs = 49_000L))
        assertEquals(1, store.getLogs().size)
        assertEquals(SessionLogStatus.DONE, store.getLogs().first().status)
        assertEquals(45_000L, store.getLogs().first().durationMs)
    }

    @Test
    fun `editing and deleting log returns exact delta and serializer normalizes dangling status`() {
        val store = SessionLogStore()
        store.onSessionStarted(TimerPhase.FOCUS, isResume = false, nowMs = 1000L, date = "2026-12-16")
        store.onSessionTick(TimerPhase.FOCUS, deltaMs = 60_000L, nowMs = 61_000L, date = "2026-12-16")
        val logId = store.getLogs().first().id

        val editDelta = store.updateLogDuration(logId, newDurationMs = 150_000L, nowMs = 62_000L)
        assertNotNull(editDelta)
        assertEquals(90_000L, editDelta!!.deltaMs)
        assertEquals(150_000L, store.getLogs().first().durationMs)

        val serialized = SessionLogSerializer.serialize(store.getLogs())
        val deserialized = SessionLogSerializer.deserialize(serialized)
        val reloadedStore = SessionLogStore(initialLogs = deserialized)
        assertEquals(1, reloadedStore.getLogs().size)
        assertEquals(SessionLogStatus.DONE, reloadedStore.getLogs().first().status)
        assertEquals(150_000L, reloadedStore.getLogs().first().durationMs)

        val deleteDelta = reloadedStore.deleteLog(logId)
        assertNotNull(deleteDelta)
        assertEquals(-150_000L, deleteDelta!!.deltaMs)
        assertTrue(reloadedStore.getLogs().isEmpty())
    }

    @Test
    fun `timerEngine invokes session lifecycle callbacks and adjustSessionTotals`() {
        val store = SessionLogStore()
        val engine = TimerEngine(
            focusDurationMs = 2000L,
            onPhaseTimeAccumulated = { phase, delta -> store.onSessionTick(phase, delta) },
            onSessionStarted = { phase, isResume -> store.onSessionStarted(phase, isResume) },
            onSessionPaused = { store.onSessionPaused() },
            onSessionSkipped = { prev, next, autoStart, completed ->
                store.onSessionSkipped(prev, next, autoStart, completed)
            },
            onSessionReset = { store.onSessionReset() }
        )

        engine.start()
        engine.tick(1000L)
        engine.pause()
        engine.start()
        engine.tick(1500L)
        assertEquals(1, store.getLogs().size)
        val loggedDuration = store.getLogs().first().durationMs
        assertTrue("Expected >= 2500ms, got $loggedDuration", loggedDuration >= 2500L)
        assertEquals(engine.totalFocusTimeMs, loggedDuration)

        engine.adjustSessionTotals(TimerPhase.FOCUS, 500L)
        assertEquals(loggedDuration + 500L, engine.totalFocusTimeMs)
        assertEquals(loggedDuration + 500L, engine.state.value.totalFocusTimeMs)

        engine.nextPhase(autoStart = false)
        assertEquals(1, store.getLogs().size)
        assertEquals(SessionLogStatus.DONE, store.getLogs().first().status)
        assertFalse(store.getLogs().first().wasSkipped)
    }
}
