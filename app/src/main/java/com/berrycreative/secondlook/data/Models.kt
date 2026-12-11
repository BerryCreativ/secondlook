package com.berrycreative.secondlook.data

/** Everything Secondlook knows about one Solana token, taken from CoinGecko's onchain (GeckoTerminal) endpoints. */
data class TokenReport(
    val address: String,
    val name: String,
    val symbol: String,
    val priceUsd: Double?,
    val change24hPct: Double?,
    val liquidityUsd: Double?,
    val fdvUsd: Double?,
    val volume24hUsd: Double?,
    val holders: Long?,
    val top10Pct: Double?,
    val mintAuthority: String?,   // "yes" / "no" / null
    val freezeAuthority: String?, // "yes" / "no" / null
    val honeypot: String?,        // "yes" / "no" / "unknown" / null
    val gtScore: Double?,
    val oldestPoolCreatedAt: String?, // ISO time of the oldest of the top pools
    val buys24h: Int?,
    val sells24h: Int?,
    val topPoolName: String?,
    val coingeckoId: String?,
    val fetchedAtMs: Long,
)

enum class Level { RED, AMBER, GREEN, UNKNOWN }

data class Flag(val level: Level, val title: String, val detail: String)

data class Verdict(val level: Level, val headline: String, val flags: List<Flag>)

data class Holding(val mint: String, val amount: Double, val symbol: String?, val priceUsd: Double?) {
    val valueUsd: Double? get() = priceUsd?.let { it * amount }
}

data class WatchItem(
    val address: String,
    val symbol: String,
    val basePriceUsd: Double,
    val moveAlertPct: Double = 10.0,
    val minLiquidityUsd: Double = 50_000.0,
    val lastNotifiedAtMs: Long = 0,
)
