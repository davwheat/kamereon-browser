package dev.davwheat.kamereonbrowser.signin.impl

import androidx.compose.ui.text.input.PlatformImeOptions

/**
 * IME options for the email field. iOS password AutoFill reads the content type from the native text input
 * traits, not from semantics. Without these options it sees the email address type that the email keyboard
 * implies, not a username.
 */
internal expect val UsernameImeOptions: PlatformImeOptions?

internal expect val PasswordImeOptions: PlatformImeOptions?
