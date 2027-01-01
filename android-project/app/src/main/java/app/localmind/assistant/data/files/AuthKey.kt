package app.localmind.assistant.data.files

import android.app.KeyguardManager
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** (2.99) The key that only your fingerprint (or the device's PIN) lets be used, once each time. */
interface AuthKey {
    class Gone : Exception("The screen lock changed, so the device let go of the key.")

    /** Whether the device has a screen lock at all. */
    fun possible(): Boolean
    /** A new key, in place of any old one, ready to wrap once you've said it's you. */
    fun toWrap(): Cipher
    /** Ready to unwrap what [toWrap]'s cipher made with [iv]. Throws [Gone] when the key isn't there any more. */
    fun toUnwrap(iv: ByteArray): Cipher
}

/**
 * In Android's Keystore. Every use needs its own fingerprint or PIN, checked by the secure hardware, not by
 * the app. A new finger doesn't void it (the PIN opens it anyway); taking the screen lock off does.
 */
class KeystoreAuthKey(private val context: Context, private val alias: String = "slothllama-locks") : AuthKey {
    private fun store() = KeyStore.getInstance(STORE).apply { load(null) }

    override fun possible(): Boolean = context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    override fun toWrap(): Cipher {
        runCatching { store().deleteEntry(alias) }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(true)
                .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL)
                .build()
        )
        return Cipher.getInstance(CIPHER).apply { init(Cipher.ENCRYPT_MODE, generator.generateKey()) }
    }

    override fun toUnwrap(iv: ByteArray): Cipher {
        val key = store().getKey(alias, null) as? SecretKey ?: throw AuthKey.Gone()
        return try {
            Cipher.getInstance(CIPHER).apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv)) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            throw AuthKey.Gone()
        }
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val CIPHER = "AES/GCM/NoPadding"
    }
}
