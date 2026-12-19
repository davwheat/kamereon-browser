package dev.davwheat.kamereonbrowser.inspector.impl.detail

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.assertEquals
import org.junit.Test

class JsonHighlighterTest {
    private val palette = JsonPalette(
        key = Color.Red,
        string = Color.Green,
        literal = Color.Blue,
        punctuation = Color.Gray,
    )

    private fun AnnotatedString.colourOf(token: String): Color? {
        val start = text.indexOf(token)
        return spanStyles.singleOrNull { it.start == start && it.end == start + token.length }?.item?.color
    }

    @Test
    fun `tints a key and a string value`() {
        val line = highlightJsonLine("""    "plugStatus": "UNPLUGGED",""", palette)
        assertEquals(Color.Red, line.colourOf("\"plugStatus\""))
        assertEquals(Color.Green, line.colourOf("\"UNPLUGGED\""))
        assertEquals(Color.Gray, line.colourOf(":"))
        assertEquals(Color.Gray, line.colourOf(","))
    }

    @Test
    fun `tints numbers, booleans, and null as literals`() {
        assertEquals(Color.Blue, highlightJsonLine("""  "level": -62.5,""", palette).colourOf("-62.5"))
        assertEquals(Color.Blue, highlightJsonLine("""  "on": true""", palette).colourOf("true"))
        assertEquals(Color.Blue, highlightJsonLine("""  "x": null""", palette).colourOf("null"))
    }

    @Test
    fun `an escaped quote stays inside the string`() {
        val line = highlightJsonLine("""  "a": "say \"hi\""""", palette)
        assertEquals(Color.Green, line.colourOf(""""say \"hi\"""""))
    }

    @Test
    fun `keeps the text unchanged`() {
        val source = """  { "a": [1, true, "b"] },"""
        assertEquals(source, highlightJsonLine(source, palette).text)
    }
}
