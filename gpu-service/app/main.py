import asyncio
import hmac
import os
import shutil
import tempfile
import uuid
from pathlib import Path

from fastapi import FastAPI, File, Form, Header, HTTPException, UploadFile
from fastapi.responses import FileResponse

from app.runtime import readiness, run_pipeline

app = FastAPI(title="LTX GPU Service", version="0.2.0")
MAX_IMAGE_BYTES = 15 * 1024 * 1024
ALLOWED_TYPES = {"image/jpeg", "image/png", "image/webp"}
ALLOWED_DURATIONS = {10, 15, 20}
JOBS_ROOT = Path(os.getenv("LTX_JOBS_ROOT", "/tmp/ltx-jobs"))
JOBS: dict[str, dict] = {}
JOB_LOCK = asyncio.Semaphore(1)


def require_internal_token(value: str | None) -> None:
    expected = os.environ.get("GPU_SERVICE_TOKEN", "")
    if not expected or value is None or not hmac.compare_digest(value, expected):
        raise HTTPException(status_code=401, detail={"error": "unauthorized"})


@app.get("/health")
def health():
    state = readiness()
    return {"ok": True, "service": "ltx-gpu-service", "runtime": "ready" if state["configured"] else "not_ready", **state}


async def execute_job(job_id: str, image_path: Path, output_path: Path, prompt: str, seconds: int):
    job = JOBS[job_id]
    try:
        job["status"] = "running"
        job["progress"] = 1
        async with JOB_LOCK:
            await run_pipeline(image_path, output_path, prompt, seconds)
        job["status"] = "succeeded"
        job["progress"] = 100
        job["result_path"] = str(output_path)
    except Exception as error:
        job["status"] = "failed"
        job["progress"] = 0
        if isinstance(error, HTTPException):
            detail = error.detail if isinstance(error.detail, dict) else {}
            job["error_code"] = detail.get("error", "ltx_runtime_not_ready")
        else:
            job["error_code"] = str(error) if str(error).startswith("ltx_") else "ltx_generation_failed"
    finally:
        image_path.unlink(missing_ok=True)


@app.post("/internal/jobs", status_code=202)
async def create_job(
    image: UploadFile = File(...),
    motion_prompt: str = Form(...),
    duration_seconds: int = Form(...),
    x_internal_token: str | None = Header(default=None),
):
    require_internal_token(x_internal_token)
    state = readiness()
    if not state["configured"]:
        raise HTTPException(status_code=503, detail={"error": "ltx_runtime_not_ready", **state})
    if image.content_type not in ALLOWED_TYPES:
        raise HTTPException(status_code=415, detail={"error": "unsupported_image_type"})
    if duration_seconds not in ALLOWED_DURATIONS:
        raise HTTPException(status_code=400, detail={"error": "invalid_duration_seconds"})
    prompt = motion_prompt.strip()
    if not prompt or len(prompt) > 2000:
        raise HTTPException(status_code=400, detail={"error": "invalid_motion_prompt"})

    data = await image.read(MAX_IMAGE_BYTES + 1)
    if not data or len(data) > MAX_IMAGE_BYTES:
        raise HTTPException(status_code=413, detail={"error": "image_size_out_of_range"})

    job_id = uuid.uuid4().hex
    job_dir = JOBS_ROOT / job_id
    job_dir.mkdir(parents=True, exist_ok=False)
    suffix = {"image/jpeg": ".jpg", "image/png": ".png", "image/webp": ".webp"}[image.content_type]
    image_path = job_dir / f"input{suffix}"
    output_path = job_dir / "result.mp4"
    image_path.write_bytes(data)
    JOBS[job_id] = {"job_id": job_id, "status": "queued", "progress": 0, "result_path": None, "error_code": None}
    asyncio.create_task(execute_job(job_id, image_path, output_path, prompt, duration_seconds))
    return {"job_id": job_id, "status": "queued"}


@app.get("/internal/jobs/{job_id}")
def get_job(job_id: str, x_internal_token: str | None = Header(default=None)):
    require_internal_token(x_internal_token)
    job = JOBS.get(job_id)
    if not job:
        raise HTTPException(status_code=404, detail={"error": "job_not_found"})
    return {key: value for key, value in job.items() if key != "result_path"}


@app.get("/internal/jobs/{job_id}/result")
def get_result(job_id: str, x_internal_token: str | None = Header(default=None)):
    require_internal_token(x_internal_token)
    job = JOBS.get(job_id)
    if not job:
        raise HTTPException(status_code=404, detail={"error": "job_not_found"})
    if job["status"] != "succeeded" or not job["result_path"]:
        raise HTTPException(status_code=409, detail={"error": "job_not_complete"})
    path = Path(job["result_path"])
    if not path.is_file():
        raise HTTPException(status_code=410, detail={"error": "result_expired"})
    return FileResponse(path, media_type="video/mp4", filename=f"ltx-{job_id}.mp4")
