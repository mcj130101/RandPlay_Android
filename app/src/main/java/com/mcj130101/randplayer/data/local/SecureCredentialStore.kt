package com.mcj130101.randplayer.data.local

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

data class SmbCredential(
    val username: String,
    val password: String,
    val domain: String?
)

/**
 * Stores SMB credentials encrypted with an AES-256-GCM key that lives in the Android Keystore
 * (never leaves secure hardware where available). Replaces the deprecated
 * androidx.security EncryptedSharedPreferences; existing data is migrated once.
 *
 * The prefs file is excluded from backups: keystore keys don't travel with a backup, so
 * restored ciphertext would be unreadable anyway.
 */
@Singleton
class SecureCredentialStore @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    init {
        migrateLegacy()
    }

    @Synchronized
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val out = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    private fun decrypt(encoded: String): String? = try {
        val bytes = Base64.decode(encoded, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_SIZE))
        String(cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE), Charsets.UTF_8)
    } catch (e: Exception) {
        Log.w(TAG, "Could not decrypt credential", e)
        null
    }

    fun saveCredential(credentialId: String, username: String, password: String, domain: String?) {
        prefs.edit {
            putString("${credentialId}_user", encrypt(username))
            putString("${credentialId}_pass", encrypt(password))
            if (domain != null) putString("${credentialId}_domain", encrypt(domain)) else remove("${credentialId}_domain")
        }
    }

    fun getCredential(credentialId: String): SmbCredential? {
        val username = prefs.getString("${credentialId}_user", null)?.let(::decrypt) ?: return null
        val password = prefs.getString("${credentialId}_pass", null)?.let(::decrypt) ?: return null
        val domain = prefs.getString("${credentialId}_domain", null)?.let(::decrypt)
        return SmbCredential(username, password, domain)
    }

    fun deleteCredential(credentialId: String) {
        prefs.edit {
            remove("${credentialId}_user")
            remove("${credentialId}_pass")
            remove("${credentialId}_domain")
        }
    }

    /** One-time copy from the old EncryptedSharedPreferences file, then delete it. */
    @Suppress("DEPRECATION")
    private fun migrateLegacy() {
        val legacyFile = File(context.applicationInfo.dataDir, "shared_prefs/$LEGACY_PREFS.xml")
        if (!legacyFile.exists()) return
        try {
            val masterKey = androidx.security.crypto.MasterKey.Builder(context)
                .setKeyScheme(androidx.security.crypto.MasterKey.KeyScheme.AES256_GCM)
                .build()
            val legacy = androidx.security.crypto.EncryptedSharedPreferences.create(
                context, LEGACY_PREFS, masterKey,
                androidx.security.crypto.EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                androidx.security.crypto.EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
            prefs.edit {
                legacy.all.forEach { (k, v) -> if (v is String) putString(k, encrypt(v)) }
            }
        } catch (e: Exception) {
            // Unreadable (e.g. restored from another device): user will need to re-enter passwords.
            Log.w(TAG, "Legacy credential migration failed", e)
        }
        context.deleteSharedPreferences(LEGACY_PREFS)
    }

    private companion object {
        const val TAG = "SecureCredentialStore"
        const val PREFS = "credentials_v2"
        const val LEGACY_PREFS = "secure_credentials"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "randplayer_credentials"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
    }
}
