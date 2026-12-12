# Private GPU service

FastAPI boundary for the LTX inference host. This service is not intended to run on the Android phone.

It validates uploads and protects internal routes with GPU_SERVICE_TOKEN. Job creation intentionally returns 503 ltx_runtime_not_configured. This is safer than returning fake job IDs or fabricated video output.

Next integration gate: verify the official LTX runtime, GPU/CUDA/PyTorch compatibility, model access and licensing, image-to-video invocation, output encoding, and temporary-file lifecycle. Then implement a bounded job queue and direct MP4 streaming. Do not add another video model or a text-to-video route.
