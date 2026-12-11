package com.berrycreative.secondlook

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.berrycreative.secondlook.data.AddressInput
import com.berrycreative.secondlook.data.CoinGecko
import com.berrycreative.secondlook.data.Holding
import com.berrycreative.secondlook.data.SolanaRpc
import com.berrycreative.secondlook.data.TokenReport
import com.berrycreative.secondlook.data.Verdict
import com.berrycreative.secondlook.data.VerdictEngine
import com.berrycreative.secondlook.data.WatchItem
import com.berrycreative.secondlook.data.Watchlist
import com.funkatronics.encoders.Base58
import com.solanamobile.seekerconnect.DappIdentity
import com.solanamobile.seekerconnect.SeekerConnect
import com.solanamobile.seekerconnect.SeekerConnectConfig
import com.solanamobile.seekerconnect.SeekerConnectException
import com.solanamobile.seekerconnect.android.MwaSeekerLink
import com.solanamobile.seekerconnect.android.SharedPreferencesAuthorizationCache
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant

data class CheckState(
    val loading: Boolean = false,
    val report: TokenReport? = null,
    val verdict: Verdict? = null,
    val error: String? = null,
    val watched: Boolean = false,
)

data class WalletState(
    val address: String? = null,
    val busy: Boolean = false,
    val solBalance: Double? = null,
    val solPrice: Double? = null,
    val holdings: List<Holding> = emptyList(),
    val message: String? = null,
    val signedNote: String? = null,
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    val dialogs = SeekerConnectDialogState()
    private val watchlist = Watchlist(application)

    private val seekerConnect = SeekerConnect(
        SeekerConnectConfig(
            identity = DappIdentity("Secondlook", "https://berrycreativ.github.io/secondlook", "favicon.png"),
            chain = "solana:mainnet",
        ),
        MwaSeekerLink(application),
        SharedPreferencesAuthorizationCache(application),
        dialogs,
    )

    private val _check = MutableStateFlow(CheckState())
    val check: StateFlow<CheckState> = _check.asStateFlow()
    private val _wallet = MutableStateFlow(WalletState())
    val wallet: StateFlow<WalletState> = _wallet.asStateFlow()
    private val _watch = MutableStateFlow(watchlist.all())
    val watch: StateFlow<List<WatchItem>> = _watch.asStateFlow()

    init {
        seekerConnect.authorization
            .onEach { auth ->
                val addr = auth?.accounts?.firstOrNull()?.address
                _wallet.update { it.copy(address = addr) }
                if (addr != null) refreshHoldings() else _wallet.update { WalletState() }
            }
            .launchIn(viewModelScope)
        viewModelScope.launch { runCatching { seekerConnect.restore() } }
    }

    // ---- Check ----
    fun checkInput(raw: String) {
        val addr = AddressInput.extract(raw)
        if (addr == null) {
            checkJob?.cancel()
            _wallet.update { it.copy(signedNote = null) }
            _check.value = CheckState(error = "That doesn't look like a Solana token address.")
            return
        }
        checkAddress(addr)
    }

    private var checkJob: Job? = null

    fun checkAddress(address: String) {
        // A newer check replaces the one in flight, so a slow old answer can never overwrite it.
        checkJob?.cancel()
        _wallet.update { it.copy(signedNote = null) }
        checkJob = viewModelScope.launch { runCheck(address) }
    }

    private suspend fun runCheck(address: String) {
        _check.value = CheckState(loading = true)
        try {
            val r = withContext(Dispatchers.IO) { CoinGecko.tokenReport(address) }
            _check.value = CheckState(report = r, verdict = VerdictEngine.evaluate(r, Instant.now()), watched = watchlist.contains(address))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = if (e is java.io.FileNotFoundException || (e.message ?: "").contains("404")) "CoinGecko has no Solana market data for this address." else e.message ?: "Check failed"
            _check.value = CheckState(error = msg)
        }
    }

    fun toggleWatch() {
        val r = _check.value.report ?: return
        if (watchlist.contains(r.address)) watchlist.remove(r.address)
        else watchlist.upsert(WatchItem(r.address, r.symbol, r.priceUsd ?: 0.0))
        _watch.value = watchlist.all()
        _check.update { it.copy(watched = watchlist.contains(r.address)) }
        AlertWorker.schedule(getApplication())
    }

    fun removeWatch(address: String) { watchlist.remove(address); _watch.value = watchlist.all() }
    fun updateWatch(item: WatchItem) { watchlist.upsert(item); _watch.value = watchlist.all() }
    fun runAlertsNow() = AlertWorker.runNow(getApplication())

    // ---- Wallet (Seeker Connect / Mobile Wallet Adapter) ----
    fun connect(host: ComponentActivity) = viewModelScope.launch {
        walletAction { seekerConnect.connect(host); null }
    }

    fun disconnect() = viewModelScope.launch { walletAction { seekerConnect.disconnect(); null } }

    fun refreshHoldings() = viewModelScope.launch {
        val owner = _wallet.value.address ?: return@launch
        _wallet.update { it.copy(busy = true, message = null) }
        try {
            val (sol, balances) = withContext(Dispatchers.IO) { SolanaRpc.solBalance(owner) to SolanaRpc.tokenBalances(owner) }
            val quotes = withContext(Dispatchers.IO) { CoinGecko.quotes(listOf(CoinGecko.WSOL) + balances.keys) }
            val holdings = balances.map { (mint, amt) -> Holding(mint, amt, quotes[mint]?.symbol, quotes[mint]?.priceUsd) }
                .sortedByDescending { it.valueUsd ?: -1.0 }
            _wallet.update { it.copy(solBalance = sol, solPrice = quotes[CoinGecko.WSOL]?.priceUsd, holdings = holdings) }
        } catch (e: Exception) {
            _wallet.update { it.copy(message = "Couldn't load balances: ${e.message}") }
        } finally {
            _wallet.update { it.copy(busy = false) }
        }
    }

    /** Signs a short, human-readable note about the last check with the connected wallet. No transaction, no funds. */
    fun signCheckNote(host: ComponentActivity) = viewModelScope.launch {
        val r = _check.value.report
        val v = _check.value.verdict
        walletAction {
            val address = checkNotNull(_wallet.value.address) { "Connect a wallet first" }
            val note = if (r != null && v != null)
                "Secondlook check\nToken: ${r.symbol} ${r.address}\nResult: ${v.headline}\nChecked: ${Instant.ofEpochMilli(r.fetchedAtMs)}\nData: CoinGecko"
            else "Secondlook: I own this wallet. ${Instant.now()}"
            val sig = seekerConnect.signMessages(host, listOf(address), listOf(note.encodeToByteArray())).single()
            _wallet.update { it.copy(signedNote = note + "\n\nSignature: " + Base58.encodeToString(sig)) }
            "Signed with your wallet. No transaction was sent."
        }
    }

    private suspend fun walletAction(action: suspend () -> String?) {
        _wallet.update { it.copy(busy = true, message = null) }
        try {
            val m = action()
            _wallet.update { it.copy(message = m) }
        } catch (e: SeekerConnectException) {
            _wallet.update { it.copy(message = "Wallet: ${e.code}") }
        } catch (e: Exception) {
            _wallet.update { it.copy(message = e.message) }
        } finally {
            _wallet.update { it.copy(busy = false) }
        }
    }
}
