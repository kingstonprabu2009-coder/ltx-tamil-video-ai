# Workflow Definition v1

## User flow
1. Select one image.
2. Validate image type and dimensions in the app and again on the Worker.
3. Enter a motion description and select 10, 15 or 20 seconds.
4. App submits image and settings to the Worker.
5. Worker authenticates, applies quotas, creates a job ID and forwards a signed request to GPU.
6. GPU service runs the configured LTX model.
7. App polls job status.
8. Completed MP4 is returned directly; no R2 upload.
9. Later milestone: optionally join selected generated clips into a longer video.
10. App previews and saves the result.

## API
- POST /v1/video/jobs — create image-to-video job.
- GET /v1/video/jobs/{job_id} — status.
- GET /v1/video/jobs/{job_id}/result — completed MP4.
- POST /v1/video/compose — future clip-join endpoint.

## Job states
queued -> validating -> running -> packaging -> succeeded
Any non-terminal state may become failed. Errors expose safe codes and correlation IDs, never stack traces or credentials.

## Validation gates
- Image MIME type, decoded dimensions and size.
- Prompt length and supported duration.
- Authentication, per-user quota and idempotency.
- GPU readiness and model availability.
- Output container, codec and duration checks.
- Tamil speech intelligibility and lip-sync measured separately; don't claim accurate Tamil until tested.

## Cost and storage
- No always-on GPU by default.
- Queue limits, quotas, timeouts and cancellation.
- No persistent R2 storage.
- Temporary outputs expire after delivery window.
