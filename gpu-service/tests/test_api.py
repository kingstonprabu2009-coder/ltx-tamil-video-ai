from fastapi.testclient import TestClient

from app.main import app
from app.runtime import build_command

client = TestClient(app)


def test_health_reports_runtime_readiness():
    response = client.get("/health")
    assert response.status_code == 200
    assert response.json()["runtime"] in {"ready", "not_ready"}
    assert "cuda_available" in response.json()


def test_internal_route_requires_token():
    assert client.get("/internal/jobs/example").status_code == 401


def test_internal_route_rejects_wrong_token(monkeypatch):
    monkeypatch.setenv("GPU_SERVICE_TOKEN", "expected-secret-for-test")
    response = client.get("/internal/jobs/example", headers={"x-internal-token": "wrong-secret"})
    assert response.status_code == 401


def test_create_job_fails_closed_when_runtime_is_not_ready(monkeypatch):
    monkeypatch.setenv("GPU_SERVICE_TOKEN", "expected-secret-for-test")
    response = client.post(
        "/internal/jobs",
        headers={"x-internal-token": "expected-secret-for-test"},
        data={"motion_prompt": "A slow cinematic camera move", "duration_seconds": "10"},
        files={"image": ("input.jpg", b"fake-image", "image/jpeg")},
    )
    assert response.status_code == 503
    assert response.json()["detail"]["error"] == "ltx_runtime_not_ready"


def test_build_command_uses_official_image_to_video_components(monkeypatch, tmp_path):
    monkeypatch.setenv("LTX_OUTPUT_WIDTH", "768")
    monkeypatch.setenv("LTX_OUTPUT_HEIGHT", "512")
    monkeypatch.setenv("LTX_QUANTIZATION", "fp8-cast")
    monkeypatch.setenv("LTX_OFFLOAD", "cpu")
    command = build_command(tmp_path / "source.png", tmp_path / "result.mp4", "Camera slowly moves forward", 10)
    assert "--image" in command
    assert str(tmp_path / "source.png") in command
    assert command[command.index("--num-frames") + 1] == "241"
    assert "--duration-head-path" in command
    assert "--audio-vae-path" in command
    assert command[command.index("--output-path") + 1] == str(tmp_path / "result.mp4")
    assert "ltx_pipelines.distilled" in command


def test_all_supported_durations_obey_ltx_frame_grid(tmp_path):
    for seconds, expected_frames in ((10, 241), (15, 361), (20, 481)):
        command = build_command(tmp_path / "source.png", tmp_path / "result.mp4", "prompt", seconds)
        frames = int(command[command.index("--num-frames") + 1])
        assert frames == expected_frames
        assert frames % 8 == 1


def test_build_command_rejects_invalid_dimensions(monkeypatch, tmp_path):
    monkeypatch.setenv("LTX_OUTPUT_WIDTH", "770")
    monkeypatch.setenv("LTX_OUTPUT_HEIGHT", "512")
    try:
        build_command(tmp_path / "source.png", tmp_path / "result.mp4", "prompt", 10)
    except ValueError as error:
        assert "divisible by 32" in str(error)
    else:
        raise AssertionError("Expected invalid dimensions to be rejected")


def test_build_command_rejects_invalid_duration(tmp_path):
    try:
        build_command(tmp_path / "source.png", tmp_path / "result.mp4", "prompt", 12)
    except ValueError as error:
        assert "10, 15, or 20" in str(error)
    else:
        raise AssertionError("Expected invalid duration to be rejected")
