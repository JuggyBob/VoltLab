package com.example.ai.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.ai.model.AiProviderId
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.KeyStore
import java.security.SecureRandom
import java.security.UnrecoverableKeyException
import java.util.UUID
import java.util.concurrent.locks.ReentrantReadWriteLock
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.read
import kotlin.concurrent.write

data class AiKeyMetadata(
  val providerId: AiProviderId,
  val isConfigured: Boolean,
  val maskedPreview: String = "",
  val updatedAtMillis: Long = 0L,
)

enum class VaultKeyStatus {
  HEALTHY,
  RECOVERED_AFTER_INVALIDATION,
  UNAVAILABLE,
}

@Serializable
private data class EncryptedKeyEntry(
  val ivBase64: String,
  val ciphertextBase64: String,
  val maskedPreview: String,
  val updatedAtMillis: Long,
)

@Serializable
private data class EncryptedVaultFile(
  val version: Int = 1,
  val entries: Map<String, EncryptedKeyEntry> = emptyMap(),
)

interface KeystoreCipherBackend {
  val isHardwareBacked: Boolean
  fun encrypt(plaintext: ByteArray): Pair<ByteArray, ByteArray>
  fun decrypt(iv: ByteArray, ciphertext: ByteArray): ByteArray
  fun resetKey()
}

class AndroidKeystoreCipherBackend(
  private val context: Context,
  private val keyAlias: String = DEFAULT_KEY_ALIAS,
) : KeystoreCipherBackend {
  override val isHardwareBacked: Boolean = true

  private fun loadOrCreateKey(): SecretKey {
    val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    val existing =
      try {
        ks.getKey(keyAlias, null) as? SecretKey
      } catch (_: UnrecoverableKeyException) {
        ks.deleteEntry(keyAlias)
        null
      }
    if (existing != null) return existing

    val useStrongBox =
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE)

    fun generate(strongBox: Boolean): SecretKey {
      val specBuilder =
        KeyGenParameterSpec.Builder(
          keyAlias,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
          .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
          .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
          .setKeySize(256)
          .setRandomizedEncryptionRequired(true)
      if (strongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        specBuilder.setIsStrongBoxBacked(true)
      }
      val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
      keyGen.init(specBuilder.build())
      return keyGen.generateKey()
    }

    return if (useStrongBox) {
      runCatching { generate(strongBox = true) }.getOrElse { generate(strongBox = false) }
    } else {
      generate(strongBox = false)
    }
  }

  override fun encrypt(plaintext: ByteArray): Pair<ByteArray, ByteArray> {
    val cipher = Cipher.getInstance(TRANSFORMATION)
    val key = loadOrCreateKey()
    try {
      cipher.init(Cipher.ENCRYPT_MODE, key)
    } catch (_: KeyPermanentlyInvalidatedException) {
      resetKey()
      cipher.init(Cipher.ENCRYPT_MODE, loadOrCreateKey())
    }
    val ciphertext = cipher.doFinal(plaintext)
    val iv = cipher.iv
    return iv to ciphertext
  }

  override fun decrypt(iv: ByteArray, ciphertext: ByteArray): ByteArray {
    val key = loadOrCreateKey()
    val cipher = Cipher.getInstance(TRANSFORMATION)
    val spec = GCMParameterSpec(GCM_TAG_BITS, iv)
    cipher.init(Cipher.DECRYPT_MODE, key, spec)
    return cipher.doFinal(ciphertext)
  }

  override fun resetKey() {
    runCatching {
      val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      if (ks.containsAlias(keyAlias)) {
        ks.deleteEntry(keyAlias)
      }
    }
  }

  companion object {
    const val ANDROID_KEYSTORE = "AndroidKeyStore"
    const val DEFAULT_KEY_ALIAS = "voltlab_ai_api_key_master_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
  }
}

/**
 * Fail-closed cipher backend used when AndroidKeyStore is unavailable on a real device.
 */
private object UnavailableKeystoreCipherBackend : KeystoreCipherBackend {
  override val isHardwareBacked: Boolean = false

  override fun encrypt(plaintext: ByteArray): Pair<ByteArray, ByteArray> {
    throw IllegalStateException("AndroidKeyStore is unavailable on this device.")
  }

  override fun decrypt(iv: ByteArray, ciphertext: ByteArray): ByteArray {
    throw IllegalStateException("AndroidKeyStore is unavailable on this device.")
  }

  override fun resetKey() {}
}

/**
 * In-memory random AES-GCM fallback enabled ONLY when running under Robolectric JVM tests
 * where the AndroidKeyStore provider is absent. Uses a random ephemeral key (never hardcoded).
 */
private class RobolectricEphemeralCipherBackend : KeystoreCipherBackend {
  override val isHardwareBacked: Boolean = false
  private val rng = SecureRandom()
  private var keySpec = newRandomKey()

  private fun newRandomKey(): SecretKeySpec {
    val bytes = ByteArray(32).also { rng.nextBytes(it) }
    return SecretKeySpec(bytes, "AES")
  }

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
    keySpec = newRandomKey()
  }
}

class AiKeyVault(
  private val storageFile: File,
  private val cipherBackend: KeystoreCipherBackend,
) {
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
  private val lock = ReentrantReadWriteLock()

  @Volatile
  var lastVaultStatus: VaultKeyStatus = VaultKeyStatus.HEALTHY
    private set

  fun saveApiKey(providerId: AiProviderId, rawKey: String): Boolean {
    val trimmed = rawKey.trim()
    if (trimmed.isEmpty()) {
      deleteApiKey(providerId)
      return true
    }
    return lock.write {
      val current = readVaultFileLocked()
      if (current == null) {
        lastVaultStatus = VaultKeyStatus.UNAVAILABLE
        return@write false
      }
      val plainBytes = trimmed.toByteArray(Charsets.UTF_8)
      val (iv, cipher) =
        try {
          cipherBackend.encrypt(plainBytes)
        } catch (_: Exception) {
          lastVaultStatus = VaultKeyStatus.UNAVAILABLE
          return@write false
        } finally {
          plainBytes.fill(0)
        }

      val entry =
        EncryptedKeyEntry(
          ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
          ciphertextBase64 = Base64.encodeToString(cipher, Base64.NO_WRAP),
          maskedPreview = formatMaskedPreview(trimmed),
          updatedAtMillis = System.currentTimeMillis(),
        )
      val next = current.copy(entries = current.entries + (providerId.name to entry))
      val written = runCatching { writeVaultFileLocked(next) }.isSuccess
      if (!written) {
        lastVaultStatus = VaultKeyStatus.UNAVAILABLE
        return@write false
      }
      lastVaultStatus = VaultKeyStatus.HEALTHY
      true
    }
  }

  fun getApiKey(providerId: AiProviderId): String? {
    var needsKeystoreReset = false
    val result =
      lock.read {
        val vault = readVaultFileLocked()
        if (vault == null) {
          lastVaultStatus = VaultKeyStatus.UNAVAILABLE
          return@read null
        }
        val entry = vault.entries[providerId.name] ?: return@read null
        try {
          val iv = Base64.decode(entry.ivBase64, Base64.NO_WRAP)
          val ciphertext = Base64.decode(entry.ciphertextBase64, Base64.NO_WRAP)
          val decrypted = cipherBackend.decrypt(iv, ciphertext)
          val keyText = String(decrypted, Charsets.UTF_8)
          decrypted.fill(0)
          lastVaultStatus = VaultKeyStatus.HEALTHY
          keyText
        } catch (_: KeyPermanentlyInvalidatedException) {
          needsKeystoreReset = true
          null
        } catch (_: UnrecoverableKeyException) {
          needsKeystoreReset = true
          null
        } catch (_: AEADBadTagException) {
          lastVaultStatus = VaultKeyStatus.UNAVAILABLE
          null
        } catch (_: Exception) {
          lastVaultStatus = VaultKeyStatus.UNAVAILABLE
          null
        }
      }
    if (needsKeystoreReset) {
      lock.write {
        recoverFromInvalidatedKeyLocked()
      }
    }
    return result
  }

  fun deleteApiKey(providerId: AiProviderId) {
    lock.write {
      val current = readVaultFileLocked() ?: return@write
      if (providerId.name !in current.entries) return@write
      val next = current.copy(entries = current.entries - providerId.name)
      runCatching { writeVaultFileLocked(next) }
    }
  }

  fun clearAllKeys() {
    lock.write {
      if (storageFile.exists()) {
        storageFile.delete()
      }
      cipherBackend.resetKey()
      lastVaultStatus = VaultKeyStatus.HEALTHY
    }
  }

  fun getAllKeyMetadata(): Map<AiProviderId, AiKeyMetadata> {
    return lock.read {
      val vault = readVaultFileLocked() ?: EncryptedVaultFile()
      AiProviderId.entries.associateWith { id ->
        val entry = vault.entries[id.name]
        if (entry == null) {
          AiKeyMetadata(providerId = id, isConfigured = false)
        } else {
          AiKeyMetadata(
            providerId = id,
            isConfigured = true,
            maskedPreview = entry.maskedPreview,
            updatedAtMillis = entry.updatedAtMillis,
          )
        }
      }
    }
  }

  fun allKnownSecretValues(): List<String> {
    var needsKeystoreReset = false
    val secrets =
      lock.read {
        val vault = readVaultFileLocked() ?: return@read emptyList()
        AiProviderId.entries.mapNotNull { id ->
          val entry = vault.entries[id.name] ?: return@mapNotNull null
          try {
            val iv = Base64.decode(entry.ivBase64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(entry.ciphertextBase64, Base64.NO_WRAP)
            val decrypted = cipherBackend.decrypt(iv, ciphertext)
            val keyText = String(decrypted, Charsets.UTF_8)
            decrypted.fill(0)
            keyText.takeIf { it.length >= 6 }
          } catch (_: KeyPermanentlyInvalidatedException) {
            needsKeystoreReset = true
            null
          } catch (_: UnrecoverableKeyException) {
            needsKeystoreReset = true
            null
          } catch (_: Exception) {
            null
          }
        }
      }
    if (needsKeystoreReset) {
      lock.write {
        recoverFromInvalidatedKeyLocked()
      }
    }
    return secrets
  }

  private fun recoverFromInvalidatedKeyLocked() {
    cipherBackend.resetKey()
    if (storageFile.exists()) {
      runCatching { storageFile.delete() }
    }
    lastVaultStatus = VaultKeyStatus.RECOVERED_AFTER_INVALIDATION
  }

  private fun readVaultFileLocked(): EncryptedVaultFile? {
    if (!storageFile.exists()) return EncryptedVaultFile()
    val raw = runCatching { storageFile.readText(Charsets.UTF_8) }.getOrNull() ?: return null
    return runCatching { json.decodeFromString<EncryptedVaultFile>(raw) }.getOrNull()
  }

  private fun writeVaultFileLocked(vault: EncryptedVaultFile) {
    val parent = storageFile.parentFile
    if (parent != null && !parent.exists()) {
      parent.mkdirs()
    }
    val tmp = File(parent, "${storageFile.name}.${UUID.randomUUID()}.tmp")
    val payloadBytes = json.encodeToString(vault).toByteArray(Charsets.UTF_8)
    try {
      FileOutputStream(tmp).use { fos ->
        fos.write(payloadBytes)
        fos.flush()
        runCatching { fos.fd.sync() }
      }
      tmp.setReadable(false, false)
      tmp.setReadable(true, true)
      tmp.setWritable(false, false)
      tmp.setWritable(true, true)
      if (!tmp.renameTo(storageFile)) {
        throw IOException("Atomic rename failed when writing encrypted key vault.")
      }
    } catch (e: Exception) {
      runCatching { if (tmp.exists()) tmp.delete() }
      throw e
    }
  }

  companion object {
    @Volatile
    private var singleton: AiKeyVault? = null

    fun getInstance(context: Context): AiKeyVault {
      return singleton
        ?: synchronized(this) {
          singleton
            ?: run {
              val vaultFile = File(context.applicationContext.filesDir, "vault/ai_keys.enc")
              val hasAndroidKeyStore =
                runCatching {
                  KeyStore.getInstance(AndroidKeystoreCipherBackend.ANDROID_KEYSTORE).apply { load(null) }
                  KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, AndroidKeystoreCipherBackend.ANDROID_KEYSTORE)
                }.isSuccess
              val backend: KeystoreCipherBackend =
                when {
                  hasAndroidKeyStore -> AndroidKeystoreCipherBackend(context.applicationContext)
                  Build.FINGERPRINT.equals("robolectric", ignoreCase = true) -> RobolectricEphemeralCipherBackend()
                  else -> UnavailableKeystoreCipherBackend
                }
              AiKeyVault(vaultFile, backend).also { singleton = it }
            }
        }
    }

    fun formatMaskedPreview(rawKey: String): String {
      val trimmed = rawKey.trim()
      if (trimmed.length <= 6) return "••••••"
      val prefixLen =
        when {
          trimmed.startsWith("sk-ant-") -> 7
          trimmed.startsWith("sk-or-") -> 6
          trimmed.startsWith("AIza") -> 4
          trimmed.startsWith("xai-") -> 4
          trimmed.startsWith("sk-") -> 3
          else -> 0
        }
      val tail = trimmed.takeLast(4)
      return if (prefixLen > 0 && trimmed.length > prefixLen + 5) {
        "${trimmed.take(prefixLen)}••••$tail"
      } else {
        "••••••••$tail"
      }
    }
  }
}

object AiSecretRedactor {
  private val commonKeyRegex =
    Regex("""\b(sk-[A-Za-z0-9_\-]{12,}|AIza[0-9A-Za-z\-_]{20,}|xai-[A-Za-z0-9_\-]{12,}|sk-ant-[A-Za-z0-9_\-]{12,}|sk-or-[A-Za-z0-9_\-]{12,})\b""")

  fun redact(input: String, knownSecrets: Collection<String> = emptyList()): String {
    var out = input
    for (secret in knownSecrets) {
      if (secret.length >= 6 && out.contains(secret)) {
        out = out.replace(secret, "[REDACTED_API_KEY]")
      }
    }
    out = commonKeyRegex.replace(out, "[REDACTED_API_KEY]")
    return out
  }
}
