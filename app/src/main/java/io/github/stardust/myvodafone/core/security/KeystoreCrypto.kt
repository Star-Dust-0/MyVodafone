package io.github.stardust.myvodafone.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * AES-256-GCM under a key generated inside the Android keystore: the key never leaves it, so a copy
 * of the stored text is useless on another device.
 *
 * <p>The packed shape is one length byte, the IV, then the sealed body, exactly what v1.0.4 wrote
 * under the same alias. That is deliberate: a session saved by the released build has to be readable
 * after the upgrade, so the person is not asked to sign in again.
 */
class KeystoreCrypto(private val alias: String = DEFAULT_ALIAS) : SecretBox {

    override fun seal(plain: String): String? = try {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val body = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val packed = ByteArray(1 + iv.size + body.size)
        packed[0] = iv.size.toByte()
        System.arraycopy(iv, 0, packed, 1, iv.size)
        System.arraycopy(body, 0, packed, 1 + iv.size, body.size)
        Base64.encodeToString(packed, Base64.NO_WRAP)
    } catch (unwritable: Exception) {
        null
    }

    override fun open(stored: String): String? = try {
        val raw = Base64.decode(stored, Base64.NO_WRAP)
        val ivLength = raw[0].toInt()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 1, ivLength))
        String(cipher.doFinal(raw, 1 + ivLength, raw.size - 1 - ivLength), Charsets.UTF_8)
    } catch (unusable: Exception) {
        // A key the device invalidated, a payload from another install, or damaged bytes.
        null
    }

    override fun reset() {
        try {
            val store = KeyStore.getInstance(ANDROID_KEYSTORE)
            store.load(null)
            if (store.containsAlias(alias)) store.deleteEntry(alias)
        } catch (unavailable: Exception) {
            // Nothing to forget.
        }
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE)
        store.load(null)
        if (store.containsAlias(alias)) {
            try {
                return store.getKey(alias, null) as SecretKey
            } catch (invalidated: UnrecoverableKeyException) {
                // A new lock screen or a restored backup invalidated it: drop it and make a new one.
                store.deleteEntry(alias)
            }
        }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        /** The alias v1.0.4 used, kept so the old session opens with the same key. */
        const val DEFAULT_ALIAS = "myvodafone.session"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
