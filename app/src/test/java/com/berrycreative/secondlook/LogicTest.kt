package com.berrycreative.secondlook

import com.berrycreative.secondlook.data.AddressInput
import com.berrycreative.secondlook.data.AlertRules
import com.berrycreative.secondlook.data.Level
import com.berrycreative.secondlook.data.Parse
import com.berrycreative.secondlook.data.Parse2
import com.berrycreative.secondlook.data.TokenReport
import com.berrycreative.secondlook.data.VerdictEngine
import com.berrycreative.secondlook.data.WatchItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class LogicTest {
    private fun res(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private val bonk = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"

    private fun base(now: Long = Instant.parse("2026-12-11T00:00:00Z").toEpochMilli()) = TokenReport(
        address = bonk, name = "Test", symbol = "TST", priceUsd = 1.0, change24hPct = 0.0, liquidityUsd = 500_000.0,
        fdvUsd = 1e7, volume24hUsd = 1e5, holders = 10_000, top10Pct = 30.0, mintAuthority = "no", freezeAuthority = "no",
        honeypot = "no", gtScore = 70.0, oldestPoolCreatedAt = "2026-01-01T00:00:00Z", buys24h = 100, sells24h = 100,
        topPoolName = "TST / SOL", coingeckoId = null, fetchedAtMs = now,
    )

    @Test fun parsesRealCoinGeckoResponse() {
        val r = Parse.report(bonk, res("bonk_info.json"), res("bonk_token.json"), 0)
        assertEquals("Bonk", r.name)
        assertNotNull(r.priceUsd)
        assertNotNull(r.liquidityUsd)
        assertEquals("no", r.mintAuthority)
        assertEquals("no", r.freezeAuthority)
        assertNotNull(r.top10Pct)
        assertNotNull(r.oldestPoolCreatedAt)
        assertTrue((r.holders ?: 0) > 1000)
    }

    @Test fun cleanTokenHasNoRedFlags() {
        val v = VerdictEngine.evaluate(base())
        assertEquals(Level.GREEN, v.level)
    }

    @Test fun mintAuthorityIsRed() {
        val v = VerdictEngine.evaluate(base().copy(mintAuthority = "yes"))
        assertEquals(Level.RED, v.level)
        assertEquals(Level.RED, v.flags.first().level)
    }

    @Test fun freezeAuthorityIsRed() = assertEquals(Level.RED, VerdictEngine.evaluate(base().copy(freezeAuthority = "yes")).level)

    @Test fun thinLiquidityAndNewPool() {
        assertEquals(Level.RED, VerdictEngine.evaluate(base().copy(liquidityUsd = 5_000.0)).level)
        assertEquals(Level.AMBER, VerdictEngine.evaluate(base().copy(liquidityUsd = 50_000.0)).level)
        assertEquals(Level.RED, VerdictEngine.evaluate(base().copy(oldestPoolCreatedAt = "2026-12-10T20:00:00Z")).level)
    }

    @Test fun sellPressureAndConcentration() {
        assertEquals(Level.AMBER, VerdictEngine.evaluate(base().copy(buys24h = 20, sells24h = 80)).level)
        assertEquals(Level.AMBER, VerdictEngine.evaluate(base().copy(top10Pct = 60.0)).level)
        assertEquals(Level.RED, VerdictEngine.evaluate(base().copy(top10Pct = 90.0)).level)
    }

    @Test fun missingDataIsNotCalledSafe() {
        val r = base().copy(mintAuthority = null, freezeAuthority = null, liquidityUsd = null, top10Pct = null, oldestPoolCreatedAt = null, gtScore = null, holders = null, buys24h = null, sells24h = null)
        assertEquals(Level.UNKNOWN, VerdictEngine.evaluate(r).level)
    }

    @Test fun extractsAddresses() {
        assertEquals(bonk, AddressInput.extract(bonk))
        assertEquals(bonk, AddressInput.extract("solana:9xQeWvG816bUx9EPjHmaT23yvVM2ZWbrrpZb9PusVFin?amount=1&spl-token=$bonk"))
        assertEquals(bonk, AddressInput.extract("https://www.geckoterminal.com/solana/tokens/$bonk"))
        assertNull(AddressInput.extract("hello world"))
        assertNull(AddressInput.extract("0x1234567890abcdef1234567890abcdef12345678"))
    }

    @Test fun alertRules() {
        val item = WatchItem(bonk, "BONK", basePriceUsd = 1.0, moveAlertPct = 10.0, minLiquidityUsd = 50_000.0)
        assertNull(AlertRules.check(item, 1.05, 100_000.0))
        assertTrue(AlertRules.check(item, 0.85, 100_000.0)!!.contains("down"))
        assertTrue(AlertRules.check(item, 1.2, 100_000.0)!!.contains("up"))
        assertTrue(AlertRules.check(item, 1.0, 20_000.0)!!.contains("liquidity"))
    }

    @Test fun formatsSmallPrices() {
        assertEquals("\$0.00000185", com.berrycreative.secondlook.data.Fmt.price(0.000001849))
        assertEquals("\$1.50", com.berrycreative.secondlook.data.Fmt.price(1.5))
    }

    @Test fun everyMissingSignalIsShownAsNotReported() {
        val v = VerdictEngine.evaluate(base().copy(oldestPoolCreatedAt = null, buys24h = null, sells24h = null, gtScore = null, holders = null))
        val titles = v.flags.filter { it.level == Level.UNKNOWN }.map { it.title }.toSet()
        assertEquals(setOf("Market age not reported", "Sell pressure not reported", "Trust score not reported", "Holder count not reported"), titles)
        assertEquals(Level.GREEN, v.level)
        assertEquals("No red flags in the reported data; 4 signals not reported", v.headline)
    }

    @Test fun fewTradesAreNotJudgedAndCountAsNotReported() {
        val v = VerdictEngine.evaluate(base().copy(buys24h = 2, sells24h = 5))
        assertEquals("No red flags in the reported data; 1 signal not reported", v.headline)
    }

    @Test fun fullyReportedCleanTokenKeepsTheCleanHeadline() {
        assertEquals("No red flags in this data", VerdictEngine.evaluate(base()).headline)
    }

    @Test fun parsesTokenAccounts() {
        val body = """{"result":{"value":[{"account":{"data":{"parsed":{"info":{"mint":"$bonk","tokenAmount":{"uiAmountString":"1500.5"}}}}}},{"account":{"data":{"parsed":{"info":{"mint":"JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN","tokenAmount":{"uiAmountString":"0"}}}}}}]}}"""
        val m = Parse2.tokenAccounts(body)
        assertEquals(1, m.size)
        assertEquals(1500.5, m[bonk]!!, 1e-9)
    }
}
