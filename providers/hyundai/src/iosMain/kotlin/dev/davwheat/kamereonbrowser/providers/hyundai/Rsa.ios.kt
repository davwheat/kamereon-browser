package dev.davwheat.kamereonbrowser.providers.hyundai

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDataRef
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFErrorRefVar
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Security.SecKeyCreateEncryptedData
import platform.Security.SecKeyCreateWithData
import platform.Security.kSecAttrKeyClass
import platform.Security.kSecAttrKeyClassPublic
import platform.Security.kSecAttrKeyType
import platform.Security.kSecAttrKeyTypeRSA
import platform.Security.kSecKeyAlgorithmRSAEncryptionPKCS1
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal actual fun rsaPkcs1Encrypt(modulus: ByteArray, exponent: ByteArray, plaintext: ByteArray): ByteArray = memScoped {
    val keyData = CFBridgingRetain(derRsaPublicKey(modulus, exponent).toNSData()) as CFDataRef?
    val input = CFBridgingRetain(plaintext.toNSData()) as CFDataRef?
    val attributes = CFDictionaryCreateMutable(null, 2.convert(), kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
    CFDictionaryAddValue(attributes, kSecAttrKeyType, kSecAttrKeyTypeRSA)
    CFDictionaryAddValue(attributes, kSecAttrKeyClass, kSecAttrKeyClassPublic)
    val error = alloc<CFErrorRefVar>()
    try {
        val key = checkNotNull(SecKeyCreateWithData(keyData, attributes, error.ptr)) { "Couldn't import the RSA public key" }
        try {
            val encrypted = SecKeyCreateEncryptedData(key, kSecKeyAlgorithmRSAEncryptionPKCS1, input, error.ptr)
            val data = checkNotNull(CFBridgingRelease(encrypted) as? NSData) { "Couldn't encrypt with the RSA public key" }
            ByteArray(data.length.toInt()).apply {
                if (isNotEmpty()) usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
            }
        } finally {
            CFRelease(key)
        }
    } finally {
        error.value?.let(::CFRelease)
        CFRelease(attributes)
        CFRelease(input)
        CFRelease(keyData)
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun ByteArray.toNSData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }
