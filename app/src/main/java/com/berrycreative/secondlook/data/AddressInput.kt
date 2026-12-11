package com.berrycreative.secondlook.data

import com.funkatronics.encoders.Base58

/** Pulls a Solana token mint out of whatever was scanned, shared or pasted. */
object AddressInput {
    private val candidate = Regex("[1-9A-HJ-NP-Za-km-z]{32,44}")

    fun isAddress(s: String): Boolean =
        candidate.matches(s) && runCatching { Base58.decode(s).size == 32 }.getOrDefault(false)

    fun extract(raw: String): String? {
        val text = raw.trim()
        if (isAddress(text)) return text
        // Solana Pay link: solana:<recipient>?spl-token=<mint>  -> the token is the mint
        Regex("spl-token=([1-9A-HJ-NP-Za-km-z]{32,44})").find(text)?.let { m ->
            val mint = m.groupValues[1]
            if (isAddress(mint)) return mint
        }
        // Explorer / chart links and other text: take the last thing that looks like an address
        return candidate.findAll(text).map { it.value }.filter { isAddress(it) }.lastOrNull()
    }
}
