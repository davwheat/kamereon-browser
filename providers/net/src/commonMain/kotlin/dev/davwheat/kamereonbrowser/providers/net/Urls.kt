package dev.davwheat.kamereonbrowser.providers.net

import io.ktor.http.URLBuilder
import io.ktor.http.URLDecodeException
import io.ktor.http.Url
import io.ktor.http.encodedPath
import io.ktor.http.protocolWithAuthority

// The servers saw OkHttp's encoding for years, so paths, queries, and form bodies keep its exact encode sets.
private const val PATH_SEGMENT_ENCODE_SET = " \"<>^`{}|/\\?#"
private const val QUERY_COMPONENT_ENCODE_SET = " !\"#$&'(),/:;<=>?@[]\\^`{|}~"
private const val FORM_ENCODE_SET = " \"':;<=>@[]^`{}|/\\?#&!$(),~"
private const val REFERENCE_ENCODE_SET = " \"<>^`{}|"
private const val HEX_DIGITS = "0123456789ABCDEF"
private val SCHEME = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")
private val STRAY_PERCENT = Regex("%(?![0-9A-Fa-f]{2})")

public fun Url.withPath(vararg segments: String): URLBuilder =
    URLBuilder(this).apply { segments.forEach(::addPathSegment) }

public fun URLBuilder.addPathSegment(segment: String) {
    val encoded = segment.percentEncode(PATH_SEGMENT_ENCODE_SET)
    val path = encodedPath
    encodedPath = if (path.endsWith("/")) path + encoded else "$path/$encoded"
}

public fun URLBuilder.addQueryParameter(name: String, value: String) {
    encodedParameters.append(
        name.percentEncode(QUERY_COMPONENT_ENCODE_SET, plusIsSpace = true),
        value.percentEncode(QUERY_COMPONENT_ENCODE_SET, plusIsSpace = true),
    )
}

internal fun formUrlEncode(fields: List<Pair<String, String>>): String =
    fields.joinToString("&") { (name, value) -> "${name.formEncode()}=${value.formEncode()}" }

private fun String.formEncode() = percentEncode(FORM_ENCODE_SET, plusIsSpace = true, spaceAsPlus = true)

/** The decoded path segments; a URL without a path has one empty segment. */
public val Url.decodedPathSegments: List<String>
    get() = encodedPath.removePrefix("/").split('/').map { it.percentDecode(plusIsSpace = false) }

/** The decoded query, in order. A parameter without `=` has a `null` value. */
internal val Url.decodedQuery: List<Pair<String, String?>>
    get() {
        val query = encodedQuery
        if (query.isEmpty()) return emptyList()
        return query.split('&').map { part ->
            val equals = part.indexOf('=')
            if (equals < 0) {
                part.percentDecode(plusIsSpace = true) to null
            } else {
                part.substring(0, equals).percentDecode(plusIsSpace = true) to
                    part.substring(equals + 1).percentDecode(plusIsSpace = true)
            }
        }
    }

public fun Url.queryParameter(name: String): String? = decodedQuery.firstOrNull { it.first == name }?.second

/** Parses an absolute `http` or `https` URL. */
public fun String.toHttpUrlOrNull(): Url? {
    val scheme = SCHEME.find(this)?.value?.dropLast(1)?.lowercase() ?: return null
    if (scheme != "http" && scheme != "https") return null
    // Ktor decodes the query as it parses and throws at a `%` that starts no escape, where OkHttp kept it as text.
    // Escaping it keeps the same decoded value. Ktor's parse errors, such as a bad port, are IllegalStateExceptions.
    return try {
        Url(replace(STRAY_PERCENT, "%25")).takeIf { it.host.isNotEmpty() }
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: IllegalStateException) {
        null
    } catch (_: URLDecodeException) {
        null
    }
}

/**
 * Resolves [link] against this URL as a browser would. Returns `null` when the link has a scheme other than `http` or
 * `https`, such as the app's `com://` redirect.
 */
public fun Url.resolve(link: String): Url? {
    val reference = link.trim()
    if (SCHEME.containsMatchIn(reference)) return reference.canonicalReference().toHttpUrlOrNull()
    val absolute = when {
        reference.startsWith("//") -> "${protocol.name}:$reference"
        reference.startsWith("/") -> protocolWithAuthority + reference
        reference.startsWith("?") -> protocolWithAuthority + encodedPath + reference
        reference.startsWith("#") -> protocolWithAuthority + encodedPath + queryPart() + reference
        reference.isEmpty() -> protocolWithAuthority + encodedPath + queryPart()
        else -> protocolWithAuthority + encodedPath.substringBeforeLast('/', "") + "/" + reference
    }
    return absolute.withoutDotSegments().canonicalReference().toHttpUrlOrNull()
}

private fun Url.queryPart(): String = if (encodedQuery.isEmpty()) "" else "?$encodedQuery"

private fun String.withoutDotSegments(): String {
    val authorityEnd = indexOf('/', indexOf("//") + 2).takeIf { it >= 0 } ?: return this
    val pathEnd = indexOfAny(charArrayOf('?', '#'), authorityEnd).takeIf { it >= 0 } ?: length
    val output = mutableListOf<String>()
    val segments = substring(authorityEnd + 1, pathEnd).split('/')
    segments.forEachIndexed { index, segment ->
        val last = index == segments.lastIndex
        when (segment) {
            "." -> if (last) output += ""
            ".." -> {
                output.removeLastOrNull()
                if (last) output += ""
            }
            else -> output += segment
        }
    }
    return substring(0, authorityEnd) + "/" + output.joinToString("/") + substring(pathEnd)
}

private fun String.canonicalReference(): String = percentEncode(REFERENCE_ENCODE_SET, alreadyEncoded = true)

internal fun String.percentEncode(
    encodeSet: String,
    plusIsSpace: Boolean = false,
    spaceAsPlus: Boolean = false,
    alreadyEncoded: Boolean = false,
): String = buildString {
    var i = 0
    val input = this@percentEncode
    while (i < input.length) {
        val c = input[i]
        val width = if (c.isHighSurrogate() && i + 1 < input.length && input[i + 1].isLowSurrogate()) 2 else 1
        when {
            c == '+' && plusIsSpace -> append("%2B")
            c == ' ' && spaceAsPlus -> append('+')
            c.code < 0x20 || c.code == 0x7f || c.code >= 0x80 || c in encodeSet || (c == '%' && !alreadyEncoded) ->
                input.substring(i, i + width).encodeToByteArray().forEach { byte ->
                    val b = byte.toInt() and 0xff
                    append('%').append(HEX_DIGITS[b shr 4]).append(HEX_DIGITS[b and 0xf])
                }
            else -> append(c)
        }
        i += width
    }
}

public fun String.percentDecode(plusIsSpace: Boolean): String {
    if ('%' !in this && !(plusIsSpace && '+' in this)) return this
    val bytes = ArrayList<Byte>(length)
    var i = 0
    while (i < length) {
        val c = this[i]
        when {
            c == '%' && i + 2 <= lastIndex && hexValue(this[i + 1]) >= 0 && hexValue(this[i + 2]) >= 0 -> {
                bytes += ((hexValue(this[i + 1]) shl 4) + hexValue(this[i + 2])).toByte()
                i += 3
                continue
            }
            c == '+' && plusIsSpace -> bytes += ' '.code.toByte()
            else -> {
                val width = if (c.isHighSurrogate() && i + 1 < length && this[i + 1].isLowSurrogate()) 2 else 1
                substring(i, i + width).encodeToByteArray().forEach { bytes += it }
                i += width
                continue
            }
        }
        i++
    }
    return bytes.toByteArray().decodeToString()
}

private fun hexValue(c: Char): Int = when (c) {
    in '0'..'9' -> c - '0'
    in 'a'..'f' -> c - 'a' + 10
    in 'A'..'F' -> c - 'A' + 10
    else -> -1
}
