# Architecture

## Components
- Android client: image picker, motion prompt, duration, progress, preview and save.
- Cloudflare Worker: authentication, validation, quotas, job IDs, routing and status proxy.
- GPU service: private authenticated API, LTX model lifecycle, inference, output validation and temporary result delivery.
- CI: static and contract checks; no GPU spend in normal CI.

## Trust boundaries
Worker-to-GPU uses a server-side secret. Android never receives the GPU credential. Store secrets only in Cloudflare/GPU host secret managers. Never put secrets in Git or APK resources.

## Failure handling
- Reject unauthenticated or malformed requests.
- Distinguish capacity errors from model errors.
- Use idempotency keys for safe retries.
- Make timeout and cancellation explicit.
- Logs use job IDs, timings and safe error codes; avoid image contents, private prompts and secrets.
