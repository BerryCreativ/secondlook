package com.berrycreative.secondlook

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.berrycreative.secondlook.data.CoinGecko
import com.berrycreative.secondlook.data.Flag
import com.berrycreative.secondlook.data.Fmt
import com.berrycreative.secondlook.data.Level
import com.berrycreative.secondlook.ui.theme.AppTheme
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.solanamobile.seekerconnect.compose.SeekerConnectButton
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogs

class MainActivity : ComponentActivity() {
    private var pendingInput = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AlertWorker.ensureChannel(this)
        handleIntent(intent)
        setContent {
            AppTheme {
                val vm: MainViewModel = viewModel()
                val pending by pendingInput
                LaunchedEffect(pending) {
                    pending?.let { vm.checkInput(it); pendingInput.value = null }
                }
                App(vm, this)
                SeekerConnectDialogs(vm.dialogs)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        intent.getStringExtra(EXTRA_ADDRESS)?.let { pendingInput.value = it; return }
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let { pendingInput.value = it }
        }
    }

    companion object { const val EXTRA_ADDRESS = "address" }
}

private val Red = Color(0xFFD93A3A)
private val Amber = Color(0xFFE59A1A)
private val Green = Color(0xFF2E9E5B)
private val Grey = Color(0xFF8A8F98)
private fun Level.color() = when (this) { Level.RED -> Red; Level.AMBER -> Amber; Level.GREEN -> Green; Level.UNKNOWN -> Grey }

@Composable
fun App(vm: MainViewModel, host: ComponentActivity) {
    var tab by remember { mutableIntStateOf(0) }
    val check by vm.check.collectAsStateWithLifecycle()
    val wallet by vm.wallet.collectAsStateWithLifecycle()
    val watch by vm.watch.collectAsStateWithLifecycle()
    LaunchedEffect(check.loading) { if (check.loading) tab = 0 }

    Scaffold(
        bottomBar = {
            NavigationBar {
                listOf("Check" to "\uD83D\uDD0D", "Wallet" to "\uD83D\uDC5B", "Alerts" to "\uD83D\uDD14").forEachIndexed { i, (label, glyph) ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i },
                        icon = { Text(glyph, fontSize = 20.sp) }, label = { Text(label) })
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> CheckScreen(vm, host, check, wallet.address != null)
                1 -> WalletScreen(vm, host, wallet) { mint -> vm.checkAddress(mint); tab = 0 }
                else -> AlertsScreen(vm, watch) { mint -> vm.checkAddress(mint); tab = 0 }
            }
        }
    }
}

@Composable
private fun Attribution() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Text(CoinGecko.ATTRIBUTION, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.clickable { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(CoinGecko.ATTRIBUTION_URL))) }.padding(vertical = 8.dp))
}

@Composable
fun CheckScreen(vm: MainViewModel, host: ComponentActivity, s: CheckState, walletConnected: Boolean) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var input by remember { mutableStateOf("") }
    LaunchedEffect(s.report?.address) { s.report?.address?.let { input = it } }
    val scan = rememberLauncherForActivityResult(ScanContract()) { res -> res.contents?.let { input = it; vm.checkInput(it) } }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Secondlook", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Scan, paste or share a Solana token and see the risks in plain words before you buy.", style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(value = input, onValueChange = { input = it }, label = { Text("Token address or link") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.checkInput(input) }, enabled = input.isNotBlank() && !s.loading) { Text("Check") }
            OutlinedButton(onClick = {
                scan.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt("Point at a token QR code").setBeepEnabled(false).setOrientationLocked(false))
            }) { Text("Scan QR") }
            OutlinedButton(onClick = {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString()?.let { input = it; vm.checkInput(it) }
            }) { Text("Paste") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Try:", style = MaterialTheme.typography.labelMedium)
            listOf("BONK" to "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263", "JUP" to "JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN", "WIF" to "EKpQGSJtjMFqKZ9KQanSqYXRcF8fBopzLHYxdM65zcjm").forEach { (sym, mint) ->
                AssistChip(onClick = { input = mint; vm.checkAddress(mint) }, enabled = !s.loading, label = { Text(sym) })
            }
        }
        if (s.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        s.error?.let { Text(it, color = Red) }
        val r = s.report; val v = s.verdict
        if (r != null && v != null) {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${r.name} (${r.symbol})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(r.address, style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(r.priceUsd?.let { Fmt.price(it) } ?: "No price", style = MaterialTheme.typography.headlineSmall)
                        r.change24hPct?.let { Text((if (it >= 0) "+" else "") + Fmt.pct(it) + " 24h", color = if (it >= 0) Green else Red) }
                    }
                }
            }
            Surface(color = v.level.color(), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(v.headline, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(14.dp))
            }
            v.flags.forEach { FlagRow(it) }
            Stats(r)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                    vm.toggleWatch()
                }) { Text(if (s.watched) "Watching \u2713" else "Watch for alerts") }
                if (walletConnected) OutlinedButton(onClick = { vm.signCheckNote(host) }) { Text("Sign check note") }
            }
            Text("For information only. Not financial advice or an endorsement of any token.", style = MaterialTheme.typography.labelSmall)
            Attribution()
        }
    }
}

@Composable
private fun FlagRow(f: Flag) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.padding(top = 6.dp).size(10.dp).background(f.level.color(), CircleShape))
        Column {
            Text(f.title, fontWeight = FontWeight.SemiBold)
            Text(f.detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Stats(r: com.berrycreative.secondlook.data.TokenReport) {
    val items = listOf(
        "Liquidity" to (r.liquidityUsd?.let { Fmt.usd(it) } ?: "n/a"),
        "24h volume" to (r.volume24hUsd?.let { Fmt.usd(it) } ?: "n/a"),
        "FDV" to (r.fdvUsd?.let { Fmt.usd(it) } ?: "n/a"),
        "Holders" to (r.holders?.let { "%,d".format(it) } ?: "n/a"),
        "Top 10 hold" to (r.top10Pct?.let { Fmt.pct(it) } ?: "n/a"),
        "Trust score" to (r.gtScore?.let { "%.0f / 100".format(it) } ?: "n/a"),
    )
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            items.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { (k, v) ->
                        Column(Modifier.weight(1f).padding(6.dp)) {
                            Text(k, style = MaterialTheme.typography.labelSmall)
                            Text(v, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            r.topPoolName?.let { Text("Top pool: $it", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(6.dp)) }
        }
    }
}

@Composable
fun WalletScreen(vm: MainViewModel, host: ComponentActivity, w: WalletState, onCheck: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Your wallet", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        if (w.address == null) {
            Text("Connect your wallet to check every token you already hold. Secondlook only reads balances and asks you to sign a plain-text note; it never sends a transaction.")
            SeekerConnectButton(onClick = { vm.connect(host) }, enabled = !w.busy)
        } else {
            Text("Connected: ${w.address.take(4)}\u2026${w.address.takeLast(4)}", fontFamily = FontFamily.Monospace)
            if (w.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            w.solBalance?.let { sol ->
                val usd = w.solPrice?.let { " (${Fmt.usd(it * sol)})" } ?: ""
                Text("SOL: ${"%.4f".format(sol)}$usd", style = MaterialTheme.typography.titleMedium)
            }
            if (w.holdings.isEmpty() && !w.busy) Text("No SPL tokens in this wallet on mainnet.", style = MaterialTheme.typography.bodySmall)
            w.holdings.forEach { h ->
                Card(Modifier.fillMaxWidth().clickable { onCheck(h.mint) }) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(h.symbol ?: h.mint.take(6) + "\u2026", fontWeight = FontWeight.SemiBold)
                            Text("%,.4f".format(h.amount), style = MaterialTheme.typography.bodySmall)
                        }
                        Text(h.valueUsd?.let { Fmt.usd(it) } ?: "no price")
                        Text("  Check \u203A", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.refreshHoldings() }, enabled = !w.busy) { Text("Refresh") }
                Button(onClick = { vm.signCheckNote(host) }, enabled = !w.busy) { Text("Sign a note") }
                TextButton(onClick = { vm.disconnect() }) { Text("Disconnect") }
            }
            w.signedNote?.let {
                Card(Modifier.fillMaxWidth()) { Text(it, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(12.dp)) }
            }
        }
        w.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        Attribution()
    }
}

@Composable
fun AlertsScreen(vm: MainViewModel, items: List<com.berrycreative.secondlook.data.WatchItem>, onCheck: (String) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Alerts", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Secondlook re-prices your watched tokens about every 15 minutes and sends a notification when the price moves past your limit or liquidity drops under your floor.", style = MaterialTheme.typography.bodySmall)
        if (items.isEmpty()) Text("Nothing watched yet. Check a token and tap Watch for alerts.")
        items.forEach { it0 ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(it0.symbol, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).clickable { onCheck(it0.address) })
                        Text("since " + Fmt.price(it0.basePriceUsd), style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val steps = listOf(2.0, 5.0, 10.0, 20.0, 50.0)
                        FilterChip(selected = true, onClick = {
                            val next = steps[(steps.indexOf(it0.moveAlertPct).coerceAtLeast(0) + 1) % steps.size]
                            vm.updateWatch(it0.copy(moveAlertPct = next))
                        }, label = { Text("Move \u00B1" + "%.0f".format(it0.moveAlertPct) + "%") })
                        val floors = listOf(10_000.0, 50_000.0, 250_000.0, 1_000_000.0)
                        FilterChip(selected = true, onClick = {
                            val next = floors[(floors.indexOf(it0.minLiquidityUsd).coerceAtLeast(0) + 1) % floors.size]
                            vm.updateWatch(it0.copy(minLiquidityUsd = next))
                        }, label = { Text("Liquidity < " + Fmt.usd(it0.minLiquidityUsd)) })
                        TextButton(onClick = { vm.removeWatch(it0.address) }) { Text("Remove") }
                    }
                }
            }
        }
        val ctx = androidx.compose.ui.platform.LocalContext.current
        var alertNote by remember { mutableStateOf<String?>(null) }
        if (items.isNotEmpty()) Button(onClick = {
            val denied = Build.VERSION.SDK_INT >= 33 &&
                androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
            alertNote = if (denied) "Notifications are turned off for Secondlook, so an alert can't be shown. Turn them on in your phone's app settings." else "Checked. You'll get a notification only if a limit was crossed."
            vm.runAlertsNow()
        }) { Text("Check alerts now") }
        alertNote?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        Attribution()
    }
}
