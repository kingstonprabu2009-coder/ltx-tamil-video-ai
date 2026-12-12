# Self-hosted LTX-2.5 GPU service

This service runs the official Lightricks LTX-2.5 distilled image-to-video pipeline on a Linux NVIDIA GPU host. It is not intended to run on Android.

## Runtime

- Official pipeline: `ltx_pipelines.distilled`
- Mode: image-to-video only (source image conditioned at frame 0)
- Durations: 10 / 15 / 20 seconds at 24 fps
- Frame counts: 241 / 361 / 481; each satisfies `num_frames % 8 == 1`
- Default output size: 768x512; dimensions must be divisible by 32
- Required split components: distilled transformer, Gemma 4 text encoder, video VAE, audio VAE, duration head, spatial upsampler
- Low-VRAM flags: `fp8-cast` quantization and CPU offload
- One active generation at a time; job state is in-memory and result files are temporary unless persistent storage is mounted

## GPU host requirements

Official model guidance: Python >=3.12, CUDA >=12.7, PyTorch ~=2.7 recommended. The full bf16 model is large; actual VRAM and speed depend on settings. Plan for a high-memory NVIDIA GPU and sufficient host RAM/storage. This repository does not provision a GPU or start paid compute.

## Setup

1. Provision a Linux NVIDIA GPU host only after reviewing its price and receiving explicit approval.
2. Install a compatible NVIDIA driver, Docker, and NVIDIA Container Toolkit.
3. Sign in to Hugging Face and accept the LTX-2.x Community License/model access terms. The model is gated; do not try to bypass access.
4. Build the container:

   ```bash
   docker build -t ltx-tamil-gpu -f gpu-service/Dockerfile gpu-service
   ```

5. Download weights on the GPU host. Supply `HF_TOKEN` only as a host-side secret:

   ```bash
   docker run --rm --gpus all -e HF_TOKEN \
     -v /models/ltx-2.5:/models/ltx-2.5 \
     ltx-tamil-gpu bash /app/scripts/download_models.sh
   ```

6. Run with a long random `GPU_SERVICE_TOKEN`, persistent model storage, and private Worker-to-GPU networking. Do not expose the GPU service publicly:

   ```bash
   docker run -d --name ltx-gpu --restart unless-stopped --gpus all \
     -p 127.0.0.1:8000:8000 -e GPU_SERVICE_TOKEN \
     -v /models/ltx-2.5:/models/ltx-2.5:ro \
     -v /data/ltx-jobs:/data/jobs ltx-tamil-gpu
   ```

## Environment

- `GPU_SERVICE_TOKEN`: required internal Worker-to-GPU secret
- `LTX_MODEL_ROOT`: defaults to `/models/ltx-2.5`
- `LTX_REPO_DIR`: defaults to `/opt/LTX-2`
- `LTX_JOBS_ROOT`: defaults to `/data/jobs`
- `LTX_OUTPUT_WIDTH` / `LTX_OUTPUT_HEIGHT`: defaults to 768 / 512
- `LTX_QUANTIZATION`: defaults to `fp8-cast`
- `LTX_OFFLOAD`: defaults to `cpu`
- `LTX_JOB_TIMEOUT_SECONDS`: defaults to 3600

## API

- `GET /health`: model component presence and CUDA readiness
- `POST /internal/jobs`: authenticated multipart image-to-video job
- `GET /internal/jobs/{job_id}`: authenticated job status
- `GET /internal/jobs/{job_id}/result`: authenticated MP4 response

The service fails closed with `ltx_runtime_not_ready` until the official repository, all required weights, and CUDA are present.

## Current limitations

This is a first runtime integration, not a production deployment. Job state is in-memory, service restart loses job metadata, and progress is queued/running/succeeded/failed rather than model-step progress. Real generation must be tested on a compatible GPU before claiming the app works end-to-end.
