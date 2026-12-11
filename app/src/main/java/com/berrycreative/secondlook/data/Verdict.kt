package com.berrycreative.secondlook.data

import java.time.Duration
import java.time.Instant

/**
 * Turns a TokenReport into plain-language flags. Pure Kotlin, so it is unit tested.
 * The thresholds are deliberately simple and are listed in the README.
 */
object VerdictEngine {
    fun evaluate(r: TokenReport, now: Instant = Instant.ofEpochMilli(r.fetchedAtMs)): Verdict {
        val flags = mutableListOf<Flag>()

        when (r.mintAuthority) {
            "yes" -> flags += Flag(Level.RED, "Supply can still grow", "The mint authority is still set, so new tokens can be created at any time.")
            "no" -> flags += Flag(Level.GREEN, "Supply is fixed", "No mint authority: nobody can create more of this token.")
            else -> flags += Flag(Level.UNKNOWN, "Mint authority not reported", "CoinGecko has no mint authority data for this token.")
        }
        when (r.freezeAuthority) {
            "yes" -> flags += Flag(Level.RED, "Your tokens can be frozen", "The freeze authority is still set, so the issuer can freeze wallets holding it.")
            "no" -> flags += Flag(Level.GREEN, "No freeze authority", "Nobody can freeze this token in your wallet.")
            else -> flags += Flag(Level.UNKNOWN, "Freeze authority not reported", "CoinGecko has no freeze authority data for this token.")
        }
        if (r.honeypot == "yes") flags += Flag(Level.RED, "Flagged as a honeypot", "CoinGecko marks this token as a likely honeypot: buying may work but selling may not.")

        val liq = r.liquidityUsd
        when {
            liq == null -> flags += Flag(Level.UNKNOWN, "Liquidity not reported", "No pool liquidity found.")
            liq < 10_000 -> flags += Flag(Level.RED, "Very thin liquidity", "Only ${Fmt.usd(liq)} in pools. Even a small sale can move the price hard.")
            liq < 100_000 -> flags += Flag(Level.AMBER, "Thin liquidity", "${Fmt.usd(liq)} in pools. Large orders will slip.")
            else -> flags += Flag(Level.GREEN, "Healthy liquidity", "${Fmt.usd(liq)} across pools.")
        }

        val top10 = r.top10Pct
        when {
            top10 == null -> flags += Flag(Level.UNKNOWN, "Holder spread not reported", "No holder distribution data.")
            top10 > 80 -> flags += Flag(Level.RED, "A few wallets hold almost everything", "Top 10 holders own ${Fmt.pct(top10)} of supply.")
            top10 > 50 -> flags += Flag(Level.AMBER, "Concentrated holders", "Top 10 holders own ${Fmt.pct(top10)} of supply.")
            else -> flags += Flag(Level.GREEN, "Holders are spread out", "Top 10 holders own ${Fmt.pct(top10)} of supply.")
        }

        val created = r.oldestPoolCreatedAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
        if (created == null) {
            flags += Flag(Level.UNKNOWN, "Market age not reported", "No pool creation date was found for this token.")
        } else {
            val age = Duration.between(created, now)
            when {
                age.toHours() < 24 -> flags += Flag(Level.RED, "Brand-new market", "Its oldest top pool is only ${Fmt.age(age)} old.")
                age.toDays() < 7 -> flags += Flag(Level.AMBER, "Young market", "Its oldest top pool is ${Fmt.age(age)} old.")
                else -> flags += Flag(Level.GREEN, "Established market", "Its oldest top pool is ${Fmt.age(age)} old.")
            }
        }

        val b = r.buys24h; val s = r.sells24h
        if (b == null || s == null) {
            flags += Flag(Level.UNKNOWN, "Sell pressure not reported", "No 24h buy and sell counts for its top pool.")
        } else if (b + s < 20) {
            flags += Flag(Level.UNKNOWN, "Sell pressure not reported", "Only ${b + s} trades in the last 24h, too few to judge.")
        } else {
            val sellShare = s * 100.0 / (b + s)
            if (sellShare >= 65) flags += Flag(Level.AMBER, "Heavy selling today", "${Fmt.pct(sellShare)} of the last 24h trades in its top pool were sells ($s sells, $b buys).")
        }

        val gt = r.gtScore
        if (gt == null) flags += Flag(Level.UNKNOWN, "Trust score not reported", "GeckoTerminal has no trust score for this token.")
        else if (gt < 30) flags += Flag(Level.AMBER, "Low trust score", "GeckoTerminal score is ${"%.0f".format(gt)} out of 100.")

        val holders = r.holders
        if (holders == null) flags += Flag(Level.UNKNOWN, "Holder count not reported", "CoinGecko has no holder count for this token.")
        else if (holders < 500) flags += Flag(Level.AMBER, "Very few holders", "Only $holders wallets hold it.")

        val level = when {
            flags.any { it.level == Level.RED } -> Level.RED
            flags.any { it.level == Level.AMBER } -> Level.AMBER
            flags.all { it.level == Level.UNKNOWN } -> Level.UNKNOWN
            else -> Level.GREEN
        }
        val missing = flags.count { it.level == Level.UNKNOWN }
        val headline = when (level) {
            Level.RED -> "High risk: read the red flags before you buy"
            Level.AMBER -> "Be careful: some warning signs"
            Level.GREEN -> if (missing == 0) "No red flags in this data"
                else "No red flags in the reported data; $missing signal${if (missing == 1) "" else "s"} not reported"
            Level.UNKNOWN -> "Not enough data to judge"
        }
        val order = listOf(Level.RED, Level.AMBER, Level.UNKNOWN, Level.GREEN)
        return Verdict(level, headline, flags.sortedBy { order.indexOf(it.level) })
    }
}

object Fmt {
    fun usd(v: Double): String = when {
        v >= 1e9 -> "$" + "%.2f".format(v / 1e9) + "B"
        v >= 1e6 -> "$" + "%.2f".format(v / 1e6) + "M"
        v >= 1e3 -> "$" + "%.1f".format(v / 1e3) + "K"
        else -> "$" + "%.2f".format(v)
    }
    fun price(v: Double): String = when {
        v >= 1 -> "$" + "%,.2f".format(v)
        v >= 0.01 -> "$" + "%.4f".format(v)
        else -> "$" + java.math.BigDecimal(v).round(java.math.MathContext(3)).stripTrailingZeros().toPlainString()
    }
    fun pct(v: Double): String = "%.1f".format(v) + "%"
    fun age(d: Duration): String = when {
        d.toDays() >= 365 -> "${d.toDays() / 365} yr"
        d.toDays() >= 1 -> "${d.toDays()} days"
        d.toHours() >= 1 -> "${d.toHours()} h"
        else -> "${d.toMinutes()} min"
    }
}
