import { createClient } from "@supabase/supabase-js";

function responderError(mensaje: string, estado: number): Response {
  return Response.json({ error: mensaje }, { status: estado });
}

function conflictoCodigoBarras(): Response {
  return Response.json(
    {
      error: "El código de barras ya está registrado",
      code: "BARCODE_CONFLICT",
    },
    { status: 409 },
  );
}

function nutrienteValido(valor: unknown): number | null {
  return typeof valor === "number" &&
      Number.isFinite(valor) && valor >= 0
    ? valor
    : null;
}

Deno.serve(async (solicitud: Request) => {
  if (solicitud.method !== "POST") {
    return responderError("Método no permitido", 405);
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

  // Cliente administrativo exclusivo del backend.
  const claveServicio = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");

  if (!claveServicio) {
    return responderError("Configuración del backend incompleta", 500);
  }

  const administrador = createClient(
    Deno.env.get("SUPABASE_URL")!,
    claveServicio,
  );

  // Leer y validar el código de barras.
  let cuerpo: { barcode?: unknown };

  try {
    cuerpo = await solicitud.json();
  } catch {
    return responderError("JSON inválido", 400);
  }

  const codigoBarras = cuerpo?.barcode;

  if (
    typeof codigoBarras !== "string" ||
    !/^\d{8,14}$/.test(codigoBarras)
  ) {
    return responderError("Código de barras inválido", 400);
  }

  // Reutilizar productos visibles para el usuario.
  const { data: productoLocal, error: errorLocal } = await supabase
    .from("food_products")
    .select("id, barcode, name, visibility_status")
    .eq("barcode", codigoBarras)
    .maybeSingle();

  if (errorLocal) {
    return responderError("Error al consultar el catálogo local", 500);
  }

  if (productoLocal) {
    return Response.json({
      ok: true,
      source: "local",
      product_id: productoLocal.id,
      barcode: productoLocal.barcode,
      name: productoLocal.name,
      visibility_status: productoLocal.visibility_status,
    });
  }

  // Evitar duplicados sin revelar información de productos privados.
  const { data: productoExistente, error: errorExistente } = await administrador
    .from("food_products")
    .select("id")
    .eq("barcode", codigoBarras)
    .maybeSingle();

  if (errorExistente) {
    return responderError("Error al verificar el catálogo", 500);
  }

  if (productoExistente) {
    return conflictoCodigoBarras();
  }

  // Consultar Open Food Facts.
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
      return responderError("Producto no encontrado en Open Food Facts", 404);
    }

    // Validar los datos recibidos del catálogo externo.
    const producto = datos.product;
    const nutrientes = producto.nutriments ?? {};

    const nombreProducto = typeof producto.product_name === "string"
      ? producto.product_name.trim()
      : "";

    if (!nombreProducto) {
      return responderError("El producto no tiene un nombre válido", 422);
    }

    if (datos.code !== codigoBarras) {
      return responderError(
        "El código de barras no coincide con la consulta",
        502,
      );
    }

    const unidad = producto.nutrition_data_per;
    const baseNutricional = unidad === "100g" || unidad === "100ml"
      ? unidad
      : null;

    const nutricion = {
      nutrition_basis: baseNutricional,
      energy_kcal_100: nutrienteValido(nutrientes["energy-kcal_100g"]),
      protein_g_100: nutrienteValido(nutrientes.proteins_100g),
      carbs_g_100: nutrienteValido(nutrientes.carbohydrates_100g),
      fat_g_100: nutrienteValido(nutrientes.fat_100g),
    };

    // Guardar el producto validado en el catálogo público.
    const { data: productoGuardado, error: errorGuardado } = await administrador
      .from("food_products")
      .insert({
        barcode: codigoBarras,
        name: nombreProducto,
        brand: typeof producto.brands === "string" ? producto.brands : null,
        ...nutricion,
        source: "open_food_facts",
        visibility_status: "published",
        created_by: null,
        last_synced_at: new Date().toISOString(),
      })
      .select("id, barcode, name, visibility_status")
      .single();

    if (errorGuardado) {
      // Otro proceso pudo registrar el mismo producto.
      if (errorGuardado.code === "23505") {
        return conflictoCodigoBarras();
      }

      console.error("Error al guardar producto:", errorGuardado.code);
      return responderError("No se pudo guardar el producto", 500);
    }

    return Response.json({
      ok: true,
      source: "open_food_facts",
      product_id: productoGuardado.id,
      barcode: productoGuardado.barcode,
      name: productoGuardado.name,
      visibility_status: productoGuardado.visibility_status,
      ...nutricion,
    });
  } catch {
    return responderError("Error de comunicación con Open Food Facts", 502);
  }
});
