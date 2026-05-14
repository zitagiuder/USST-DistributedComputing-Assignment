from __future__ import annotations

import asyncio
from contextlib import asynccontextmanager
from pathlib import Path

from fastapi import FastAPI, HTTPException, Request
from fastapi.responses import FileResponse
from pydantic import BaseModel

from .config import load_config
from .runtime import CampusRuntime

ROOT_DIR = Path(__file__).resolve().parent.parent
WEB_ROOT = ROOT_DIR / "src" / "web"


class SensorEventIn(BaseModel):
    id: str | None = None
    sensorId: str | None = None
    sensorType: str | None = None
    location: str | None = None
    eventType: str | None = None
    severityHint: str | None = None
    detail: str | None = None
    reportedAt: str | None = None
    type: str | None = None
    severity: str | None = None
    level: str | None = None
    message: str | None = None
    description: str | None = None
    deviceType: str | None = None
    category: str | None = None
    timestamp: str | None = None


class DemoSeedIn(BaseModel):
    scenario: str | None = None
    events: list[SensorEventIn] | None = None


@asynccontextmanager
async def lifespan(app: FastAPI):
    config = load_config()
    runtime = CampusRuntime(config)
    await asyncio.to_thread(runtime.start)
    app.state.runtime = runtime
    app.state.config = config
    try:
        yield
    finally:
        await asyncio.to_thread(runtime.shutdown)


app = FastAPI(title="Campus Warning System FastAPI B", lifespan=lifespan)


def runtime(request: Request) -> CampusRuntime:
    return request.app.state.runtime


@app.get("/")
async def root():
    return FileResponse(WEB_ROOT / "dashboard.html")


@app.get("/styles.css")
async def styles():
    return FileResponse(WEB_ROOT / "styles.css", media_type="text/css")


@app.get("/app.js")
async def app_js():
    return FileResponse(WEB_ROOT / "app.js", media_type="application/javascript")


@app.get("/api/status")
async def get_status(request: Request):
    return runtime(request).get_status()


@app.get("/api/snapshot")
async def get_snapshot(request: Request):
    return runtime(request).get_snapshot()


@app.get("/api/events")
async def get_events(request: Request):
    return runtime(request).store.sensor_events


@app.get("/api/decisions")
async def get_decisions(request: Request):
    return runtime(request).store.warning_decisions


@app.get("/api/actions")
async def get_actions(request: Request):
    return runtime(request).store.department_actions


@app.get("/api/topic-demo/actions")
async def get_topic_demo_actions(request: Request):
    return runtime(request).store.topic_actions


@app.post("/api/sensors/report", status_code=202)
async def report_sensor_event(request: Request, payload: SensorEventIn):
    try:
        return await asyncio.to_thread(runtime(request).submit_sensor_event, payload.model_dump(exclude_none=True))
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc


@app.post("/api/topic-demo/report", status_code=202)
async def report_topic_demo_event(request: Request, payload: SensorEventIn):
    try:
        return await asyncio.to_thread(runtime(request).submit_topic_demo_event, payload.model_dump(exclude_none=True))
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc


@app.post("/api/demo/seed", status_code=202)
async def seed_demo(request: Request, payload: DemoSeedIn):
    data = payload.model_dump(exclude_none=True)
    try:
        return await asyncio.to_thread(runtime(request).submit_demo_scenario, data)
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc


@app.get("/api/health")
async def health(request: Request):
    status = runtime(request).get_status()
    return {"ok": True, "broker": status["brokerMode"], "processorId": status["processorId"]}


if __name__ == "__main__":
    import uvicorn

    config = load_config()
    uvicorn.run("python_service_b.main:app", host="0.0.0.0", port=config.http_port, reload=False)
