package com.pedidos.proveedores.data.local

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Cifrado simétrico AES-256-GCM respaldado por Android Keystore (hardware/TEE cuando existe)
 * para proteger claves API locales (Gemini / Supabase) sin dependencias externas deprecadas.
 *
 * Compatible hacia atrás: si encuentra un valor en texto plano heredado de versiones <= v1.5.0,
 * lo devuelve intacto para que el Store lo re-cifre de forma transparente sin pedirle la clave al usuario.
 */
object SecureSecretBox {

  private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
  private const val KEY_ALIAS = "isaac_orders_secrets_aes_v1"
  private const val TRANSFORMATION = "AES/GCM/NoPadding"
  private const val PREFIX = "enc_v1:"
  private const val GCM_IV_LENGTH = 12
  private const val GCM_TAG_BITS = 128

  fun isEncrypted(stored: String?): Boolean = !stored.isNullOrBlank() && stored.startsWith(PREFIX)

  fun encrypt(plainText: String): String {
    if (plainText.isBlank()) return ""
    return encryptChecked(plainText).getOrThrow()
  }

  /**
   * Cifra con Android Keystore AES-256-GCM sin degradar nunca a texto plano.
   * Si la clave del Keystore fue invalidada, intenta regenerarla una vez antes de fallar.
   */
  fun encryptChecked(plainText: String): Result<String> {
    if (plainText.isBlank()) return Result.success("")
    return runCatching {
      encryptWithCurrentKey(plainText)
    }.recoverCatching {
      // Si el alias en Keystore quedó corrupto/invalidado, regenerar una vez y reintentar
      resetSecretKey()
      encryptWithCurrentKey(plainText)
    }
  }

  private fun encryptWithCurrentKey(plainText: String): String {
    val key = getOrCreateSecretKey()
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, key)
    val iv = cipher.iv
    val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
    val combined = ByteArray(iv.size + cipherBytes.size)
    System.arraycopy(iv, 0, combined, 0, iv.size)
    System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
    return PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
  }

  fun decrypt(stored: String?): String {
    if (stored.isNullOrBlank()) return ""
    if (!stored.startsWith(PREFIX)) {
      // Valor heredado en texto plano (se migrará a cifrado al cargar)
      return stored
    }
    return runCatching {
      val payload = Base64.decode(stored.removePrefix(PREFIX), Base64.NO_WRAP)
      if (payload.size <= GCM_IV_LENGTH) return ""
      val iv = payload.copyOfRange(0, GCM_IV_LENGTH)
      val cipherBytes = payload.copyOfRange(GCM_IV_LENGTH, payload.size)
      val key = getOrCreateSecretKey()
      val cipher = Cipher.getInstance(TRANSFORMATION)
      cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
      String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }.getOrDefault("")
  }

  @Synchronized
  private fun resetSecretKey() {
    runCatching {
      val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
      if (ks.containsAlias(KEY_ALIAS)) {
        ks.deleteEntry(KEY_ALIAS)
      }
    }
  }

  @Synchronized
  private fun getOrCreateSecretKey(): SecretKey {
    val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
    val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
    if (existing != null) return existing

    val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
    val spec = KeyGenParameterSpec.Builder(
      KEY_ALIAS,
      KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
    )
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .setKeySize(256)
      .build()
    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }
}
