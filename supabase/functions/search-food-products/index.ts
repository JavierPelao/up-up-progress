import { createSearchHandler } from "./search.ts";

const supabaseUrl = Deno.env.get("SUPABASE_URL");
const publicKey = Deno.env.get("SUPABASE_ANON_KEY");
const handler = createSearchHandler({
  authorize: async (authorization) => {
    if (!supabaseUrl || !publicKey) throw new Error("Missing server configuration");
    const response = await fetch(supabaseUrl + "/auth/v1/user", {
      headers: { Authorization: authorization, apikey: publicKey },
      signal: AbortSignal.timeout(3_000),
    });
    if (response.status === 401 || response.status === 403) return false;
    if (!response.ok) throw new Error("Authentication unavailable");
    const user = await response.json();
    return typeof user.id === "string";
  },
});
Deno.serve(handler);
