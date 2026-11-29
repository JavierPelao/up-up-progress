import { createClient } from "@supabase/supabase-js";

import {
  calculateAutomaticNutritionGoals,
  isActivityLevel,
  isPhysicalGoal,
  NutritionCalculationError,
} from "../_shared/nutrition-calculator.ts";

import { validateManualGoals } from "../_shared/manual-goals.ts";
import { validateWeightLog } from "../_shared/weight-log.ts";
import { validateOnboarding } from "../_shared/onboarding.ts";

const columnasMeta = `
  id,
  goal_type,
  activity_level,
  nutrition_goal_mode,
  daily_calorie_target,
  daily_protein_target_g,
  daily_carbs_target_g,
  daily_fat_target_g,
  calorie_adjustment_pct,
  calculation_weight_kg,
  estimated_tdee_kcal,
  effective_at
`;

Deno.serve(async (solicitud: Request) => {
  if (solicitud.method !== "POST") {
    return Response.json(
      { error: "Método no permitido." },
      { status: 405 },
    );
  }

  const autorizacion = solicitud.headers.get("Authorization");

  if (!autorizacion?.startsWith("Bearer ")) {
    return Response.json(
      { error: "Se requiere autenticación." },
      { status: 401 },
    );
  }

  const urlSupabase = Deno.env.get("SUPABASE_URL");
  const claveAnonima = Deno.env.get("SUPABASE_ANON_KEY");

  if (!urlSupabase || !claveAnonima) {
    return Response.json(
      { error: "Configuración incompleta." },
      { status: 500 },
    );
  }

  // Cliente con permisos del usuario: aplica RLS.
  const supabase = createClient(urlSupabase, claveAnonima, {
    global: {
      headers: { Authorization: autorizacion },
    },
    auth: {
      autoRefreshToken: false,
      persistSession: false,
    },
  });

  const token = autorizacion.slice("Bearer ".length).trim();

  const {
    data: { user },
    error: errorAutenticacion,
  } = await supabase.auth.getUser(token);

  if (errorAutenticacion || !user) {
    return Response.json(
      { error: "Sesión no válida." },
      { status: 401 },
    );
  }

  const cuerpoOriginal = await solicitud.text();
  let cuerpo: Record<string, unknown> | null = null;

  if (cuerpoOriginal.trim()) {
    let contenido: unknown;

    try {
      contenido = JSON.parse(cuerpoOriginal);
    } catch {
      return Response.json(
        { error: "JSON no válido." },
        { status: 400 },
      );
    }

    if (
      typeof contenido !== "object" ||
      contenido === null ||
      Array.isArray(contenido)
    ) {
      return Response.json(
        { error: "Se requiere un objeto JSON." },
        { status: 400 },
      );
    }

    cuerpo = contenido as Record<string, unknown>;
  }

  // El alta se confirma en una sola transacción; el UUID procede del token verificado.
  if (
    cuerpo?.action === "onboarding_status" ||
    cuerpo?.action === "complete_onboarding"
  ) {
    const claveServicio = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
    if (!claveServicio) {
      return Response.json({ error: "No se pudo preparar el guardado." }, {
        status: 500,
      });
    }
    const admin = createClient(urlSupabase, claveServicio, {
      auth: { autoRefreshToken: false, persistSession: false },
    });
    if (cuerpo.action === "onboarding_status") {
      const { data, error } = await admin.rpc("get_onboarding_state", {
        p_user_id: user.id,
      });
      if (error) {
        return Response.json({
          error: "No se pudo consultar tu configuración.",
        }, { status: 500 });
      }
      return Response.json({ onboarding: data });
    }
    let input;
    try {
      input = validateOnboarding(cuerpo);
    } catch (error) {
      return Response.json({
        error: error instanceof Error
          ? error.message
          : "Revisa los datos del perfil.",
        ...(error instanceof NutritionCalculationError
          ? { code: error.code }
          : {}),
      }, { status: error instanceof NutritionCalculationError ? 422 : 400 });
    }
    const { data, error } = await admin.rpc("complete_onboarding", {
      ...input,
      p_user_id: user.id,
    });
    if (error) {
      return Response.json({
        error: "No se pudieron guardar tus datos. Puedes volver a intentarlo.",
      }, { status: 500 });
    }
    return Response.json({ onboarding: data });
  }

  // Las metas manuales se validan con los mismos límites y precisión de Kotlin.
  if (cuerpo?.action === "save_manual") {
    let metasManuales;

    try {
      metasManuales = validateManualGoals(cuerpo);
    } catch (error) {
      return Response.json(
        {
          error: error instanceof Error
            ? error.message
            : "Metas manuales inválidas.",
        },
        { status: 400 },
      );
    }

    const { data: savedGoal, error: errorGuardado } = await supabase
      .rpc("save_manual_nutrition_goal", {
        p_goal_type: metasManuales.goalType,
        p_activity_level: metasManuales.activityLevel,
        p_daily_calorie_target: metasManuales.dailyCalorieTarget,
        p_daily_protein_target_g: metasManuales.dailyProteinTargetG,
        p_daily_carbs_target_g: metasManuales.dailyCarbsTargetG,
        p_daily_fat_target_g: metasManuales.dailyFatTargetG,
      })
      .select(columnasMeta)
      .single();

    if (errorGuardado) {
      console.error("Error RPC manual:", errorGuardado.message);

      return Response.json(
        { error: "No se pudo guardar la meta manual." },
        { status: 500 },
      );
    }

    return Response.json(
      {
        message: "Meta manual guardada correctamente.",
        savedGoal,
      },
      { status: 201 },
    );
  }

  // Guardar o actualizar el registro de peso.
  const guardandoPeso = cuerpo?.action === "save_weight";
  let savedWeight = null;

  if (guardandoPeso) {
    let datosPeso;

    try {
      datosPeso = validateWeightLog(cuerpo!);
    } catch (error) {
      return Response.json(
        {
          error: error instanceof Error
            ? error.message
            : "Registro de peso inválido.",
        },
        { status: 400 },
      );
    }

    const { data, error } = await supabase
      .from("body_weight_logs")
      .upsert(
        {
          user_id: user.id,
          measured_on: datosPeso.measuredOn,
          weight_kg: datosPeso.weightKg,
        },
        {
          onConflict: "user_id,measured_on",
        },
      )
      .select("id, measured_on, weight_kg")
      .single();

    if (error) {
      console.error("Error guardando peso:", error.message);

      return Response.json(
        { error: "No se pudo guardar el peso." },
        { status: 500 },
      );
    }

    savedWeight = data;
  }

  // Consultar el perfil del usuario.
  const { data: profile, error: errorPerfil } = await supabase
    .from("profiles")
    .select("age_years, height_cm, sex_for_formula")
    .eq("user_id", user.id)
    .maybeSingle();

  if (errorPerfil) {
    return Response.json(
      {
        error: "No se pudo consultar el perfil.",
        ...(guardandoPeso ? { weightSaved: true, savedWeight } : {}),
      },
      { status: 500 },
    );
  }

  // Siempre utilizar el último peso por fecha.
  const { data: weight, error: errorPeso } = await supabase
    .from("body_weight_logs")
    .select("weight_kg, measured_on")
    .eq("user_id", user.id)
    .order("measured_on", { ascending: false })
    .limit(1)
    .maybeSingle();

  if (errorPeso) {
    return Response.json(
      {
        error: "No se pudo consultar el último peso.",
        ...(guardandoPeso ? { weightSaved: true, savedWeight } : {}),
      },
      { status: 500 },
    );
  }

  const ageYears = profile?.age_years ?? null;
  const heightCm = profile?.height_cm == null
    ? null
    : Number(profile.height_cm);
  const sexForFormula = profile?.sex_for_formula ?? null;
  const weightKg = weight?.weight_kg == null ? null : Number(weight.weight_kg);

  const missingFields: string[] = [];

  if (ageYears === null) missingFields.push("ageYears");
  if (heightCm === null) missingFields.push("heightCm");
  if (sexForFormula === null) {
    missingFields.push("sexForFormula");
  }
  if (weightKg === null) missingFields.push("weightKg");

  const respuestaBase = {
    profile: profile ? { ageYears, heightCm, sexForFormula } : null,
    currentWeight: weight ? { weightKg, measuredOn: weight.measured_on } : null,
    calculationReadiness: {
      canCalculate: missingFields.length === 0,
      missingFields,
    },
  };

  // Consultar perfil y último peso sin guardar.
  if (cuerpo === null) {
    return Response.json(respuestaBase);
  }

  const action = cuerpo.action;

  if (
    action !== "preview" &&
    action !== "save_automatic" &&
    action !== "save_weight"
  ) {
    return Response.json(
      { error: "Acción no válida." },
      { status: 400 },
    );
  }

  // Consultar la meta nutricional vigente.
  let metaAnterior = null;

  if (action !== "preview") {
    const { data, error } = await supabase
      .from("user_goals")
      .select(columnasMeta)
      .eq("user_id", user.id)
      .order("effective_at", { ascending: false })
      .order("id", { ascending: false })
      .limit(1)
      .maybeSingle();

    if (error) {
      return Response.json(
        {
          error: "No se pudo consultar la meta vigente.",
          ...(guardandoPeso ? { weightSaved: true, savedWeight } : {}),
        },
        { status: 500 },
      );
    }

    metaAnterior = data;
  }

  // Si se guardó un peso y NO existe meta automática,
  // no debemos crear ni modificar metas nutricionales.
  if (
    guardandoPeso &&
    metaAnterior?.nutrition_goal_mode !== "automatic"
  ) {
    return Response.json({
      message: metaAnterior?.nutrition_goal_mode === "manual"
        ? "Peso guardado. La meta manual se mantiene."
        : "Peso guardado. Todavía no hay una meta automática.",
      weightSaved: true,
      savedWeight,
      goalUpdated: false,
      currentGoal: metaAnterior,
    });
  }

  // Al registrar peso se reutilizan los parámetros
  // de la meta automática que ya estaba vigente.
  const activityLevel = guardandoPeso
    ? metaAnterior?.activity_level
    : cuerpo.activityLevel;

  const goalType = guardandoPeso ? metaAnterior?.goal_type : cuerpo.goalType;

  if (
    !isActivityLevel(activityLevel)
  ) {
    return Response.json(
      {
        error: "Nivel de actividad no válido.",
        ...(guardandoPeso ? { weightSaved: true, savedWeight } : {}),
      },
      { status: 400 },
    );
  }

  if (
    !isPhysicalGoal(goalType)
  ) {
    return Response.json(
      {
        error: "Objetivo físico no válido.",
        ...(guardandoPeso ? { weightSaved: true, savedWeight } : {}),
      },
      { status: 400 },
    );
  }

  if (missingFields.length > 0) {
    return Response.json(
      {
        ...respuestaBase,
        error: "Faltan datos para calcular las metas.",
        ...(guardandoPeso ? { weightSaved: true, savedWeight } : {}),
      },
      { status: 422 },
    );
  }

  // Cálculo definitivo con las mismas reglas y redondeos de la vista previa Kotlin.
  let resultadoNutricional;

  try {
    resultadoNutricional = calculateAutomaticNutritionGoals({
      ageYears: ageYears!,
      heightCm: heightCm!,
      sexForFormula: sexForFormula as "male" | "female",
      weightKg: weightKg!,
      activityLevel,
      goalType,
    });
  } catch (error) {
    console.error("Error calculando metas:", error);

    return Response.json(
      {
        error: error instanceof NutritionCalculationError
          ? error.message
          : "No se pudieron calcular las metas.",
        ...(error instanceof NutritionCalculationError
          ? { code: error.code }
          : {}),
        ...(guardandoPeso ? { weightSaved: true, savedWeight } : {}),
      },
      { status: 422 },
    );
  }

  if (action === "preview") {
    return Response.json({
      ...respuestaBase,
      nutritionPreview: {
        nutritionGoalMode: "automatic",
        activityLevel,
        goalType,
        ...resultadoNutricional,
      },
    });
  }

  // Guardar la meta automatica mediante RPC.
  const claveServicio = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");

  if (!claveServicio) {
    console.error("Falta SUPABASE_SERVICE_ROLE_KEY.");

    return Response.json(
      {
        error: "Configuración del servidor incompleta.",
        ...(guardandoPeso ? { weightSaved: true, savedWeight } : {}),
      },
      { status: 500 },
    );
  }

  // No reenviar el JWT del usuario a este cliente.
  const clienteServicio = createClient(urlSupabase, claveServicio, {
    auth: {
      autoRefreshToken: false,
      persistSession: false,
    },
  });

  const { data: savedGoal, error: errorGuardado } = await clienteServicio
    .rpc("save_automatic_nutrition_goal", {
      p_user_id: user.id,
      p_goal_type: goalType,
      p_activity_level: activityLevel,
      p_daily_calorie_target: resultadoNutricional.dailyCalorieTarget,
      p_daily_protein_target_g: resultadoNutricional.dailyProteinTargetG,
      p_daily_carbs_target_g: resultadoNutricional.dailyCarbsTargetG,
      p_daily_fat_target_g: resultadoNutricional.dailyFatTargetG,
      p_calorie_adjustment_pct: resultadoNutricional.calorieAdjustmentPct,
      p_calculation_weight_kg: resultadoNutricional.calculationWeightKg,
      p_estimated_tdee_kcal: resultadoNutricional.estimatedTdeeKcal,
    })
    .select(columnasMeta)
    .single();

  if (errorGuardado) {
    console.error("Error RPC automática:", errorGuardado.message);

    return Response.json(
      {
        error: "No se pudo guardar la meta automática.",
        ...(guardandoPeso ? { weightSaved: true, savedWeight } : {}),
      },
      { status: 500 },
    );
  }

  const alreadyUpToDate = metaAnterior?.id === savedGoal.id;

  if (guardandoPeso) {
    return Response.json({
      message: alreadyUpToDate
        ? "Peso guardado. La meta automática no necesitó cambios."
        : "Peso guardado y meta automática recalculada.",
      weightSaved: true,
      savedWeight,
      goalUpdated: !alreadyUpToDate,
      savedGoal,
    });
  }

  // Conservar la respuesta de save_automatic.
  return Response.json(
    {
      message: alreadyUpToDate
        ? "La meta automática ya está actualizada."
        : "Meta nutricional guardada correctamente.",
      alreadyUpToDate,
      savedGoal,
    },
    { status: alreadyUpToDate ? 200 : 201 },
  );
});
