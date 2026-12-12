# LTX Tamil Video AI

Standalone image-to-video app using an LTX-family model on an external GPU host.

## Product rules
- Image-to-video only. No text-to-video.
- LTX is the only video-generation model family.
- Android is the client; inference runs on an external GPU host.
- Cloudflare Worker handles authentication, validation, job routing and status.
- No Cloudflare R2 dependency. Completed video is returned directly to the client.
- Tamil speech and lip-sync quality are test gates, not assumed capabilities.
- Never commit API tokens, Cloudflare credentials, GPU credentials, model weights or private images.

## Architecture
Android app -> Cloudflare Worker -> private GPU inference service (LTX) -> direct MP4 delivery.

Long jobs return a job ID. The app polls status and fetches the result when complete. Temporary output is retained only as long as delivery requires; no R2 storage.

## Milestones
1. Contract and CI baseline.
2. Worker authentication and validation.
3. GPU service adapter and LTX runtime.
4. Android image upload and progress UI.
5. Direct video delivery and clip joining.
6. Visual quality, continuity, Tamil audio and lip-sync evaluation.
7. End-to-end deployment tests.
