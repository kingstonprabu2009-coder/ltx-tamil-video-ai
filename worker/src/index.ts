export interface Env { API_TOKEN: string; GPU_SERVICE_URL: string; GPU_SERVICE_TOKEN: string; }

const MAX_IMAGE_BYTES = 15 * 1024 * 1024;
const ALLOWED_TYPES = new Set(["image/jpeg", "image/png", "image/webp"]);
const ALLOWED_DURATIONS = new Set(["10", "15", "20"]);

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), { status, headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" } });
}
function authorized(request: Request, env: Env): boolean {
  const header = request.headers.get("authorization") ?? "";
  const supplied = header.startsWith("Bearer ") ? header.slice(7) : "";
  return Boolean(env.API_TOKEN) && supplied.length === env.API_TOKEN.length && supplied === env.API_TOKEN;
}
function serviceUrl(env: Env, path: string): string { return new URL(path, env.GPU_SERVICE_URL).toString(); }
async function proxy(env: Env, path: string): Promise<Response> {
  const upstream = await fetch(serviceUrl(env, path), { method: "GET", headers: { "x-internal-token": env.GPU_SERVICE_TOKEN }, redirect: "manual" });
  const headers = new Headers(upstream.headers);
  headers.set("cache-control", "no-store");
  return new Response(upstream.body, { status: upstream.status, headers });
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    if (request.method === "GET" && url.pathname === "/health") return json({ ok: true, service: "ltx-video-api" });
    if (!authorized(request, env)) return json({ error: "unauthorized" }, 401);
    if (!env.GPU_SERVICE_URL || !env.GPU_SERVICE_TOKEN) return json({ error: "gpu_service_not_configured" }, 503);

    if (request.method === "POST" && url.pathname === "/v1/video/jobs") {
      let form: FormData;
      try { form = await request.formData(); } catch { return json({ error: "invalid_multipart_form" }, 400); }
      const image = form.get("image");
      const prompt = form.get("motion_prompt");
      const duration = String(form.get("duration_seconds") ?? "");
      if (!(image instanceof File)) return json({ error: "image_required" }, 400);
      if (!ALLOWED_TYPES.has(image.type)) return json({ error: "unsupported_image_type" }, 415);
      if (image.size < 1 || image.size > MAX_IMAGE_BYTES) return json({ error: "image_size_out_of_range", max_bytes: MAX_IMAGE_BYTES }, 413);
      if (typeof prompt !== "string" || !prompt.trim() || prompt.length > 2000) return json({ error: "invalid_motion_prompt" }, 400);
      if (!ALLOWED_DURATIONS.has(duration)) return json({ error: "invalid_duration_seconds", allowed: [10, 15, 20] }, 400);
      const forwarded = new FormData();
      forwarded.set("image", image, image.name || "input-image");
      forwarded.set("motion_prompt", prompt.trim());
      forwarded.set("duration_seconds", duration);
      const upstream = await fetch(serviceUrl(env, "/internal/jobs"), { method: "POST", headers: { "x-internal-token": env.GPU_SERVICE_TOKEN }, body: forwarded });
      return new Response(upstream.body, { status: upstream.status, headers: { "content-type": upstream.headers.get("content-type") ?? "application/json", "cache-control": "no-store" } });
    }

    const statusMatch = url.pathname.match(/^\/v1\/video\/jobs\/([A-Za-z0-9_-]+)$/);
    if (request.method === "GET" && statusMatch) return proxy(env, "/internal/jobs/" + statusMatch[1]);
    const resultMatch = url.pathname.match(/^\/v1\/video\/jobs\/([A-Za-z0-9_-]+)\/result$/);
    if (request.method === "GET" && resultMatch) return proxy(env, "/internal/jobs/" + resultMatch[1] + "/result");
    return json({ error: "not_found" }, 404);
  },
};
