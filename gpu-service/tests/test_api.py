from fastapi.testclient import TestClient
from app.main import app

client = TestClient(app)


def test_health_reports_runtime_not_configured():
    response = client.get("/health")
    assert response.status_code == 200
    assert response.json()["runtime"] == "not_configured"


def test_internal_route_requires_token():
    response = client.get("/internal/jobs/example")
    assert response.status_code == 401


def test_internal_route_rejects_wrong_token(monkeypatch):
    monkeypatch.setenv("GPU_SERVICE_TOKEN", "expected-secret-for-test")
    response = client.get("/internal/jobs/example", headers={"x-internal-token": "wrong-secret"})
    assert response.status_code == 401
