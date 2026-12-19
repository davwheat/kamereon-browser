package dev.davwheat.kamereonbrowser.data.impl.session

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.davwheat.kamereonbrowser.data.impl.di.SessionPreferences
import dev.davwheat.kamereonbrowser.data.model.Brand
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal data class StoredSession(
    val brand: Brand,
    val refreshToken: String? = null,
    val userId: String? = null,
)

internal interface TokenStore {
    suspend fun load(): StoredSession?

    suspend fun save(session: StoredSession)

    suspend fun clear()
}

internal class EncryptedTokenStore @Inject constructor(
    @param:SessionPreferences private val dataStore: DataStore<Preferences>,
    private val cipher: KeystoreCipher,
) : TokenStore {
    override suspend fun load(): StoredSession? {
        val sealed = dataStore.data.first()[SESSION] ?: return null
        // A key lost to a backup restore or a device reset makes the value unreadable: start signed out.
        val session = try {
            val payload = Json.decodeFromString(Payload.serializer(), cipher.decrypt(sealed))
            StoredSession(Brand.valueOf(payload.brand), payload.refreshToken, payload.userId)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
        if (session == null) clear()
        return session
    }

    override suspend fun save(session: StoredSession) {
        val payload = Payload(session.brand.name, session.refreshToken, session.userId)
        val sealed = cipher.encrypt(Json.encodeToString(Payload.serializer(), payload))
        dataStore.edit { it[SESSION] = sealed }
    }

    override suspend fun clear() {
        dataStore.edit { it.clear() }
    }

    @Serializable
    private data class Payload(val brand: String, val refreshToken: String? = null, val userId: String? = null)

    private companion object {
        val SESSION = stringPreferencesKey("session_v1")
    }
}

/** AES-GCM with a non-exportable Android Keystore key. Output is Base64 of the IV followed by the ciphertext. */
internal class KeystoreCipher @Inject constructor() {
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
