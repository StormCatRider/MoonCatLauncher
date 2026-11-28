package app.mooncat.launcher.core

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypted local backup, format "MCLB" version 1:
 *
 *   magic "MCLB" (4) | version (1) | salt (16) | nonce (12) | AES-256-GCM ciphertext + tag
 *
 * The key comes from PBKDF2-HMAC-SHA256 with 600 000 iterations. The 33-byte header is
 * authenticated as associated data, so changing any header byte makes decryption fail.
 * The plaintext is a UTF-8 JSON object of the launcher's stored values.
 */
class BackupCrypto(private val iterations: Int = DEFAULT_ITERATIONS) {

    enum class Error { PASSWORD_TOO_SHORT, NOT_A_BACKUP, UNSUPPORTED_VERSION, WRONG_PASSWORD_OR_DAMAGED, TOO_LARGE, INVALID_CONTENT }

    class BackupException(val error: Error) : Exception(error.name)

    fun encrypt(payload: Map<String, String>, password: CharArray, random: SecureRandom = SecureRandom()): ByteArray {
        if (password.size < MIN_PASSWORD) throw BackupException(Error.PASSWORD_TOO_SHORT)
        val plain = Json.write(payload).toByteArray(Charsets.UTF_8)
        if (plain.size > MAX_PLAIN) throw BackupException(Error.TOO_LARGE)
        val salt = ByteArray(SALT_LEN).also { random.nextBytes(it) }
        val nonce = ByteArray(NONCE_LEN).also { random.nextBytes(it) }
        val header = ByteBuffer.allocate(HEADER_LEN).put(MAGIC).put(VERSION).put(salt).put(nonce).array()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(header)
        val body = cipher.doFinal(plain)
        return header + body
    }

    fun decrypt(data: ByteArray, password: CharArray): Map<String, String> {
        if (data.size > MAX_FILE) throw BackupException(Error.TOO_LARGE)
        if (data.size < HEADER_LEN + TAG_BITS / 8) throw BackupException(Error.NOT_A_BACKUP)
        if (!data.copyOfRange(0, 4).contentEquals(MAGIC)) throw BackupException(Error.NOT_A_BACKUP)
        if (data[4] != VERSION) throw BackupException(Error.UNSUPPORTED_VERSION)
        val header = data.copyOfRange(0, HEADER_LEN)
        val salt = data.copyOfRange(5, 5 + SALT_LEN)
        val nonce = data.copyOfRange(5 + SALT_LEN, HEADER_LEN)
        val plain = try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, deriveKey(password, salt), GCMParameterSpec(TAG_BITS, nonce))
            cipher.updateAAD(header)
            cipher.doFinal(data, HEADER_LEN, data.size - HEADER_LEN)
        } catch (e: GeneralSecurityException) {
            throw BackupException(Error.WRONG_PASSWORD_OR_DAMAGED)
        }
        val parsed = try {
            Json.parseObject(String(plain, Charsets.UTF_8))
        } catch (e: Exception) {
            throw BackupException(Error.INVALID_CONTENT)
        }
        val out = LinkedHashMap<String, String>()
        for ((k, v) in parsed) {
            out[k] = v as? String ?: throw BackupException(Error.INVALID_CONTENT)
        }
        return out
    }

    private fun deriveKey(password: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            return SecretKeySpec(bytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    companion object {
        const val DEFAULT_ITERATIONS = 600_000
        const val MIN_PASSWORD = 8
        const val SALT_LEN = 16
        const val NONCE_LEN = 12
        const val HEADER_LEN = 4 + 1 + SALT_LEN + NONCE_LEN
        const val TAG_BITS = 128
        const val MAX_PLAIN = 4 * 1024 * 1024
        const val MAX_FILE = MAX_PLAIN + HEADER_LEN + 64
        const val VERSION: Byte = 1
        val MAGIC = byteArrayOf('M'.code.toByte(), 'C'.code.toByte(), 'L'.code.toByte(), 'B'.code.toByte())
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
