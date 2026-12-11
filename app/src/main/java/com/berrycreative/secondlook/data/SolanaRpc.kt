package com.berrycreative.secondlook.data

import org.json.JSONArray
import org.json.JSONObject

/** Read-only Solana mainnet RPC calls: SOL balance and SPL token balances of the connected wallet. */
object SolanaRpc {
    /** Public mainnet endpoint. Kept as a list so a fallback can be added later; they are tried in order. */
    val URLS = listOf("https://api.mainnet-beta.solana.com")
    private const val TOKEN = "TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA"
    private const val TOKEN_2022 = "TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb"

    private fun call(method: String, params: JSONArray): JSONObject {
        val req = JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", method).put("params", params)
        var last: Exception? = null
        var body: String? = null
        for (u in URLS) {
            try { body = Http.postJson(u, req.toString()); break } catch (e: Exception) { last = e }
        }
        val res = JSONObject(body ?: throw (last ?: IllegalStateException("RPC unavailable")))
        res.optJSONObject("error")?.let { throw IllegalStateException(it.optString("message", "RPC error")) }
        return res
    }

    fun solBalance(owner: String): Double =
        call("getBalance", JSONArray().put(owner)).getJSONObject("result").getLong("value") / 1e9

    /** mint -> ui amount, zero balances dropped. */
    fun tokenBalances(owner: String): Map<String, Double> {
        val out = mutableMapOf<String, Double>()
        for (program in listOf(TOKEN, TOKEN_2022)) {
            val params = JSONArray().put(owner).put(JSONObject().put("programId", program)).put(JSONObject().put("encoding", "jsonParsed"))
            out.putAll(Parse2.tokenAccounts(call("getTokenAccountsByOwner", params).toString()))
        }
        return out
    }
}

object Parse2 {
    fun tokenAccounts(body: String): Map<String, Double> {
        val arr = JSONObject(body).getJSONObject("result").getJSONArray("value")
        val out = mutableMapOf<String, Double>()
        for (i in 0 until arr.length()) {
            val info = arr.getJSONObject(i).getJSONObject("account").getJSONObject("data")
                .getJSONObject("parsed").getJSONObject("info")
            val amt = info.getJSONObject("tokenAmount").optString("uiAmountString").toDoubleOrNull() ?: 0.0
            if (amt > 0) out[info.getString("mint")] = (out[info.getString("mint")] ?: 0.0) + amt
        }
        return out
    }
}
