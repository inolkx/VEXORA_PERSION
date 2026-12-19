package com.vexora.app.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts the stored server and subscription links with a key that lives in the
 * Android Keystore. The key never leaves the secure chip, so a copied preferences
 * file or a rooted file dump is useless without the device itself.
 *
 * Sealed values look like `vxenc1:<base64 iv+cipher>`. Text without the prefix is
 * older, plain-text data: it is read as is and re-sealed on the next write.
 */
object SecureStore {

    private const val KEYSTORE = "AndroidKeyStore"
    private const val ALIAS = "vexora_links_key"
    private const val PREFIX = "vxenc1:"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_SIZE = 12
    private const val TAG_BITS = 128

    /** Wraps [plain]. If the keystore fails, stores the text as is so the app keeps working. */
    fun seal(plain: String): String = try {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + encrypted.size)
        iv.copyInto(combined, 0)
        encrypted.copyInto(combined, iv.size)
        PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
    } catch (e: Exception) {
        plain
    }

    /** Reverses [seal]. Unsealed text (older installs) is returned unchanged. */
    fun unseal(raw: String): String {
        if (!raw.startsWith(PREFIX)) return raw
        return try {
            val combined = Base64.decode(raw.removePrefix(PREFIX), Base64.NO_WRAP)
            check(combined.size > IV_SIZE) { "too short" }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, combined.copyOfRange(0, IV_SIZE)))
            String(cipher.doFinal(combined, IV_SIZE, combined.size - IV_SIZE), Charsets.UTF_8)
        } catch (e: Exception) {
            // The key is unusable (e.g. the data was moved to another device).
            // Keep the original text: it cannot be wiped by a failed read.
            raw
        }
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }
}
