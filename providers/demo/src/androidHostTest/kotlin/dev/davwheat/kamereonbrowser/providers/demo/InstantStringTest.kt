package dev.davwheat.kamereonbrowser.providers.demo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/** The demo responses print times with `kotlin.time.Instant`, and must match what `java.time.Instant` printed. */
internal class InstantStringTest {
    @Test
    fun `kotlin and java print instants the same way`() {
        listOf(0L, 1_000L, 60_000L, 1_766_134_800_123L, 1_766_134_800_100L, 1_766_134_800_000L, 1_766_134_812_001L)
            .forEach { millis ->
                assertEquals(
                    java.time.Instant.ofEpochMilli(millis).toString(),
                    Instant.fromEpochMilliseconds(millis).toString(),
                )
            }
        assertEquals(
            java.time.Instant.ofEpochSecond(1_766_134_800L, 123_456_000L).toString(),
            Instant.fromEpochSeconds(1_766_134_800L, 123_456_000L).toString(),
        )
    }
}
