/*
 * Ariya (2026) | by Vicky
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */
package moe.rukamori.archivetune.together.nostr

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * A room is named by a 12-character code (e.g. K7QX-M2PA-9DTE).
 * Derives ephemeral relay tags and AES-256 session keys.
 */
class RoomCode private constructor(val raw: String) {
    val pretty: String get() = raw.chunked(4).joinToString("-")

    val tag: String by lazy { sha256("ariya/together/tag/$raw").toHex().take(32) }

    private val key: SecretKeySpec by lazy {
        val spec = PBEKeySpec(raw.toCharArray(), "ariya/together/key".toByteArray(), ITERATIONS, 256)
        SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
    }

    fun seal(plain: String): String = gcmSeal(key, tag, plain)

    fun open(sealed: String): String? = gcmOpen(key, tag, sealed)

    val appLink: String get() = "ariya://together/$raw"
    val link: String get() = "https://vickyhubhai.github.io/Ariya/together/#code=$raw"

    override fun equals(other: Any?) = other is RoomCode && other.raw == raw
    override fun hashCode() = raw.hashCode()
    override fun toString() = pretty

    companion object {
        const val ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
        const val LENGTH = 12
        private const val ITERATIONS = 40_000
        private val random = SecureRandom()

        fun generate() = RoomCode(String(CharArray(LENGTH) { ALPHABET[random.nextInt(ALPHABET.length)] }))

        fun parse(text: String?): RoomCode? {
            text ?: return null
            val value = text.trim()
            val uri = runCatching { java.net.URI(value) }.getOrNull()
            val candidate = when {
                uri?.scheme.equals("ariya", ignoreCase = true) && uri?.host == "together" -> uri.path.trim('/')
                uri?.scheme.equals("opentune", ignoreCase = true) && uri?.host == "together" -> uri.path.trim('/')
                uri?.scheme == "https" && uri.host == "vickyhubhai.github.io" && uri.path.trimEnd('/') == "/Ariya/together" ->
                    uri.fragment?.takeIf { it.startsWith("code=") }?.removePrefix("code=") ?: return null
                uri?.scheme != null -> return null
                else -> value
            }
            if (!candidate.matches(Regex("[A-Za-z0-9\\s-]+"))) return null
            val cleaned = candidate.uppercase().filter { it.isLetterOrDigit() }
            return cleaned.takeIf { it.length == LENGTH && it.all { c -> c in ALPHABET } }?.let(::RoomCode)
        }

        fun find(text: String?): RoomCode? {
            text ?: return null
            Regex("""(?:https://|ariya://|opentune://)\S+""").findAll(text).forEach { match ->
                parse(match.value.trimEnd('.', ',', ')'))?.let { return it }
            }
            val group = "[$ALPHABET]{4}"
            return Regex("""\b$group-$group-$group\b""", RegexOption.IGNORE_CASE).find(text)?.value?.let(::parse)
        }

        internal fun sha256(s: String): ByteArray = MessageDigest.getInstance("SHA-256").digest(s.toByteArray())
    }
}

class RoomKey(internal val bytes: ByteArray, private val tag: String) {
    private val spec = SecretKeySpec(bytes, "AES")
    fun seal(plain: String): String = gcmSeal(spec, tag, plain)
    fun open(sealed: String): String? = gcmOpen(spec, tag, sealed)

    fun wrapFor(myPrivate: ByteArray, theirPublic: ByteArray): String? {
        val shared = Schnorr.sharedSecret(myPrivate, theirPublic) ?: return null
        return gcmSeal(admitKey(shared), tag, java.util.Base64.getEncoder().encodeToString(bytes))
    }

    companion object {
        private val rng = SecureRandom()
        fun random(tag: String) = RoomKey(ByteArray(32).also(rng::nextBytes), tag)

        fun unwrap(wrapped: String, myPrivate: ByteArray, theirPublic: ByteArray, tag: String): RoomKey? {
            val shared = Schnorr.sharedSecret(myPrivate, theirPublic) ?: return null
            val plain = gcmOpen(admitKey(shared), tag, wrapped) ?: return null
            val bytes = runCatching { java.util.Base64.getDecoder().decode(plain) }.getOrNull()?.takeIf { it.size == 32 } ?: return null
            return RoomKey(bytes, tag)
        }

        private fun admitKey(shared: ByteArray) =
            SecretKeySpec(MessageDigest.getInstance("SHA-256").digest("ariya/together/admit".toByteArray() + shared), "AES")
    }
}

private val gcmRandom = SecureRandom()

internal fun gcmSeal(key: SecretKeySpec, tag: String, plain: String): String {
    val iv = ByteArray(12).also(gcmRandom::nextBytes)
    val c = Cipher.getInstance("AES/GCM/NoPadding")
    c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
    c.updateAAD(tag.toByteArray())
    return java.util.Base64.getEncoder().encodeToString(iv + c.doFinal(plain.toByteArray()))
}

internal fun gcmOpen(key: SecretKeySpec, tag: String, sealed: String): String? = runCatching {
    val all = java.util.Base64.getDecoder().decode(sealed)
    if (all.size < 12 + 16) return null
    val c = Cipher.getInstance("AES/GCM/NoPadding")
    c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, all, 0, 12))
    c.updateAAD(tag.toByteArray())
    String(c.doFinal(all, 12, all.size - 12))
}.getOrNull()

internal fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
internal fun String.hexToBytes(): ByteArray = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
