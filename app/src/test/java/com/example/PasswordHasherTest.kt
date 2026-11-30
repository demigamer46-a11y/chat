package com.example

import com.example.security.PasswordHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordHasherTest {
  @Test
  fun superAdminCredentialsVerifyExactMatch() {
    assertTrue(PasswordHasher.verifySuperAdmin("nyasapavan6212@gmail.com", "Nyasa@6212"))
    assertTrue(PasswordHasher.verifySuperAdmin(" NYASAPAVAN6212@GMAIL.COM ", "Nyasa@6212"))
    assertFalse(PasswordHasher.verifySuperAdmin("nyasapavan6212@gmail.com", "nyasa@6212"))
    assertFalse(PasswordHasher.verifySuperAdmin("other@gmail.com", "Nyasa@6212"))
  }

  @Test
  fun saltedPasswordHashVerifiesCorrectly() {
    val salt = PasswordHasher.generateSalt()
    val hash = PasswordHasher.hashPassword("Student@123", salt)
    assertTrue(PasswordHasher.verifyPassword("Student@123", salt, hash))
    assertFalse(PasswordHasher.verifyPassword("WrongPass", salt, hash))
  }

  @Test
  fun phoneNormalizationStripsFormatting() {
    assertEquals("9876543210", PasswordHasher.normalizePhone("(987) 654-3210"))
    assertEquals("+19876543210", PasswordHasher.normalizePhone("+1 (987) 654-3210"))
    assertEquals("12345", PasswordHasher.normalizePhone("  123 45  "))
  }
}
