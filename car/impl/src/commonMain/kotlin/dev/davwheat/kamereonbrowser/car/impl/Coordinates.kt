package dev.davwheat.kamereonbrowser.car.impl

import kotlin.math.absoluteValue

private const val COORDINATE_DECIMALS = 5

/** The text that `String.format(Locale.ROOT, "%.5f, %.5f", latitude, longitude)` gives on the JVM. */
internal fun formatCoordinates(latitude: Double, longitude: Double): String =
    "${formatFixed(latitude, COORDINATE_DECIMALS)}, ${formatFixed(longitude, COORDINATE_DECIMALS)}"

/**
 * Formats [value] with exactly [decimals] digits after the point, as the JVM's `%.Nf` does: it rounds the shortest
 * decimal form of the value half up, not the exact binary value, and it keeps the minus sign of a negative value
 * that rounds to zero.
 */
internal fun formatFixed(value: Double, decimals: Int): String {
    require(decimals >= 0)
    if (value.isNaN()) return "NaN"
    val sign = if (value < 0 || 1 / value < 0) "-" else ""
    if (value.isInfinite()) return "${sign}Infinity"

    val shortest = value.absoluteValue.toString()
    val exponentAt = shortest.indexOfFirst { it == 'E' || it == 'e' }
    val mantissa = if (exponentAt < 0) shortest else shortest.substring(0, exponentAt)
    val exponent = if (exponentAt < 0) 0 else shortest.substring(exponentAt + 1).toInt()
    val pointAt = mantissa.indexOf('.').let { if (it < 0) mantissa.length else it }

    var digits = mantissa.replace(".", "")
    var integerDigits = pointAt + exponent
    if (integerDigits <= 0) {
        digits = "0".repeat(1 - integerDigits) + digits
        integerDigits = 1
    }
    val wanted = integerDigits + decimals
    if (digits.length < wanted) digits = digits.padEnd(wanted, '0')

    val roundUp = digits.length > wanted && digits[wanted] >= '5'
    var kept = digits.substring(0, wanted)
    if (roundUp) {
        val carried = incrementDecimal(kept)
        if (carried.length > kept.length) integerDigits++
        kept = carried
    }

    val integerPart = kept.substring(0, integerDigits).trimStart('0').ifEmpty { "0" }
    val fractionPart = kept.substring(integerDigits)
    return if (decimals == 0) "$sign$integerPart" else "$sign$integerPart.$fractionPart"
}

private fun incrementDecimal(digits: String): String {
    val chars = digits.toCharArray()
    for (i in chars.indices.reversed()) {
        if (chars[i] == '9') {
            chars[i] = '0'
        } else {
            chars[i] = chars[i] + 1
            return chars.concatToString()
        }
    }
    return "1" + chars.concatToString()
}
