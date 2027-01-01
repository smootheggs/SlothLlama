package app.localmind.assistant.data.files

import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.PublicKey
import java.security.spec.MGF1ParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec

/**
 * (2.99) One locked file: its own random AES-256 key, wrapped for the lock's public key (RSA-3072, OAEP
 * with SHA-256), then the content under AES-256-GCM. Anyone holding the public key can lock; only the
 * private one opens. So what's changed while an item is open is locked as it's saved, and an app killed with
 * one open can put it away at its next start without asking for a finger.
 */
object LockBox {
    private const val RSA_BITS = 3072
    private const val KEY = 32
    private const val IV = 12
    private const val TAG = 128
    /** 0x89 "SLK" CR LF ^Z, then the layout's version. */
    val MARK = byteArrayOf(0x89.toByte(), 0x53, 0x4C, 0x4B, 0x0D, 0x0A, 0x1A, 0x01)
    /** How much longer a locked file is than what it holds. */
    const val OVERHEAD = 8 + 2 + RSA_BITS / 8 + IV + TAG / 8

    fun isLocked(bytes: ByteArray): Boolean = bytes.size >= MARK.size && MARK.indices.all { bytes[it] == MARK[it] }

    fun newPair(): KeyPair = KeyPairGenerator.getInstance("RSA").apply { initialize(RSA_BITS) }.generateKeyPair()
    fun publicOf(x509: ByteArray): PublicKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(x509))
    fun privateOf(pkcs8: ByteArray): PrivateKey = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(pkcs8))

    private val oaep = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT)
    private fun rsa() = Cipher.getInstance("RSA/ECB/OAEPPadding")
    private fun aes(mode: Int, key: ByteArray, iv: ByteArray, mark: ByteArray) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG, iv))
        updateAAD(mark)
    }

    fun seal(to: PublicKey, plain: ByteArray): ByteArray {
        val fresh = SealedBox.newKey() + SealedBox.newKey().copyOf(IV)
        val key = fresh.copyOf(KEY)
        val iv = fresh.copyOfRange(KEY, KEY + IV)
        val wrapped = rsa().run { init(Cipher.ENCRYPT_MODE, to, oaep); doFinal(key) }
        val sealed = aes(Cipher.ENCRYPT_MODE, key, iv, MARK).doFinal(plain)
        // Once the key's gone from here only the private one can tell, so it's tried now.
        check(aes(Cipher.DECRYPT_MODE, key, iv, MARK).doFinal(sealed).contentEquals(plain)) { "It didn't lock as it should have." }
        key.fill(0)
        return MARK + byteArrayOf((wrapped.size shr 8).toByte(), wrapped.size.toByte()) + wrapped + iv + sealed
    }

    /** What [sealed] holds. Throws when it was changed, cut short, or locked for another key. */
    fun open(with: PrivateKey, sealed: ByteArray): ByteArray {
        require(isLocked(sealed) && sealed.size > MARK.size + 2) { "Not a locked file" }
        val n = ((sealed[MARK.size].toInt() and 0xFF) shl 8) or (sealed[MARK.size + 1].toInt() and 0xFF)
        val at = MARK.size + 2
        require(n in 1..1024 && sealed.size >= at + n + IV + TAG / 8) { "Cut short" }
        val key = rsa().run { init(Cipher.DECRYPT_MODE, with, oaep); doFinal(sealed, at, n) }
        require(key.size == KEY) { "Not a locked file's key" }
        val iv = sealed.copyOfRange(at + n, at + n + IV)
        return aes(Cipher.DECRYPT_MODE, key, iv, MARK).doFinal(sealed, at + n + IV, sealed.size - at - n - IV).also { key.fill(0) }
    }
}
