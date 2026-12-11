// Forwards /networks/... requests to CoinGecko's onchain API and adds the key server-side.
export default {
  async fetch(request, env) {
    if (request.method !== "GET") return new Response("GET only", { status: 405 });
    const u = new URL(request.url);
    if (!u.pathname.startsWith("/networks/solana/")) return new Response("Not found", { status: 404 });
    const target = "https://pro-api.coingecko.com/api/v3/onchain" + u.pathname + u.search;
    return fetch(target, { headers: { accept: "application/json", "x-cg-pro-api-key": env.COINGECKO_API_KEY } });
  },
};
