package dev.davwheat.kamereonbrowser.signin.impl

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.text.input.PlatformImeOptions
import platform.UIKit.UITextContentTypePassword
import platform.UIKit.UITextContentTypeUsername

@OptIn(ExperimentalComposeUiApi::class)
internal actual val UsernameImeOptions: PlatformImeOptions? =
    PlatformImeOptions {
        textContentType(UITextContentTypeUsername)
        usingNativeTextInput(false)
    }

@OptIn(ExperimentalComposeUiApi::class)
internal actual val PasswordImeOptions: PlatformImeOptions? =
    PlatformImeOptions {
        textContentType(UITextContentTypePassword)
        usingNativeTextInput(false)
    }
