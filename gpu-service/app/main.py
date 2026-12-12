import hmac
import os
from typing import Annotated

from fastapi import FastAPI, File, Form, Header, HTTPException, UploadFile

app = FastAPI(title="LTX GPU Service", version="0.1.0")
MAX_IMAGE_BYTES = 15 * 1024 * 1024
ALLOWED_TYPES = {"image/jpeg", "image/png", "image/webp"}
ALLOWED_DURATIONS = {10, 15, 20}


def require_internal_token(value: str | None) -> None:
    expected = os.environ.get("GPU_SERVICE_TOKEN", "")
    if not expected or value is None or not hmac.compare_digest(value, expected):
        raise HTTPException(status_code=401, detail={"error": "unauthorized"})


@app.get("/health")
def health():
    return {"ok": True, "service": "ltx-gpu-service", "runtime": "not_configured"}


@app.post("/internal/jobs")
async def create_job(
    image: Annotated[UploadFile, File()],
    motion_prompt: Annotated[str, Form()],
    duration_seconds: Annotated[int, Form()],
    x_internal_token: Annotated[str | None, Header()] = None,
):
    require_internal_token(x_internal_token)
    if image.content_type not in ALLOWED_TYPES:
        raise HTTPException(status_code=415, detail={"error": "unsupported_image_type"})
    if duration_seconds not in ALLOWED_DURATIONS:
        raise HTTPException(status_code=400, detail={"error": "invalid_duration_seconds"})
    if not motion_prompt.strip() or len(motion_prompt) > 2000:
        raise HTTPException(status_code=400, detail={"error": "invalid_motion_prompt"})
    data = await image.read(MAX_IMAGE_BYTES + 1)
    if not data or len(data) > MAX_IMAGE_BYTES:
        raise HTTPException(status_code=413, detail={"error": "image_size_out_of_range"})

    # Fail closed until the real LTX runtime and GPU contract are verified.
    # Never return fake job IDs or fabricated video output.
    raise HTTPException(status_code=503, detail={
        "error": "ltx_runtime_not_configured",
        "message": "Connect and verify the LTX runtime before accepting jobs.",
    })


@app.get("/internal/jobs/{job_id}")
def get_job(job_id: str, x_internal_token: Annotated[str | None, Header()] = None):
    require_internal_token(x_internal_token)
    raise HTTPException(status_code=404, detail={"error": "job_not_found"})


@app.get("/internal/jobs/{job_id}/result")
def get_result(job_id: str, x_internal_token: Annotated[str | None, Header()] = None):
    require_internal_token(x_internal_token)
    raise HTTPException(status_code=404, detail={"error": "job_not_found"})
