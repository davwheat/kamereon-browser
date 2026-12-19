package dev.davwheat.kamereonbrowser.inspector.impl.detail

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

internal data class JsonPalette(
    val key: Color,
    val string: Color,
    val literal: Color,
    val punctuation: Color,
)

internal fun looksLikeJson(body: String): Boolean {
    val first = body.firstOrNull { !it.isWhitespace() }
    return first == '{' || first == '['
}

private const val PUNCTUATION = "{}[],:"

internal fun highlightJsonLine(line: String, palette: JsonPalette): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < line.length) {
        val c = line[i]
        when {
            c == '"' -> {
                val end = closingQuote(line, i)
                val isKey = line.substring(end).trimStart().startsWith(':')
                tint(if (isKey) palette.key else palette.string, line.substring(i, end))
                i = end
            }
            c in PUNCTUATION -> {
                tint(palette.punctuation, c.toString())
                i++
            }
            c == '-' || c.isDigit() -> {
                val end = runEnd(line, i) { it.isDigit() || it in "-+.eE" }
                tint(palette.literal, line.substring(i, end), LiteralWeight)
                i = end
            }
            c.isLetter() -> {
                val end = runEnd(line, i) { it.isLetter() }
                val word = line.substring(i, end)
                if (word == "true" || word == "false" || word == "null") tint(palette.literal, word, LiteralWeight) else append(word)
                i = end
            }
            else -> {
                append(c)
                i++
            }
        }
    }
}

// Wallpaper palettes can make the tints close in tone, so numbers, booleans, and null also differ in weight.
private val LiteralWeight = FontWeight.Bold

private fun AnnotatedString.Builder.tint(color: Color, text: String, weight: FontWeight? = null) =
    withStyle(SpanStyle(color = color, fontWeight = weight)) { append(text) }

private fun closingQuote(line: String, open: Int): Int {
    var i = open + 1
    while (i < line.length) {
        when (line[i]) {
            '\\' -> i++
            '"' -> return i + 1
        }
        i++
    }
    return line.length
}

private inline fun runEnd(line: String, start: Int, accepts: (Char) -> Boolean): Int {
    var i = start
    while (i < line.length && accepts(line[i])) i++
    return i
}
