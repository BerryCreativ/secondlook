# Optional CoinGecko proxy

The APK calls CoinGecko's public onchain (GeckoTerminal) endpoints and ships with no API key.
If you have a paid CoinGecko key and want higher rate limits, deploy this small Cloudflare Worker with the key stored as a secret, then change `CoinGecko.BASE` in `app/src/main/java/com/berrycreative/secondlook/data/CoinGecko.kt` to your worker URL.

```bash
npx wrangler secret put COINGECKO_API_KEY
npx wrangler deploy worker.js --name secondlook-proxy
```

The key lives only in the worker, never in the app or this repo.
