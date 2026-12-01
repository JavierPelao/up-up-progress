export type SearchDependencies = {
  authorize: (authorization: string) => Promise<boolean>;
  fetcher?: typeof fetch;
  now?: () => number;
};

const headers = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "GET, OPTIONS",
  "Cache-Control": "no-store",
};
function reply(body: unknown, status = 200, extra: Record<string, string> = {}) {
  return Response.json(body, { status, headers: { ...headers, ...extra } });
}
function text(value: unknown): string | null {
  return typeof value === "string" && value.trim() ? value.trim() : null;
}
function nutrient(value: unknown): number | null {
  return typeof value === "number" && Number.isFinite(value) && value >= 0 && value <= 99999999.99 ? value : null;
}
export function normalizeProduct(value: unknown) {
  if (!value || typeof value !== "object") return null;
  const product = value as Record<string, unknown>;
  const code = text(product.code);
  if (!code || !/^\d{8,14}$/.test(code)) return null;
  const nutrients = (product.nutriments && typeof product.nutriments === "object"
    ? product.nutriments : {}) as Record<string, unknown>;
  return {
    id: null, barcode: code,
    name: text(product.product_name), brand: text(product.brands),
    // Misma interpretación conservadora del lookup/sync existentes.
    nutrition_basis: product.nutrition_data_per === "100g" ? "100g" :
      product.nutrition_data_per === "100ml" ? "100ml" : null,
    energy_kcal_100: nutrient(nutrients["energy-kcal_100g"]),
    protein_g_100: nutrient(nutrients.proteins_100g),
    carbs_g_100: nutrient(nutrients.carbohydrates_100g),
    fat_g_100: nutrient(nutrients.fat_100g),
  };
}

export function createSearchHandler(dependencies: SearchDependencies) {
  const fetcher = dependencies.fetcher ?? fetch;
  const now = dependencies.now ?? Date.now;
  const cache = new Map<string, { expires: number; body: unknown }>();
  const inFlight = new Map<string, Promise<Response>>();
  let nextRequestAt = 0;
  return async (req: Request): Promise<Response> => {
    if (req.method === "OPTIONS") return new Response(null, { status: 204, headers });
    if (req.method !== "GET") return reply({ error: "Método no permitido" }, 405);
    const authorization = req.headers.get("Authorization");
    if (!authorization?.startsWith("Bearer ")) return reply({ error: "Autenticación requerida" }, 401);
    try {
      if (!await dependencies.authorize(authorization)) return reply({ error: "Sesión inválida" }, 401);
    } catch {
      return reply({ error: "No se pudo verificar la sesión" }, 503);
    }
    const url = new URL(req.url);
    const rawQuery = url.searchParams.get("q") ?? "";
    const query = rawQuery.replace(/[^\p{L}\p{N}\s'-]/gu, " ").trim().replace(/\s+/g, " ");
    const rawPage = url.searchParams.get("page") ?? "1";
    const page = Number(rawPage);
    if (rawQuery.length > 80 || query.length < 2 || !/^\d+$/.test(rawPage) ||
      !Number.isInteger(page) || page < 1 || page > 50) {
      return reply({ error: "Escribe entre 2 y 80 caracteres y una página válida" }, 400);
    }
    const key = query.toLocaleLowerCase("es") + "|" + page;
    const cached = cache.get(key);
    if (cached && cached.expires > now()) return reply(cached.body);
    const pending = inFlight.get(key);
    if (pending) return (await pending).clone();
    if (now() < nextRequestAt) return reply({ error: "Espera antes de buscar de nuevo" }, 429,
      { "Retry-After": String(Math.max(1, Math.ceil((nextRequestAt - now()) / 1000))) });
    nextRequestAt = now() + 6500;
    const operation = (async () => {
      // El API v2 no admite búsqueda libre por nombre; la documentación remite al buscador v1.
      const target = new URL("https://world.openfoodfacts.org/cgi/search.pl");
      target.search = new URLSearchParams({
        search_terms: query, search_simple: "1", action: "process", json: "1",
        page: String(page), page_size: "20",
        fields: "code,product_name,brands,nutrition_data_per,nutriments",
      }).toString();
      try {
        const response = await fetcher(target, {
          headers: { "User-Agent": "UpUpProgress/0.1 (https://github.com/JavierPelao/up-up-progress)" },
          signal: AbortSignal.timeout(10_000),
        });
        if (response.status === 429) {
          nextRequestAt = Math.max(nextRequestAt, now() + 60_000);
          return reply({ error: "Límite de búsquedas del proveedor" }, 429, { "Retry-After": "60" });
        }
        if (!response.ok) return reply({ error: "Open Food Facts no está disponible" }, 502);
        const data = await response.json();
        if (!Array.isArray(data.products)) return reply({ error: "Respuesta externa inválida" }, 502);
        const products = data.products.slice(0, 20).map(normalizeProduct).filter((p: unknown) => p !== null);
        const body = {
          products,
          has_more: page < 50 && (typeof data.count === "number" ? page * 20 < data.count : data.products.length >= 20),
        };
        for (const [oldKey, entry] of cache) if (entry.expires <= now()) cache.delete(oldKey);
        if (cache.size >= 50) cache.delete(cache.keys().next().value!);
        cache.set(key, { expires: now() + 5 * 60_000, body });
        return reply(body);
      } catch {
        return reply({ error: "No se pudo completar la búsqueda externa" }, 502);
      }
    })();
    inFlight.set(key, operation);
    try { return (await operation).clone(); } finally { inFlight.delete(key); }
  };
}
