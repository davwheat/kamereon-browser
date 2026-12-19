package dev.davwheat.kamereonbrowser.data.impl.session

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.davwheat.kamereonbrowser.data.impl.di.SessionPreferences
import dev.davwheat.kamereonbrowser.providers.api.StoredSession
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class EncryptedTokenStore(
    @param:SessionPreferences private val dataStore: DataStore<Preferences>,
    private val cipher: KeystoreCipher,
) : TokenStore {
    override suspend fun load(): List<StoredSession> {
        val sealed = dataStore.data.first()[SESSION] ?: return emptyList()
        // A key lost to a backup restore or a device reset makes the value unreadable: start signed out.
        val sessions = try {
            decodeStoredSessions(cipher.decrypt(sealed))
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        if (sessions.isNullOrEmpty()) save(emptyList())
        return sessions.orEmpty()
    }

    override suspend fun save(sessions: List<StoredSession>) {
        if (sessions.isEmpty()) {
            dataStore.edit { it.clear() }
            return
        }
        val sealed = cipher.encrypt(encodeStoredSessions(sessions))
        dataStore.edit { it[SESSION] = sealed }
    }

    private companion object {
        // The key from the single-account versions: its value now holds every account, and the old shape still decodes.
        val SESSION = stringPreferencesKey("session_v1")
    }
}

/** AES-GCM with a non-exportable Android Keystore key. Output is Base64 of the IV followed by the ciphertext. */
@Inject
internal class KeystoreCipher {
    fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        val sealed = cipher.iv + cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(sealed)
    }

    fun decrypt(encoded: String): String {
        val sealed = Base64.getDecoder().decode(encoded)
        if (sealed.size <= IV_BYTES) throw GeneralSecurityException("Sealed value is too short")
        val cipher = Cipher.getInstance(TRANSFORMATION).apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
        }
        return cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES).toString(Charsets.UTF_8)
    }

    @Synchronized
    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "kamereon_session"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
