package app.localmind.assistant.data.files

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * (2.97) One file's bytes, sealed: a mark that says so, a fresh random number, and the content under
 * AES-256-GCM, which also shows any change to it. The mark starts with a byte no text, picture or
 * handwriting file begins with, so a sealed file is told from a plain one by its first eight bytes.
 */
class SealedBox(key: ByteArray) {
    init { require(key.size == KEY_BYTES) { "A sealing key is $KEY_BYTES bytes" } }

    private val secret = SecretKeySpec(key, "AES")

    fun seal(plain: ByteArray): ByteArray {
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.ENCRYPT_MODE, secret, GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(MARK)
        val out = ByteArray(MARK.size + IV_BYTES + cipher.getOutputSize(plain.size))
        MARK.copyInto(out)
        iv.copyInto(out, MARK.size)
        val n = cipher.doFinal(plain, 0, plain.size, out, MARK.size + IV_BYTES)
        return if (MARK.size + IV_BYTES + n == out.size) out else out.copyOf(MARK.size + IV_BYTES + n)
    }

    /** What [sealed] holds. Throws when it was changed, cut short, or sealed with another key. */
    fun open(sealed: ByteArray): ByteArray {
        require(isSealed(sealed) && sealed.size >= OVERHEAD) { "Not a sealed file" }
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.DECRYPT_MODE, secret, GCMParameterSpec(TAG_BITS, sealed, MARK.size, IV_BYTES))
        cipher.updateAAD(MARK)
        return cipher.doFinal(sealed, MARK.size + IV_BYTES, sealed.size - MARK.size - IV_BYTES)
    }

    companion object {
        const val KEY_BYTES = 32
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private const val CIPHER = "AES/GCM/NoPadding"
        /** 0x89 "SLS" CR LF ^Z, then the version of this layout (as PNG marks its files). */
        val MARK = byteArrayOf(0x89.toByte(), 0x53, 0x4C, 0x53, 0x0D, 0x0A, 0x1A, 0x01)
        /** How much longer a sealed file is than what it holds. */
        const val OVERHEAD = 8 + IV_BYTES + TAG_BITS / 8
        private val random = SecureRandom()

        fun isSealed(bytes: ByteArray): Boolean = bytes.size >= MARK.size && MARK.indices.all { bytes[it] == MARK[it] }

        fun newKey(): ByteArray = ByteArray(KEY_BYTES).also(random::nextBytes)
    }
}
