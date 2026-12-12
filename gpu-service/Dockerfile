FROM nvidia/cuda:12.8.1-cudnn-devel-ubuntu24.04

ENV DEBIAN_FRONTEND=noninteractive \
    UV_LINK_MODE=copy \
    PYTHONUNBUFFERED=1 \
    LTX_REPO_DIR=/opt/LTX-2 \
    LTX_MODEL_ROOT=/models/ltx-2.5 \
    LTX_JOBS_ROOT=/data/jobs \
    PYTHONPATH=/app

RUN apt-get update && apt-get install -y --no-install-recommends \
    python3.12 python3.12-venv python3-pip git curl ca-certificates ffmpeg \
    libgl1 libglib2.0-0 build-essential && \
    rm -rf /var/lib/apt/lists/*

RUN curl -LsSf https://astral.sh/uv/install.sh | sh
ENV PATH="/root/.local/bin:${PATH}"

ARG LTX_GIT_REF=c3a7efb18256cba2d76cc32f5b47811d7c9ad642
RUN git clone https://github.com/Lightricks/LTX-2.git /opt/LTX-2 && \
    cd /opt/LTX-2 && git checkout "${LTX_GIT_REF}"
WORKDIR /opt/LTX-2
RUN uv sync --extra natten && \
    uv pip install --python /opt/LTX-2/.venv/bin/python huggingface_hub

WORKDIR /app
COPY requirements.txt /app/requirements.txt
RUN uv pip install --python /opt/LTX-2/.venv/bin/python -r /app/requirements.txt
COPY app /app/app
COPY scripts /app/scripts
RUN chmod +x /app/scripts/download_models.sh

EXPOSE 8000
CMD ["/opt/LTX-2/.venv/bin/uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
