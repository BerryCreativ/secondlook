package com.berrycreative.secondlook.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

/** Small HTTP helper with a short in-memory cache, so repeat checks stay inside CoinGecko's public rate limit. */
object Http {
    class HttpException(val code: Int, message: String) : IOException(message)

    private data class Entry(val at: Long, val body: String)
    private val cache = ConcurrentHashMap<String, Entry>()

    fun get(url: String, maxAgeMs: Long = 60_000): String {
        val now = System.currentTimeMillis()
        cache[url]?.let { if (now - it.at < maxAgeMs) return it.body }
        val body = request(url, "GET", null)
        cache[url] = Entry(now, body)
        return body
    }

    fun postJson(url: String, json: String): String = request(url, "POST", json)

    private fun request(url: String, method: String, json: String?): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("User-Agent", "Secondlook-Android/1.0")
            if (json != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(json.toByteArray()) }
            }
            val code = conn.responseCode
            if (code == 429) throw HttpException(code, "Rate limit reached on ${URL(url).host}. Wait a minute and try again.")
            if (code !in 200..299) throw HttpException(code, "Request failed (HTTP $code)")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
