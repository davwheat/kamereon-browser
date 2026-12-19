package dev.davwheat.kamereonbrowser.data.impl.vehicle

import dev.davwheat.kamereonbrowser.data.model.Brand
import dev.davwheat.kamereonbrowser.data.model.PinRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield

internal class PinBrokerTest {
    @Test
    fun `a request shows until the owner answers or cancels`() = runTest {
        val broker = PinBroker()

        val answer = async { broker.requestPin(Brand.HYUNDAI, attemptsLeft = 3, previousAttemptWrong = true) }
        yield()
        assertEquals(PinRequest(Brand.HYUNDAI, attemptsLeft = 3, previousAttemptWrong = true), broker.request.value)
        broker.submit("1234")
        assertEquals("1234", answer.await())
        assertNull(broker.request.value)

        val cancelled = async { broker.requestPin(Brand.HYUNDAI, attemptsLeft = null, previousAttemptWrong = false) }
        yield()
        broker.cancel()
        assertNull(cancelled.await())
        assertNull(broker.request.value)
    }

    @Test
    fun `a stopped request waits for the owner to close it`() = runTest {
        val broker = PinBroker()

        val shown = async { broker.reportStopped(Brand.HYUNDAI, attemptsLeft = 1) }
        yield()
        assertEquals(PinRequest(Brand.HYUNDAI, attemptsLeft = 1, previousAttemptWrong = true, stopped = true), broker.request.value)
        broker.cancel()
        assertFalse(shown.await())
        assertNull(broker.request.value)
    }

    @Test
    fun `the owner can choose to try again from a stopped request but not from an ordinary one`() = runTest {
        val broker = PinBroker()

        val stopped = async { broker.reportStopped(Brand.HYUNDAI, attemptsLeft = 1) }
        yield()
        broker.tryAgain()
        assertTrue(stopped.await())

        val ordinary = async { broker.requestPin(Brand.HYUNDAI, attemptsLeft = 1, previousAttemptWrong = true) }
        yield()
        broker.tryAgain()
        yield()
        assertTrue(ordinary.isActive)
        broker.submit("1234")
        assertEquals("1234", ordinary.await())
    }
}
