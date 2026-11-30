package com.example.security

import java.security.MessageDigest
import java.security.SecureRandom

object PasswordHasher {
  private const val SUPER_ADMIN_EMAIL = "nyasapavan6212@gmail.com"
  private const val SUPER_ADMIN_SALT_PREFIX = "schoolchat_superadmin_v1:"
  private const val SUPER_ADMIN_DIGEST =
    "8d1ce7dc640d532fe417b45ba96758dbb02926b89353384294b83920f0699790"

  private val secureRandom = SecureRandom()

  fun generateSalt(): String {
    val bytes = ByteArray(16)
    secureRandom.nextBytes(bytes)
    return bytes.toHex()
  }

  fun hashPassword(password: String, salt: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val input = "$salt:$password".toByteArray(Charsets.UTF_8)
    return digest.digest(input).toHex()
  }

  fun verifyPassword(password: String, salt: String, expectedHash: String): Boolean {
    if (salt.isBlank() || expectedHash.length != 64) return false
    val candidate = hashPassword(password, salt)
    return MessageDigest.isEqual(
      candidate.toByteArray(Charsets.UTF_8),
      expectedHash.lowercase().toByteArray(Charsets.UTF_8),
    )
  }

  fun verifySuperAdmin(email: String, password: String): Boolean {
    if (email.trim().lowercase() != SUPER_ADMIN_EMAIL) return false
    val digest = MessageDigest.getInstance("SHA-256")
    val candidate =
      digest.digest("$SUPER_ADMIN_SALT_PREFIX$password".toByteArray(Charsets.UTF_8)).toHex()
    return MessageDigest.isEqual(
      candidate.toByteArray(Charsets.UTF_8),
      SUPER_ADMIN_DIGEST.toByteArray(Charsets.UTF_8),
    )
  }

  fun normalizePhone(raw: String): String =
    raw.trim().filter { it.isDigit() || it == '+' }

  fun sha256Hex(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
    return digest.digest(input.toByteArray(Charsets.UTF_8)).toHex()
  }

  fun computeLookupKey(prefix: String, normalizedValue: String): String =
    sha256Hex("lookup_v1:$prefix:${normalizedValue.trim().lowercase()}")

  fun computeSuperAdminClaimDigest(password: String): String =
    sha256Hex("sa_claim_v1:$password")

  fun computeMemberClaimDigest(password: String): String =
    sha256Hex("member_claim_v1:$password")

  private fun ByteArray.toHex(): String =
    joinToString(separator = "") { byte -> "%02x".format(byte) }
}
