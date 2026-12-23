package com.example.core

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Provides salted PBKDF2-HMAC-SHA256 password hashing and constant-time verification
 * so plaintext passwords are never persisted or exposed.
 */
object SecurityUtils {
  private const val ITERATIONS = 12_000
  private const val KEY_LENGTH_BITS = 256
  private const val SALT_BYTES = 16
  private val secureRandom = SecureRandom()

  fun hashPassword(password: String): String {
    val salt = ByteArray(SALT_BYTES)
    secureRandom.nextBytes(salt)
    val hash = pbkdf2(password.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
    val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
    val hashB64 = Base64.encodeToString(hash, Base64.NO_WRAP)
    return listOf("pbkdf2", ITERATIONS.toString(), saltB64, hashB64).joinToString("$")
  }

  fun verifyPassword(password: String, storedHash: String): Boolean {
    val parts = storedHash.split("$")
    if (parts.size != 4 || parts[0] != "pbkdf2") return false
    val iterations = parts[1].toIntOrNull() ?: return false
    return runCatching {
      val salt = Base64.decode(parts[2], Base64.NO_WRAP)
      val expected = Base64.decode(parts[3], Base64.NO_WRAP)
      val actual = pbkdf2(password.toCharArray(), salt, iterations, expected.size * 8)
      MessageDigest.isEqual(expected, actual)
    }.getOrDefault(false)
  }

  fun generateSessionToken(): String {
    val bytes = ByteArray(32)
    secureRandom.nextBytes(bytes)
    return bytes.joinToString("") { "%02x".format(it) }
  }

  private fun pbkdf2(
    password: CharArray,
    salt: ByteArray,
    iterations: Int,
    keyLengthBits: Int
  ): ByteArray {
    val spec = PBEKeySpec(password, salt, iterations, keyLengthBits)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    return try {
      factory.generateSecret(spec).encoded
    } finally {
      spec.clearPassword()
    }
  }
}
