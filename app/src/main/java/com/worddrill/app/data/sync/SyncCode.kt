package com.worddrill.app.data.sync

import java.security.SecureRandom

object SyncCode {
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val pattern = Regex("^WD[$ALPHABET]{20}$")

    fun generate(random: SecureRandom = SecureRandom()): String {
        while (true) {
            val body = CharArray(20) { ALPHABET[random.nextInt(ALPHABET.length)] }.concatToString()
            if (body.toSet().size >= 6) return format(body)
        }
    }

    fun normalize(raw: String?): String? {
        val code = raw?.filterNot { it.isWhitespace() || it == '-' }?.uppercase() ?: return null
        if (!pattern.matches(code)) return null
        return code.drop(2).takeIf { it.toSet().size >= 6 }?.let(::format)
    }

    fun mask(canonical: String): String {
        val parts = normalize(canonical)?.split('-') ?: return "WD-••••"
        return "WD-${parts[1]}-••••-••••-••••-${parts[5]}"
    }

    private fun format(body: String) = body.chunked(4).joinToString("-", prefix = "WD-")
}
