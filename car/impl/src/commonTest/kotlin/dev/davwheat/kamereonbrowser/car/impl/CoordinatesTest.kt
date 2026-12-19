package dev.davwheat.kamereonbrowser.car.impl

import kotlin.test.Test
import kotlin.test.assertEquals

// The expected text is what the JVM's String.format(Locale.ROOT, "%.5f", value) returns.
class CoordinatesTest {

    @Test
    fun formatsBothCoordinatesWithFiveDecimals() {
        assertEquals("51.50072, -0.12462", formatCoordinates(51.50072, -0.12462))
    }

    @Test
    fun padsShortValuesWithZeros() {
        assertEquals("0.00000", formatFixed(0.0, 5))
        assertEquals("0.10000", formatFixed(0.1, 5))
        assertEquals("100.00000", formatFixed(100.0, 5))
        assertEquals("10000000.00000", formatFixed(1e7, 5))
    }

    @Test
    fun roundsTheShortestDecimalFormHalfUp() {
        assertEquals("0.12346", formatFixed(0.123455, 5))
        assertEquals("0.12345", formatFixed(0.123445, 5))
        assertEquals("1.00001", formatFixed(1.000005, 5))
        assertEquals("45.00002", formatFixed(45.000015, 5))
        assertEquals("1.23457", formatFixed(1.23456785, 5))
        assertEquals("12.34568", formatFixed(12.3456789, 5))
        assertEquals("89.99999", formatFixed(89.9999949, 5))
    }

    @Test
    fun carriesIntoTheIntegerPart() {
        assertEquals("10.00000", formatFixed(9.999995, 5))
        assertEquals("180.00000", formatFixed(179.999995, 5))
        assertEquals("-180.00000", formatFixed(-179.999995, 5))
        assertEquals("-10.00000", formatFixed(-9.999995, 5))
    }

    @Test
    fun handlesValuesWrittenWithAnExponent() {
        assertEquals("0.00001", formatFixed(1.0E-5, 5))
        assertEquals("0.00001", formatFixed(5.0E-6, 5))
        assertEquals("-0.00001", formatFixed(-5.0E-6, 5))
        assertEquals("0.00000", formatFixed(4.9E-6, 5))
        assertEquals("0.00000", formatFixed(2.5E-6, 5))
    }

    @Test
    fun keepsTheSignOfNegativeValuesThatRoundToZero() {
        assertEquals("-0.00000", formatFixed(-0.0, 5))
        assertEquals("-0.00000", formatFixed(-1.0E-6, 5))
        assertEquals("-0.00000", formatFixed(-2.5E-6, 5))
    }

    @Test
    fun writesNonFiniteValuesAsTheJvmDoes() {
        assertEquals("NaN", formatFixed(Double.NaN, 5))
        assertEquals("Infinity", formatFixed(Double.POSITIVE_INFINITY, 5))
        assertEquals("-Infinity", formatFixed(Double.NEGATIVE_INFINITY, 5))
    }
}
