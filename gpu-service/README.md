# Self-hosted LTX GPU service

This service runs the official Lightricks LTX-2.5 distilled image-to-video pipeline on a Linux NVIDIA GPU host. It is not intended to run on Android.

## Runtime

- Official pipeline: `ltx_pipelines.distilled`
- Mode: image-to-video only (source image is conditioned at frame 0)
- Durations: 10 / 15 / 20 seconds at the pipeline's 24 fps default
- Frame counts: 241 / 361 / 481 (all satisfy the LTX causal frame-grid constraint)
- Default output size: 768x512; width and height must be divisible by 32
- Default memory options: `fp8-cast` quantization and CPU offload; tune only after a real GPU smoke test
- One active generation at a time; jobs are held in process memory and results are temporary

## GPU host requirements

Official LTX-2.5 documentation lists 32GB+ NVIDIA VRAM, 32GB system RAM, 100GB free storage, CUDA 12.7+, and Python 3.12+. A100 80GB / H100 is the recommended configuration. Actual fit and speed depend on settings. This project does not provision a GPU or start paid compute.

## Setup

1. Provision a Linux NVIDIA GPU host only after checking its price and obtaining explicit approval.
2. Make sure the host has a compatible NVIDIA driver and Docker with NVIDIA Container Toolkit.
3. Accept the LTX-2.5 model terms on Hugging Face using the account that will own the model access.
4. Build the container:

   ```bash
   docker build -t ltx-tamil-gpu -f gpu-service/Dockerfile gpu-service
   ```

5. Download model weights on the GPU host. Pass `HF_TOKEN` as a host-side secret; never commit it. The official quick-start pack is about 66 GiB:

   ```bash
   docker run --rm --gpus all -e HF_TOKEN \
     -v /models/ltx-2.5:/models/ltx-2.5 \
     ltx-tamil-gpu bash -lc 'uv run --project /opt/LTX-2 /app/scripts/download_models.sh'
   ```

6. Run the service with a long random `GPU_SERVICE_TOKEN`, persistent model storage, persistent job storage, and a private network path from the Cloudflare Worker. Do not expose the GPU service directly to the public internet:

   ```bash
   docker run -d --name ltx-gpu --restart unless-stopped --gpus all \
     -p 127.0.0.1:8000:8000 \
     -e GPU_SERVICE_TOKEN \
     -v /models/ltx-2.5:/models/ltx-2.5:ro \
     -v /data/ltx-jobs:/data/jobs \
     ltx-tamil-gpu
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

- `GET /health`: readiness, required model component presence, and CUDA status
- `POST /internal/jobs`: authenticated multipart image-to-video job
- `GET /internal/jobs/{job_id}`: authenticated job status
- `GET /internal/jobs/{job_id}/result`: authenticated MP4 response

The service fails closed with `ltx_runtime_not_ready` until the official repository, all required weights, and CUDA are present. It does not fabricate job IDs or output videos.

## Current limitations

This is the first runtime integration pass, not a production deployment. Job state is in-memory (a service restart loses active job metadata), result retention/cleanup needs a production policy, and progress is queued/running/succeeded/failed rather than true model-step progress. End-to-end generation must be verified on a real compatible GPU before calling the app functional.
