# Secondlook

**Check a Solana token before you buy it.** Secondlook is a native Android app for Seeker and other Android phones, built by Berry Creative LLC. Scan a QR code, paste an address, or share a link from any app, and Secondlook turns live CoinGecko data into plain-language red, amber and green flags. Watch a token and your phone gets a notification when its price moves past your limit or its liquidity drops under your floor. Connect your wallet with Seeker Connect to check the tokens you already hold and to sign a short check note. Secondlook never sends a transaction.

We're a small business, and we're excited and eager to be part of history in the blockchain community!

## Screenshots

| Check | Red flags | Alert | Wallet |
| --- | --- | --- | --- |
| ![Check](docs/shots/check.png) | ![Red flags](docs/shots/redflags.png) | ![Alert](docs/shots/alert.png) | ![Wallet](docs/shots/wallet.png) |

Tokens shown in screenshots and the demo are example data, not endorsements.

## Install

1. Download `secondlook-1.0.1.apk` from the [latest release](https://github.com/BerryCreativ/secondlook/releases/latest).
2. Install it on a Seeker, any Android 8.0+ phone, or an emulator with the [Fake Wallet](https://github.com/solana-mobile/mobile-wallet-adapter/releases) installed.
3. Open Secondlook and tap BONK, JUP or WIF, or share any Solana token link into the app.

## What it does

- **Check.** Paste, scan (camera QR, including Solana Pay links with `spl-token=`) or share (Android share sheet) a token. You get the price, the 24h move, and a verdict built from mint authority, freeze authority, honeypot flag, pool liquidity, holder concentration, pool age, 24h sell pressure, holder count and GeckoTerminal score.
- **Wallet.** Connect with Seeker Connect (Mobile Wallet Adapter). Secondlook reads your SOL and SPL balances from Solana mainnet, prices them with CoinGecko, and opens a check for any holding in one tap. **Sign check note** signs a plain-text summary of the last check with your wallet: proof that you looked, and no funds move.
- **Alerts.** Watch any checked token. A WorkManager job re-prices the watchlist about every 15 minutes in one CoinGecko call and sends a notification when a token moves past your ±% limit or its liquidity drops under your floor. Tap the notification to re-check it.

### Verdict rules

| Signal | Red | Amber | Green |
| --- | --- | --- | --- |
| Mint authority | still set | | renounced |
| Freeze authority | still set | | none |
| Honeypot flag | yes | | |
| Pool liquidity | under $10K | under $100K | $100K or more |
| Top 10 holders | over 80% | over 50% | 50% or less |
| Oldest top pool | under 24 h | under 7 days | 7 days or more |
| 24h sells in top pool | | 65% or more of trades | |
| GeckoTerminal score | | under 30 | |
| Holders | | under 500 | |

Missing data is shown as "not reported" and never counted as safe. If any signal is missing, the best result reads "No red flags in the reported data; N signals not reported". Only a token with every signal reported can read "No red flags in this data". Secondlook does not call any token safe.

## How CoinGecko API is used

CoinGecko data drives every screen:

| Feature | Endpoint (CoinGecko onchain / GeckoTerminal API) | Fields used |
| --- | --- | --- |
| Check | `GET /networks/solana/tokens/{mint}/info` | mint and freeze authority, honeypot, holders count and top-10 share, GeckoTerminal score |
| Check | `GET /networks/solana/tokens/{mint}?include=top_pools` | price, liquidity, FDV, 24h volume, top pool age, 24h buys and sells, 24h change |
| Wallet and Alerts | `GET /networks/solana/tokens/multi/{mints}` | price and liquidity for up to 30 tokens per call |

Attribution: "Data provided by CoinGecko" with a link to [coingecko.com/en/api](https://www.coingecko.com/en/api) appears on every screen that shows the data. Responses are cached for 30 to 60 seconds to stay within rate limits.

**No API key ships in the APK.** The app calls the public keyless endpoint (`api.geckoterminal.com/api/v2`), so there is no key to extract. For higher limits, `proxy/` holds a small Cloudflare Worker that adds a paid key on the server side; point `CoinGecko.BASE` at it.

## How Solana Mobile is used

- Started from the official template: `npx solana-mobile@latest create -t kotlin-compose-minimal` (Kotlin, Jetpack Compose, Seeker Connect).
- **Seeker Connect / Mobile Wallet Adapter**: `connect`, `restore`, `disconnect` and `signMessages` through `com.solanamobile:seeker-connect` 0.2.0 and the `SeekerConnectButton` and dialogs from `seeker-connect-compose`. Chain: `solana:mainnet`.
- **Onchain data**: `getBalance` and `getTokenAccountsByOwner` (SPL Token and Token-2022) on Solana mainnet for the connected wallet.
- **Phone-only features**: camera QR scanning (ZXing), the Android share target for `text/plain`, WorkManager background checks, and notifications that re-open the token.
- Tested end to end on an Android 14 emulator with the Solana Mobile Fake Wallet: authorize, read balances, sign message, disconnect.

## Build from source

```bash
# JDK 17+ and an Android SDK with platform android-37
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew testDebugUnitTest   # 14 unit tests: parser on a real CoinGecko response, verdict rules, address parsing, alert rules
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
```

Release signing reads `keystore.properties` (gitignored) or the path in `SECONDLOOK_KEYSTORE_PROPS`. See `.env.example`. The app needs no API keys or secrets to run.

## Project layout

```
app/src/main/java/com/berrycreative/secondlook/
  MainActivity.kt      Compose UI: Check, Wallet, Alerts; share and notification intents
  MainViewModel.kt     Seeker Connect session, checks, holdings, signing
  AlertWorker.kt       WorkManager job and notifications
  data/CoinGecko.kt    CoinGecko onchain API client and parser
  data/Verdict.kt      Verdict rules and formatting
  data/SolanaRpc.kt    Read-only Solana RPC
  data/AddressInput.kt Address, Solana Pay and link parsing
  data/Watchlist.kt    On-device watchlist and alert rules
proxy/                 Optional key-holding proxy (not used by the release APK)
```

## Built during the hackathon

Secondlook is a new project, started on Dec 11, 2026, inside the Long Tail build window (Dec 1 to 15). Everything beyond the template scaffold was written for this entry.

## Demo

Video (under 3 minutes): https://youtu.be/TAu8TjOEPSU

## License

MIT © 2026 Berry Creative LLC
