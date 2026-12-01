import { createSearchHandler, normalizeProduct } from "./search.ts";

function assert(value: unknown, message = "Assertion failed"): void {
  if (!value) throw new Error(message);
}
function request(query = "leche", page = 1, token = "synthetic") {
  return new Request("https://example.invalid/?q=" + encodeURIComponent(query) + "&page=" + page,
    { headers: token ? { Authorization: "Bearer " + token } : {} });
}
const sample = {
  code: "0012345678905", product_name: "Leche", brands: "Marca", nutrition_data_per: "100ml",
  nutriments: { "energy-kcal_100g": 80, proteins_100g: 0, carbohydrates_100g: 4.8, fat_100g: 4.5 },
};

Deno.test("authentication is required even for a cached search", async () => {
  let allowed = true, calls = 0;
  const handler = createSearchHandler({ authorize: async () => allowed,
    fetcher: (async () => { calls++; return Response.json({ products: [sample], count: 1 }); }) as typeof fetch });
  assert((await handler(request("leche", 1, ""))).status === 401);
  assert((await handler(request())).status === 200);
  allowed = false;
  assert((await handler(request())).status === 401);
  assert(calls === 1);
});
Deno.test("validates query, page and method without contacting OFF", async () => {
  let calls = 0;
  const handler = createSearchHandler({ authorize: async () => true,
    fetcher: (async () => { calls++; return Response.json({}); }) as typeof fetch });
  for (const [query, page] of [["a", 1], ["  ", 1], ["x".repeat(81), 1], ["leche", 0], ["leche", 51]] as const) {
    assert((await handler(request(query, page))).status === 400);
  }
  assert((await handler(new Request("https://example.invalid", { method: "POST" }))).status === 405);
  assert((await handler(new Request("https://example.invalid", { method: "OPTIONS" }))).status === 204);
  assert(calls === 0);
});
Deno.test("preserves zero, missing data, units, leading zeros and filters invalid barcodes", () => {
  const product = normalizeProduct(sample)!;
  assert(product.barcode === "0012345678905" && product.protein_g_100 === 0);
  assert(product.nutrition_basis === "100ml" && product.id === null);
  const incomplete = normalizeProduct({ ...sample, nutrition_data_per: "serving",
    nutriments: { proteins_100g: -1, fat_100g: "0" } })!;
  assert(incomplete.protein_g_100 === null && incomplete.fat_g_100 === null);
  assert(incomplete.nutrition_basis === null && incomplete.energy_kcal_100 === null);
  assert(normalizeProduct({ code: "not-a-barcode" }) === null);
});
Deno.test("search URL, cache, throttling and pagination", async () => {
  let time = 100_000, calls = 0;
  const handler = createSearchHandler({ authorize: async () => true, now: () => time,
    fetcher: (async (input) => {
      calls++;
      const url = new URL(String(input));
      assert(url.hostname === "world.openfoodfacts.org" && url.pathname === "/cgi/search.pl");
      assert(url.searchParams.get("search_terms") === "Leche entera");
      assert(url.searchParams.get("page_size") === "20");
      return Response.json({ products: [sample], count: 41 });
    }) as typeof fetch });
  const first = await (await handler(request("Leche,(entera)"))).json();
  assert(first.products.length === 1 && first.has_more);
  assert((await handler(request("leche entera"))).status === 200);
  assert(calls === 1);
  assert((await handler(request("Leche entera", 2))).status === 429);
  time += 6500;
  assert((await handler(request("Leche entera", 2))).status === 200);
  assert(calls === 2);
});
Deno.test("concurrent identical requests share one external request", async () => {
  let calls = 0;
  let release!: () => void;
  const gate = new Promise<void>((resolve) => { release = resolve; });
  const handler = createSearchHandler({ authorize: async () => true,
    fetcher: (async () => { calls++; await gate; return Response.json({ products: [sample], count: 1 }); }) as typeof fetch });
  const a = handler(request()), b = handler(request());
  release();
  const responses = await Promise.all([a, b]);
  assert(calls === 1);
  for (const response of responses) assert((await response.json()).products.length === 1);
});
Deno.test("upstream limits and malformed responses are not empty successes", async () => {
  let time = 100_000, calls = 0;
  const handler = createSearchHandler({ authorize: async () => true, now: () => time,
    fetcher: (async () => { calls++; return new Response(null, { status: 429 }); }) as typeof fetch });
  assert((await handler(request())).status === 429);
  time += 6500;
  assert((await handler(request())).status === 429 && calls === 1);
  const malformed = createSearchHandler({ authorize: async () => true,
    fetcher: (async () => Response.json({ wrong: [] })) as typeof fetch });
  assert((await malformed(request())).status === 502);
});
