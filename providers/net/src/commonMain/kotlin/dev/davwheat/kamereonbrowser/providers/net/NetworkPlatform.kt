package dev.davwheat.kamereonbrowser.providers.net

import kotlinx.io.IOException

/** The `User-Agent` that every request sends. */
internal expect val platformUserAgent: String

/** A short description of a failed request, for the owner and the call log. */
internal expect fun networkFailureMessage(e: IOException): String
