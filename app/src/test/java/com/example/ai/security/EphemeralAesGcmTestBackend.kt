package com.example.ai.security

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Software AES-GCM cipher backend used exclusively in unit / Robolectric tests
 * where the AndroidKeyStore hardware/OS provider is unavailable.
 */
class EphemeralAesGcmTestBackend(
  rawKeyBytes: ByteArray = ByteArray(32).also { SecureRandom().nextBytes(it) },
) : KeystoreCipherBackend {
  override val isHardwareBacked: Boolean = false
  private var keySpec = SecretKeySpec(rawKeyBytes, "AES")
  private val rng = SecureRandom()

  override fun encrypt(plaintext: ByteArray): Pair<ByteArray, ByteArray> {
    val iv = ByteArray(12).also { rng.nextBytes(it) }
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(128, iv))
    return iv to cipher.doFinal(plaintext)
  }

  override fun decrypt(iv: ByteArray, ciphertext: ByteArray): ByteArray {
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(128, iv))
    return cipher.doFinal(ciphertext)
  }

  override fun resetKey() {
    val fresh = ByteArray(32).also { rng.nextBytes(it) }
    keySpec = SecretKeySpec(fresh, "AES")
  }
}
