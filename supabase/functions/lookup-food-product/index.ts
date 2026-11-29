import { createClient } from "@supabase/supabase-js";

function responderError(mensaje: string, estado: number): Response {
  return Response.json({ error: mensaje }, { status: estado });
}

Deno.serve(async (solicitud: Request) => {
  if (solicitud.method !== "GET") {
    return responderError("Método no permitido", 405);
  }

  // Validar el código de barras.
  const codigoBarras = new URL(solicitud.url).searchParams.get("barcode");

  if (!codigoBarras || !/^\d{8,14}$/.test(codigoBarras)) {
    return responderError("Código de barras inválido", 400);
  }

  // Autenticar al usuario y respetar las políticas RLS.
  const token = solicitud.headers.get("Authorization");

  if (!token?.startsWith("Bearer ")) {
    return responderError("Autenticación requerida", 401);
  }

  const supabase = createClient(
    Deno.env.get("SUPABASE_URL")!,
    Deno.env.get("SUPABASE_ANON_KEY")!,
    { global: { headers: { Authorization: token } } },
  );

  const {
    data: { user: usuario },
    error: errorAutenticacion,
  } = await supabase.auth.getUser();

  if (errorAutenticacion || !usuario) {
    return responderError("Sesión inválida o expirada", 401);
  }

  // Buscar primero en el catálogo local.
  const { data: productoLocal, error: errorLocal } = await supabase
    .from("food_products")
    .select("*")
    .eq("barcode", codigoBarras)
    .maybeSingle();

  if (errorLocal) {
    return responderError("Error al consultar el catálogo local", 500);
  }

  if (productoLocal) {
    return Response.json({
      source: "local",
      barcode: productoLocal.barcode,
      name: productoLocal.name,
      brand: productoLocal.brand,
      nutrition_basis: productoLocal.nutrition_basis,
      energy_kcal_100: productoLocal.energy_kcal_100,
      protein_g_100: productoLocal.protein_g_100,
      carbs_g_100: productoLocal.carbs_g_100,
      fat_g_100: productoLocal.fat_g_100,
    });
  }

  // Consultar Open Food Facts si el producto no existe localmente.
  const url =
    `https://world.openfoodfacts.org/api/v2/product/${codigoBarras}.json` +
    "?fields=code,product_name,brands,nutriments,nutrition_data_per";

  try {
    const respuesta = await fetch(url, {
      headers: {
        "User-Agent":
          "UpUpProgress/0.1 (https://github.com/JavierPelao/up-up-progress)",
      },
    });

    if (!respuesta.ok) {
      return responderError("No se pudo consultar Open Food Facts", 502);
    }

    const datos = await respuesta.json();

    if (datos.status !== 1 || !datos.product) {
      return responderError("Producto no encontrado", 404);
    }

    const producto = datos.product;
    const nutrientes = producto.nutriments ?? {};
    const unidad = producto.nutrition_data_per;

    // Identificar si los nutrientes corresponden a 100 g o 100 ml.
    const baseNutricional = unidad === "100g" || unidad === "100ml"
      ? unidad
      : null;

    return Response.json({
      source: "open_food_facts",
      barcode: datos.code,
      name: producto.product_name ?? null,
      brand: producto.brands ?? null,
      nutrition_basis: baseNutricional,
      energy_kcal_100: nutrientes["energy-kcal_100g"] ?? null,
      protein_g_100: nutrientes.proteins_100g ?? null,
      carbs_g_100: nutrientes.carbohydrates_100g ?? null,
      fat_g_100: nutrientes.fat_100g ?? null,
    });
  } catch {
    return responderError("Error de comunicación con Open Food Facts", 502);
  }
});
