package com.example.domain

import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

sealed class KeyDecodeResult {
  data class Valid(
    val normalizedKey: String,
    val credits: Int,
    val isPro: Boolean,
    val isGlobal: Boolean,
  ) : KeyDecodeResult()

  data class Invalid(val reason: String) : KeyDecodeResult()
}

object CreditKeyEngine {

  private const val BASE32_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
  private const val KEY_VERSION: Byte = 1
  private const val FLAG_GLOBAL: Int = 0x01
  private const val FLAG_PRO: Int = 0x02
  private const val ADMIN_PASSWORD_SHA256 =
    "76fae46b4ac57a06966c997244f60698dcba16d79bab6823282f60e3e298d3d4"

  private val secureRandom = SecureRandom()

  fun generateUniqueUid(): String {
    val part1 = buildString {
      repeat(4) { append(BASE32_ALPHABET[secureRandom.nextInt(BASE32_ALPHABET.length)]) }
    }
    val part2 = buildString {
      repeat(4) { append(BASE32_ALPHABET[secureRandom.nextInt(BASE32_ALPHABET.length)]) }
    }
    return "WJ-$part1-$part2"
  }

  fun normalizeUid(rawUid: String): String {
    val cleaned = rawUid.uppercase().filter { it in BASE32_ALPHABET }
    val core = if (cleaned.startsWith("WJ") && cleaned.length > 8) cleaned.drop(2) else cleaned
    return if (core.length == 8) {
      "WJ-${core.substring(0, 4)}-${core.substring(4, 8)}"
    } else {
      rawUid.trim().uppercase()
    }
  }

  fun verifyAdminPassword(password: String): Boolean {
    val digest = MessageDigest.getInstance("SHA-256").digest(password.trim().toByteArray(Charsets.UTF_8))
    val hex = digest.joinToString("") { "%02x".format(it) }
    return MessageDigest.isEqual(hex.toByteArray(), ADMIN_PASSWORD_SHA256.toByteArray())
  }

  fun generateKey(
    targetUid: String?,
    credits: Int,
    isPro: Boolean,
  ): String {
    val safeCredits = credits.coerceIn(0, 1_000_000)
    val isGlobal = targetUid.isNullOrBlank()
    val flags =
      ((KEY_VERSION.toInt() and 0x0F) shl 4) or
        (if (isGlobal) FLAG_GLOBAL else 0) or
        (if (isPro) FLAG_PRO else 0)

    val uidTag =
      if (isGlobal) byteArrayOf(0x47, 0x4C, 0x4F, 0x42)
      else computeUidTag(targetUid!!)

    val nonce = ByteArray(3).also { secureRandom.nextBytes(it) }

    val payload = ByteBuffer.allocate(12).apply {
      put(flags.toByte())
      put(uidTag)
      putInt(safeCredits)
      put(nonce)
    }.array()

    val sig = computeHmacTag(payload)
    val all16 = ByteArray(16)
    System.arraycopy(payload, 0, all16, 0, 12)
    System.arraycopy(sig, 0, all16, 12, 4)

    val encoded = encodeBase32(all16) // 26 chars for 128 bits
    return "WJ-${encoded.substring(0, 5)}-${encoded.substring(5, 10)}-${encoded.substring(10, 15)}-${encoded.substring(15, 20)}-${encoded.substring(20, 26)}"
  }

  fun verifyAndDecodeKey(rawKey: String, currentUserUid: String): KeyDecodeResult {
    val cleaned = rawKey.trim().uppercase()
    val stripped =
      if (cleaned.startsWith("WJ-")) cleaned.removePrefix("WJ-")
      else if (cleaned.startsWith("WJ")) cleaned.removePrefix("WJ")
      else cleaned
    val token = stripped.replace("-", "").replace(" ", "")

    if (token.length != 26) {
      return KeyDecodeResult.Invalid("Invalid key format. Check and paste the full key.")
    }
    val all16 =
      decodeBase32(token) ?: return KeyDecodeResult.Invalid("Key contains invalid characters.")
    if (all16.size != 16) {
      return KeyDecodeResult.Invalid("Invalid key length.")
    }

    val payload = all16.copyOfRange(0, 12)
    val providedSig = all16.copyOfRange(12, 16)
    val expectedSig = computeHmacTag(payload)
    if (!MessageDigest.isEqual(providedSig, expectedSig)) {
      return KeyDecodeResult.Invalid("Key signature verification failed.")
    }

    val header = payload[0].toInt() and 0xFF
    val version = (header ushr 4) and 0x0F
    if (version != KEY_VERSION.toInt()) {
      return KeyDecodeResult.Invalid("Unsupported key version.")
    }

    val isGlobal = (header and FLAG_GLOBAL) != 0
    val isPro = (header and FLAG_PRO) != 0
    val uidTag = payload.copyOfRange(1, 5)
    val credits = ByteBuffer.wrap(payload, 5, 4).int

    if (!isGlobal) {
      val expectedUidTag = computeUidTag(currentUserUid)
      if (!MessageDigest.isEqual(uidTag, expectedUidTag)) {
        return KeyDecodeResult.Invalid("This key is locked to a different UID.")
      }
    }

    if (credits <= 0 && !isPro) {
      return KeyDecodeResult.Invalid("Key grants 0 credits and no Pro upgrade.")
    }

    val canonical =
      "WJ-${token.substring(0, 5)}-${token.substring(5, 10)}-${token.substring(10, 15)}-${token.substring(15, 20)}-${token.substring(20, 26)}"
    return KeyDecodeResult.Valid(
      normalizedKey = canonical,
      credits = credits,
      isPro = isPro,
      isGlobal = isGlobal,
    )
  }

  private fun computeUidTag(uid: String): ByteArray {
    val norm = normalizeUid(uid)
    val hash = MessageDigest.getInstance("SHA-256").digest("UID:$norm".toByteArray(Charsets.UTF_8))
    return hash.copyOfRange(0, 4)
  }

  private fun computeHmacTag(payload: ByteArray): ByteArray {
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(deriveSigningSecret(), "HmacSHA256"))
    return mac.doFinal(payload).copyOfRange(0, 4)
  }

  private fun deriveSigningSecret(): ByteArray {
    val parts = listOf("WJoin", "Offline", "Vault", "Anees1172", "KeySignV1")
    return MessageDigest.getInstance("SHA-256")
      .digest(parts.joinToString("#").toByteArray(Charsets.UTF_8))
  }

  private fun encodeBase32(bytes: ByteArray): String {
    val out = StringBuilder()
    var buffer = 0
    var bitsLeft = 0
    for (b in bytes) {
      buffer = (buffer shl 8) or (b.toInt() and 0xFF)
      bitsLeft += 8
      while (bitsLeft >= 5) {
        val index = (buffer ushr (bitsLeft - 5)) and 0x1F
        bitsLeft -= 5
        out.append(BASE32_ALPHABET[index])
      }
    }
    if (bitsLeft > 0) {
      val index = (buffer shl (5 - bitsLeft)) and 0x1F
      out.append(BASE32_ALPHABET[index])
    }
    return out.toString()
  }

  private fun decodeBase32(input: String): ByteArray? {
    val out = ArrayList<Byte>()
    var buffer = 0
    var bitsLeft = 0
    for (ch in input) {
      val value = BASE32_ALPHABET.indexOf(ch)
      if (value < 0) return null
      buffer = (buffer shl 5) or value
      bitsLeft += 5
      if (bitsLeft >= 8) {
        out.add(((buffer ushr (bitsLeft - 8)) and 0xFF).toByte())
        bitsLeft -= 8
      }
    }
    return out.toByteArray()
  }
}
