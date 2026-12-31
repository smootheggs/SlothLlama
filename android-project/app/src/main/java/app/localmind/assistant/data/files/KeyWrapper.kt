package app.localmind.assistant.data.files

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec

/** (2.97) Wraps the sealing key, so that what's on the disk is of no use without this tablet. */
interface KeyWrapper {
    /** Makes the wrapping key if there isn't one yet. */
    fun wrap(key: ByteArray): ByteArray
    /** Never makes one: a missing wrapping key is an error, not a new start. */
    fun unwrap(wrapped: ByteArray): ByteArray
    /** Whether the wrapping key lives in secure hardware (null: can't be told). */
    fun inHardware(): Boolean?
}

/**
 * The wrapping key in Android's Keystore: made in the tablet's secure hardware, and never readable, by
 * this app either. It asks for no fingerprint and doesn't depend on the screen lock, so changing
 * the PIN or adding a finger doesn't void it, and overnight work can go on.
 */
class KeystoreWrapper(private val alias: String = "slothllama-files") : KeyWrapper {
    private fun store() = KeyStore.getInstance(STORE).apply { load(null) }

    override fun wrap(key: ByteArray): ByteArray {
        val secret = store().getKey(alias, null) as? SecretKey ?: make()
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.ENCRYPT_MODE, secret)
        return cipher.iv + cipher.doFinal(key)
    }

    override fun unwrap(wrapped: ByteArray): ByteArray {
        val secret = store().getKey(alias, null) as? SecretKey ?: error("The tablet's secure storage no longer has the key.")
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(128, wrapped, 0, IV))
        return cipher.doFinal(wrapped, IV, wrapped.size - IV)
    }

    override fun inHardware(): Boolean? = runCatching {
        val secret = store().getKey(alias, null) as SecretKey
        val info = SecretKeyFactory.getInstance(secret.algorithm, STORE).getKeySpec(secret, KeyInfo::class.java) as KeyInfo
        info.securityLevel == KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT || info.securityLevel == KeyProperties.SECURITY_LEVEL_STRONGBOX
    }.getOrNull()

    private fun make(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val CIPHER = "AES/GCM/NoPadding"
        const val IV = 12
    }
}
