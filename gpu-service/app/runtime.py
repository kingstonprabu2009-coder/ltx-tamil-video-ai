import asyncio
import os
from pathlib import Path

from fastapi import HTTPException

MODEL_ROOT = Path(os.getenv("LTX_MODEL_ROOT", "/models/ltx-2.5"))
REPO_DIR = Path(os.getenv("LTX_REPO_DIR", "/opt/LTX-2"))
FILES = {
    "transformer": MODEL_ROOT / "diffusion_models/ltx-2.5-22b-distilled-transformer-bf16.safetensors",
    "text_encoder": MODEL_ROOT / "text_encoders/gemma4-12b-with-proj-ltx-2.5-bf16.safetensors",
    "video_vae": MODEL_ROOT / "vae/ltx-2.5-video-vae-bf16.safetensors",
    "audio_vae": MODEL_ROOT / "vae/ltx-2.5-audio-vae-bf16.safetensors",
    "duration_head": MODEL_ROOT / "model_patches/ltx-2.5-duration-head-bf16.safetensors",
    "spatial_upsampler": MODEL_ROOT / "latent_upscale_models/ltx-2.5-latent-spatial-upscaler-x2-bf16-1.0.safetensors",
}


def readiness() -> dict:
    missing = [name for name, path in FILES.items() if not path.is_file()]
    repo_ready = (REPO_DIR / "pyproject.toml").is_file()
    cuda_ready = False
    try:
        import torch
        cuda_ready = bool(torch.cuda.is_available())
    except Exception:
        pass
    return {
        "configured": not missing and repo_ready and cuda_ready,
        "missing_model_components": missing,
        "ltx_repository_ready": repo_ready,
        "cuda_available": cuda_ready,
    }


def build_command(image_path: Path, output_path: Path, prompt: str, duration_seconds: int) -> list[str]:
    if duration_seconds not in {10, 15, 20}:
        raise ValueError("duration_seconds must be 10, 15, or 20")
    width = int(os.getenv("LTX_OUTPUT_WIDTH", "768"))
    height = int(os.getenv("LTX_OUTPUT_HEIGHT", "512"))
    if width % 32 or height % 32:
        raise ValueError("LTX_OUTPUT_WIDTH and LTX_OUTPUT_HEIGHT must be divisible by 32")
    frames = duration_seconds * 24 + 1
    if frames % 8 != 1:
        raise ValueError("LTX frame count must satisfy frames % 8 == 1")
    cmd = [
        "uv", "run", "python", "-m", "ltx_pipelines.distilled",
        "--transformer-path", str(FILES["transformer"]),
        "--text-encoder-path", str(FILES["text_encoder"]),
        "--video-vae-path", str(FILES["video_vae"]),
        "--audio-vae-path", str(FILES["audio_vae"]),
        "--duration-head-path", str(FILES["duration_head"]),
        "--spatial-upsampler-path", str(FILES["spatial_upsampler"]),
        "--image", str(image_path), "0", "1.0",
        "--num-frames", str(frames),
        "--width", str(width),
        "--height", str(height),
        "--prompt", prompt,
        "--output-path", str(output_path),
    ]
    quantization = os.getenv("LTX_QUANTIZATION", "fp8-cast").strip()
    if quantization:
        cmd.extend(["--quantization", quantization])
    offload = os.getenv("LTX_OFFLOAD", "cpu").strip()
    if offload:
        cmd.extend(["--offload", offload])
    return cmd


async def run_pipeline(image_path: Path, output_path: Path, prompt: str, duration_seconds: int) -> None:
    state = readiness()
    if not state["configured"]:
        raise HTTPException(status_code=503, detail={"error": "ltx_runtime_not_ready", **state})
    cmd = build_command(image_path, output_path, prompt, duration_seconds)
    timeout = int(os.getenv("LTX_JOB_TIMEOUT_SECONDS", "3600"))
    process = await asyncio.create_subprocess_exec(
        *cmd,
        cwd=str(REPO_DIR),
        stdout=asyncio.subprocess.DEVNULL,
        stderr=asyncio.subprocess.PIPE,
    )
    try:
        _, stderr = await asyncio.wait_for(process.communicate(), timeout=timeout)
    except asyncio.TimeoutError:
        process.kill()
        await process.wait()
        raise RuntimeError("ltx_generation_timeout") from None
    if process.returncode != 0:
        log_path = output_path.with_suffix(".log")
        log_path.write_bytes((stderr or b"")[-12000:])
        raise RuntimeError("ltx_generation_failed")
    if not output_path.is_file() or output_path.stat().st_size < 1024:
        raise RuntimeError("ltx_output_missing_or_empty")
