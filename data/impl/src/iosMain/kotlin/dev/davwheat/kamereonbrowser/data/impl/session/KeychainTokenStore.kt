package dev.davwheat.kamereonbrowser.data.impl.session

import dev.davwheat.kamereonbrowser.providers.api.StoredSession
import dev.davwheat.kamereonbrowser.providers.api.decodeStoredSession
import dev.davwheat.kamereonbrowser.providers.api.encodeStoredSession
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import platform.posix.memcpy

/** Keeps the session as a generic password in the Keychain, readable after the first unlock on this device only. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class KeychainTokenStore : TokenStore {
    private val mutex = Mutex()

    override suspend fun load(): StoredSession? = keychain {
        val bytes = read() ?: return@keychain null
        // A value that the app can't read starts it signed out, as a lost key does on Android.
        val session = try {
            decodeStoredSession(bytes.decodeToString())
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        if (session == null) delete()
        session
    }

    override suspend fun save(session: StoredSession) = keychain {
        write(encodeStoredSession(session).encodeToByteArray())
    }

    override suspend fun clear() = keychain { delete() }

    private suspend fun <T> keychain(block: () -> T): T = mutex.withLock { withContext(Dispatchers.IO) { block() } }

    /** Returns `null` when there's no item, or when the Keychain can't give it, for example before the first unlock. */
    private fun read(): ByteArray? = memScoped {
        val result = alloc<CFTypeRefVar>()
        val status = withQuery(kSecReturnData to kCFBooleanTrue, kSecMatchLimit to kSecMatchLimitOne) { query ->
            SecItemCopyMatching(query, result.ptr)
        }
        if (status != errSecSuccess) return@memScoped null
        val data = CFBridgingRelease(result.value) as? NSData ?: return@memScoped null
        ByteArray(data.length.toInt()).apply {
            if (isNotEmpty()) usePinned { memcpy(it.addressOf(0), data.bytes, data.length) }
        }
    }

    private fun write(bytes: ByteArray) {
        val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.convert()) }
        val value = CFBridgingRetain(data)
        try {
            val attributes = dictionary(kSecValueData to value, kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
            val updated = try {
                withQuery { query -> SecItemUpdate(query, attributes) }
            } finally {
                CFRelease(attributes)
            }
            if (updated == errSecItemNotFound) {
                val added = withQuery(kSecValueData to value, kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly) { query ->
                    SecItemAdd(query, null)
                }
                check(added == errSecSuccess) { "Couldn't add the session to the Keychain: status $added" }
            } else {
                check(updated == errSecSuccess) { "Couldn't update the session in the Keychain: status $updated" }
            }
        } finally {
            CFRelease(value)
        }
    }

    private fun delete() {
        val status = withQuery { query -> SecItemDelete(query) }
        check(status == errSecSuccess || status == errSecItemNotFound) { "Couldn't delete the session from the Keychain: status $status" }
    }

    private fun <T> withQuery(vararg extra: Pair<CFTypeRef?, CFTypeRef?>, block: (CFMutableDictionaryRef?) -> T): T {
        val service = CFBridgingRetain(SERVICE)
        val account = CFBridgingRetain(ACCOUNT)
        val query = dictionary(kSecClass to kSecClassGenericPassword, kSecAttrService to service, kSecAttrAccount to account, *extra)
        return try {
            block(query)
        } finally {
            CFRelease(query)
            CFRelease(service)
            CFRelease(account)
        }
    }

    private fun dictionary(vararg entries: Pair<CFTypeRef?, CFTypeRef?>): CFMutableDictionaryRef? {
        val dictionary = CFDictionaryCreateMutable(null, entries.size.convert(), kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        entries.forEach { (key, value) -> CFDictionaryAddValue(dictionary, key, value) }
        return dictionary
    }

    private companion object {
        const val SERVICE = "dev.davwheat.kamereonbrowser.session"
        const val ACCOUNT = "session_v1"
    }
}
