package com.berrycreative.secondlook.data

import org.json.JSONObject

/**
 * CoinGecko onchain data (GeckoTerminal API, part of CoinGecko API).
 * The app calls the public keyless endpoint, so no API key ships in the APK.
 */
object CoinGecko {
    const val BASE = "https://api.geckoterminal.com/api/v2"
    const val ATTRIBUTION = "Data provided by CoinGecko"
    const val ATTRIBUTION_URL = "https://www.coingecko.com/en/api"
    const val WSOL = "So11111111111111111111111111111111111111112"

    fun tokenReport(address: String): TokenReport {
        val info = Http.get("$BASE/networks/solana/tokens/$address/info")
        val token = Http.get("$BASE/networks/solana/tokens/$address?include=top_pools")
        return Parse.report(address, info, token, System.currentTimeMillis())
    }

    /** Prices for up to 30 mints in one call. */
    fun quotes(mints: List<String>): Map<String, Quote> {
        val out = mutableMapOf<String, Quote>()
        for (chunk in mints.distinct().chunked(30)) {
            if (chunk.isEmpty()) continue
            val body = Http.get("$BASE/networks/solana/tokens/multi/" + chunk.joinToString(","), maxAgeMs = 30_000)
            out.putAll(Parse.multi(body))
        }
        return out
    }
}

data class Quote(val symbol: String?, val priceUsd: Double?, val liquidityUsd: Double?)

object Parse {
    private fun JSONObject.dbl(key: String): Double? =
        if (!has(key) || isNull(key)) null else optString(key).toDoubleOrNull()

    private fun JSONObject.str(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key)

    fun report(address: String, infoJson: String, tokenJson: String, now: Long): TokenReport {
        val info = JSONObject(infoJson).getJSONObject("data").getJSONObject("attributes")
        val tokenRoot = JSONObject(tokenJson)
        val token = tokenRoot.getJSONObject("data").getJSONObject("attributes")
        val pools = tokenRoot.optJSONArray("included")
        val poolAttrs = (0 until (pools?.length() ?: 0)).map { pools!!.getJSONObject(it).getJSONObject("attributes") }
        val top = poolAttrs.firstOrNull()
        val oldest = poolAttrs.mapNotNull { it.str("pool_created_at") }.minOrNull()
        val holders = info.optJSONObject("holders")
        val tx24 = top?.optJSONObject("transactions")?.optJSONObject("h24")
        return TokenReport(
            address = address,
            name = token.str("name") ?: info.str("name") ?: "Unknown token",
            symbol = token.str("symbol") ?: info.str("symbol") ?: "?",
            priceUsd = token.dbl("price_usd"),
            change24hPct = top?.optJSONObject("price_change_percentage")?.dbl("h24"),
            liquidityUsd = token.dbl("total_reserve_in_usd")
                ?: poolAttrs.mapNotNull { it.dbl("reserve_in_usd") }.takeIf { it.isNotEmpty() }?.sum(),
            fdvUsd = token.dbl("fdv_usd"),
            volume24hUsd = token.optJSONObject("volume_usd")?.dbl("h24"),
            holders = holders?.let { if (it.isNull("count")) null else it.optLong("count") },
            top10Pct = holders?.optJSONObject("distribution_percentage")?.dbl("top_10"),
            mintAuthority = info.str("mint_authority"),
            freezeAuthority = info.str("freeze_authority"),
            honeypot = info.str("is_honeypot"),
            gtScore = info.dbl("gt_score"),
            oldestPoolCreatedAt = oldest,
            buys24h = tx24?.optInt("buys"),
            sells24h = tx24?.optInt("sells"),
            topPoolName = top?.str("name"),
            coingeckoId = info.str("coingecko_coin_id"),
            fetchedAtMs = now,
        )
    }

    fun multi(body: String): Map<String, Quote> {
        val arr = JSONObject(body).optJSONArray("data") ?: return emptyMap()
        return (0 until arr.length()).associate {
            val a = arr.getJSONObject(it).getJSONObject("attributes")
            a.optString("address") to Quote(a.str("symbol"), a.dbl("price_usd"), a.dbl("total_reserve_in_usd"))
        }
    }
}
