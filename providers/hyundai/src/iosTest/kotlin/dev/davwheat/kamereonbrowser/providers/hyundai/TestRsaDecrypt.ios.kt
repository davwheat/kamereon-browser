package dev.davwheat.kamereonbrowser.providers.hyundai

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import platform.CoreFoundation.CFDataRef
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Security.SecKeyCreateDecryptedData
import platform.Security.SecKeyCreateWithData
import platform.Security.kSecAttrKeyClass
import platform.Security.kSecAttrKeyClassPrivate
import platform.Security.kSecAttrKeyType
import platform.Security.kSecAttrKeyTypeRSA
import platform.Security.kSecKeyAlgorithmRSAEncryptionPKCS1
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal actual fun decryptWithTestKey(ciphertext: ByteArray): ByteArray {
    val der = derSequenceOfIntegers(
        byteArrayOf(0),
        TestRsaKey.modulus,
        byteArrayOf(1, 0, 1),
        TestRsaKey.privateExponent,
        TestRsaKey.prime1,
        TestRsaKey.prime2,
        TestRsaKey.exponent1,
        TestRsaKey.exponent2,
        TestRsaKey.coefficient,
    )
    val keyData = CFBridgingRetain(der.toNSData()) as CFDataRef?
    val input = CFBridgingRetain(ciphertext.toNSData()) as CFDataRef?
    val attributes = CFDictionaryCreateMutable(null, 2.convert(), kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
    CFDictionaryAddValue(attributes, kSecAttrKeyType, kSecAttrKeyTypeRSA)
    CFDictionaryAddValue(attributes, kSecAttrKeyClass, kSecAttrKeyClassPrivate)
    try {
        val key = checkNotNull(SecKeyCreateWithData(keyData, attributes, null)) { "Couldn't import the test private key" }
        try {
            val data = checkNotNull(CFBridgingRelease(SecKeyCreateDecryptedData(key, kSecKeyAlgorithmRSAEncryptionPKCS1, input, null)) as? NSData)
            return ByteArray(data.length.toInt()).apply { usePinned { memcpy(it.addressOf(0), data.bytes, data.length) } }
        } finally {
            CFRelease(key)
        }
    } finally {
        CFRelease(attributes)
        CFRelease(input)
        CFRelease(keyData)
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun ByteArray.toNSData(): NSData = usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }
