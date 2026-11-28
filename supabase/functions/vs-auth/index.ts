// Standalone VistaStream QR and email-link preflight.
// Deploy with verify_jwt=false: create/redeem are device-secret authenticated;
// every account action independently verifies the Supabase access token.
import { createClient } from "npm:@supabase/supabase-js@2.84.0";
const admin = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!,
  { auth: { persistSession: false, autoRefreshToken: false } });
const response = (value: unknown, status = 200) => new Response(JSON.stringify(value), {
  status, headers: { "Content-Type": "application/json", "Cache-Control": "no-store" }
});
const fail = (message: string, status = 400) => response({ error: message }, status);
const random = (count: number) => crypto.getRandomValues(new Uint8Array(count));
const b64url = (bytes: Uint8Array) => btoa(String.fromCharCode(...bytes)).replace(/\+/g, "-").replace(/\//g, "_").replace(/=/g, "");
async function hash(value: string) {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return [...new Uint8Array(digest)].map(x => x.toString(16).padStart(2, "0")).join("");
}
const uuid = (value: unknown): value is string => typeof value === "string" &&
  /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(value);
function code() {
  // Rejection sampling avoids modulo bias.
  let value = "";
  while (value.length < 6) for (const byte of random(8)) {
    if (byte < 250 && value.length < 6) value += String(byte % 10);
  }
  return value;
}
async function signedUser(req: Request) {
  const jwt = req.headers.get("authorization")?.match(/^Bearer (.+)$/i)?.[1];
  if (!jwt) return null;
  const { data, error } = await admin.auth.getUser(jwt);
  return error ? null : data.user;
}
async function limited(req: Request, action: string, identity = "") {
  const ip = req.headers.get("cf-connecting-ip") ?? req.headers.get("x-real-ip") ??
    req.headers.get("x-forwarded-for")?.split(",")[0] ?? "unknown";
  const buckets: Array<[string, number]> = [[`vs:ip:${ip}:${action}`, action === "pair_create" ? 10 : 80]];
  if (identity) buckets.push([`vs:id:${identity}:${action}`, action === "pair_redeem" ? 40 : 12]);
  for (const [key, max] of buckets) {
    const { data, error } = await admin.rpc("vid_limit_attempt", { p_key: await hash(key), p_max: max });
    if (error || data !== true) return false;
  }
  return true;
}
Deno.serve(async (req) => {
  if (req.method !== "POST") return fail("Método inválido", 405);
  let body: Record<string, unknown>;
  try {
    const raw = await req.text();
    if (raw.length > 4096) return fail("Pedido demasiado grande", 413);
    body = JSON.parse(raw);
    if (!body || typeof body !== "object" || Array.isArray(body)) throw Error();
  } catch { return fail("Pedido inválido"); }
  const action = body.action;
  try {
    if (action === "pair_create") {
      if (!(await limited(req, action))) return fail("Demasiadas tentativas", 429);
      const id = crypto.randomUUID();
      const pollSecret = b64url(random(32));
      const verificationCode = code();
      const { error } = await admin.from("vs_device_pairings").insert({
        id, poll_secret_hash: await hash(pollSecret), verification_code: verificationCode
      });
      if (error) throw error;
      // Purge expired pairings only; no account/library data is touched.
      await admin.from("vs_device_pairings").delete().lt("expires_at", new Date().toISOString());
      return response({ request_id: id, poll_secret: pollSecret, verification_code: verificationCode,
        qr_uri: `vistastream://pair?request=${id}`, expires_in: 120 });
    }
    if (action === "pair_redeem") {
      if (!uuid(body.request_id) || typeof body.poll_secret !== "string" ||
          !/^[A-Za-z0-9_-]{43}$/.test(body.poll_secret)) return fail("Pedido inválido");
      if (!(await limited(req, action, body.request_id))) return fail("Demasiadas tentativas", 429);
      const digest = await hash(body.poll_secret);
      const now = new Date().toISOString();
      const { data: pair, error: readError } = await admin.from("vs_device_pairings")
        .select("status").eq("id", body.request_id).eq("poll_secret_hash", digest)
        .gt("expires_at", now).maybeSingle();
      if (readError) throw readError;
      if (!pair) return fail("QR expirado ou inválido", 410);
      if (pair.status === "pending") return response({ status: "pending" });
      if (pair.status !== "approved") return fail("QR já utilizado", 410);
      // A conditional UPDATE is the atomic one-use claim.
      const { data: claimed, error } = await admin.from("vs_device_pairings")
        .update({ status: "redeemed" }).eq("id", body.request_id)
        .eq("poll_secret_hash", digest).eq("status", "approved").gt("expires_at", now)
        .select("approved_user").maybeSingle();
      if (error) throw error;
      if (!claimed?.approved_user) return fail("QR já utilizado", 409);
      const result = await admin.auth.admin.getUserById(claimed.approved_user);
      const user = result.data.user;
      if (result.error || !user?.email || !user.email_confirmed_at) return fail("Confirma primeiro o e-mail da conta", 403);
      const link = await admin.auth.admin.generateLink({ type: "magiclink", email: user.email });
      if (link.error || link.data.user?.id !== user.id || !link.data.properties?.hashed_token)
        return fail("Não foi possível criar a sessão. Gera outro QR.", 503);
      return response({ status: "approved", token_hash: link.data.properties.hashed_token, type: "magiclink" });
    }

    const user = await signedUser(req);
    if (!user) return fail("Inicia sessão no VistaStream", 401);
    if (typeof action !== "string" || !(await limited(req, action, user.id)))
      return fail("Demasiadas tentativas", 429);

    if (action === "email_available") {
      const email = String(body.email ?? "").trim().toLowerCase();
      if (email.length > 254 || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) return fail("E-mail inválido");
      const { data, error } = await admin.from("vs_reserved_emails").select("email_hash")
        .eq("email_hash", await hash(email)).maybeSingle();
      if (error) throw error;
      if (data) return fail("Este e-mail já foi usado ou vinculado a uma conta.", 409);
      return response({ available: true });
    }
    if (action === "connected") {
      const { error } = await admin.from("vs_user_data")
        .update({ connected_at: new Date().toISOString() }).eq("user_id", user.id);
      if (error) throw error;
      return response({ connected: true });
    }
    if (action === "pair_details") {
      if (!uuid(body.request_id)) return fail("QR inválido");
      const { data, error } = await admin.from("vs_device_pairings").select("verification_code,expires_at")
        .eq("id", body.request_id).eq("status", "pending").gt("expires_at", new Date().toISOString()).maybeSingle();
      if (error) throw error;
      if (!data) return fail("QR expirado ou inválido", 410);
      return response({ verification_code: data.verification_code, expires_at: data.expires_at });
    }
    if (action === "pair_approve") {
      if (!user.email_confirmed_at) return fail("Confirma primeiro o e-mail da conta", 403);
      if (!uuid(body.request_id) || typeof body.verification_code !== "string" ||
          !/^[0-9]{6}$/.test(body.verification_code)) return fail("QR inválido");
      const { data, error } = await admin.from("vs_device_pairings")
        .update({ approved_user: user.id, status: "approved" })
        .eq("id", body.request_id).eq("verification_code", body.verification_code)
        .eq("status", "pending").gt("expires_at", new Date().toISOString()).select("id").maybeSingle();
      if (error) throw error;
      if (!data) return fail("QR expirado, incorreto ou já autorizado", 409);
      return response({ approved: true });
    }
    return fail("Ação desconhecida");
  } catch (error) {
    console.error("vs-auth failure", action, error instanceof Error ? error.name : "error");
    return fail("Serviço temporariamente indisponível", 503);
  }
});
