# Cloudflare Worker API

Authenticated public API. Validates image uploads and forwards them to the private GPU service. It does not run inference and does not use R2.

Secrets: API_TOKEN (Android bearer token) and GPU_SERVICE_TOKEN (private Worker-to-GPU token). Set both with Wrangler secrets. Set GPU_SERVICE_URL in wrangler.toml to the deployed private GPU API origin. Never put credentials in Android source or this repository.

Routes:
- GET /health
- POST /v1/video/jobs (multipart: image, motion_prompt, duration_seconds)
- GET /v1/video/jobs/{job_id}
- GET /v1/video/jobs/{job_id}/result

The GPU service currently returns ltx_runtime_not_configured until the real LTX runtime is integrated and verified.
