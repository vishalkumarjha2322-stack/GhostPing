package com.ghostping.chat.crypto

import java.security.SecureRandom

object IdentityGenerator {

    private val secureRandom = SecureRandom()

    private val prefixes = listOf(
        "Nova", "Vayu", "Orion", "Agni", "Aura", "Bolt", "Echo", "Luma",
        "Kira", "Zeph", "Sora", "Vela", "Apex", "Flux", "Lynx", "Jade",
        "Onyx", "Ruby", "Dawn", "Dusk", "Wave", "Star", "Peak", "Mist",
        "Rift", "Vibe", "Neon", "Aero", "Kite", "Glow", "Pulse", "Spark"
    )

    // Excludes confusing characters: 0, O, 1, I, L
    private const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

    fun generatePrettyId(customPrefix: String? = null): String {
        val cleaned = customPrefix
            ?.trim()
            ?.replace(Regex("[^A-Za-z0-9]"), "")
            ?.take(8)
            ?.replaceFirstChar { it.uppercase() }

        val word = if (!cleaned.isNullOrBlank() && cleaned.length >= 2) {
            cleaned
        } else {
            prefixes[secureRandom.nextInt(prefixes.size)]
        }

        return "$word-${randomBlock(4)}-${randomBlock(4)}"
    }

    private fun randomBlock(length: Int): String {
        val sb = StringBuilder(length)
        repeat(length) {
            sb.append(ALPHABET[secureRandom.nextInt(ALPHABET.length)])
        }
        return sb.toString()
    }

    fun normalizeId(rawId: String): String = rawId.trim().replace(" ", "").uppercase()

    fun inboxTagFor(prettyId: String): String {
        val canonical = normalizeId(prettyId)
        return CryptoEngine.sha256Hex("ghostping:v2:inbox:$canonical").take(32)
    }

    fun isValidIdFormat(input: String): Boolean {
        val clean = input.trim()
        return clean.length in 5..30 && !clean.contains(" ")
    }
}
