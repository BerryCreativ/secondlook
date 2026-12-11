package com.berrycreative.secondlook.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Watchlist stored on the phone (SharedPreferences). Nothing leaves the device. */
class Watchlist(context: Context) {
    private val prefs = context.getSharedPreferences("watchlist", Context.MODE_PRIVATE)

    fun all(): List<WatchItem> {
        val arr = JSONArray(prefs.getString("items", "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            WatchItem(
                address = o.getString("address"),
                symbol = o.getString("symbol"),
                basePriceUsd = o.getDouble("base"),
                moveAlertPct = o.optDouble("move", 10.0),
                minLiquidityUsd = o.optDouble("minLiq", 50_000.0),
                lastNotifiedAtMs = o.optLong("last", 0),
            )
        }
    }

    fun save(items: List<WatchItem>) {
        val arr = JSONArray()
        items.forEach {
            arr.put(JSONObject().put("address", it.address).put("symbol", it.symbol).put("base", it.basePriceUsd)
                .put("move", it.moveAlertPct).put("minLiq", it.minLiquidityUsd).put("last", it.lastNotifiedAtMs))
        }
        prefs.edit().putString("items", arr.toString()).apply()
    }

    fun upsert(item: WatchItem) = save(all().filterNot { it.address == item.address } + item)
    fun remove(address: String) = save(all().filterNot { it.address == address })
    fun contains(address: String) = all().any { it.address == address }
}

/** Decides whether a watched token deserves a notification. Pure, so it is unit tested. */
object AlertRules {
    fun check(item: WatchItem, priceUsd: Double?, liquidityUsd: Double?): String? {
        if (priceUsd != null && item.basePriceUsd > 0) {
            val move = (priceUsd - item.basePriceUsd) / item.basePriceUsd * 100
            if (kotlin.math.abs(move) >= item.moveAlertPct) {
                val dir = if (move > 0) "up" else "down"
                return "${item.symbol} is $dir ${Fmt.pct(kotlin.math.abs(move))} since you added it (now ${Fmt.price(priceUsd)})."
            }
        }
        if (liquidityUsd != null && liquidityUsd < item.minLiquidityUsd) {
            return "${item.symbol} liquidity fell to ${Fmt.usd(liquidityUsd)}, under your ${Fmt.usd(item.minLiquidityUsd)} floor."
        }
        return null
    }
}
