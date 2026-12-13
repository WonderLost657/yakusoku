"""
Yakusoku Authentication Backend Application Entrypoint.
Standalone FastAPI service providing secure user accounts, Argon2id password verification,
transactional refresh token rotation with reuse detection, and PostgreSQL-backed rate limiting.
"""

import logging
import time
from contextlib import asynccontextmanager
from fastapi import FastAPI, Request, status
from fastapi.exceptions import RequestValidationError
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse
from app.api.v1.health import router as health_router
from app.api.v1.router import api_router
from app.core.config import settings
from app.crawler.registry import provider_registry
from app.crawler.scheduler import crawler_scheduler
from app.db.session import engine

logger = logging.getLogger("yakusoku.api")


@asynccontextmanager
async def lifespan(app: FastAPI):
    # Startup validation
    if settings.is_production() and not settings.DATABASE_URL.startswith("postgresql+asyncpg"):
        raise RuntimeError("Production environment requires PostgreSQL database connection.")
    if settings.CRAWLER_AUTO_START:
        await crawler_scheduler.start()
    yield
    # Cleanup
    if settings.CRAWLER_AUTO_START:
        await crawler_scheduler.stop()
    for provider in provider_registry.list_providers():
        await provider.close()
    await cache_service.close()
    await engine.dispose()


app = FastAPI(
    title=settings.PROJECT_NAME,
    version="1.0.0",
    docs_url="/docs" if not settings.is_production() else None,
    redoc_url="/redoc" if not settings.is_production() else None,
    lifespan=lifespan,
)

# CORS Configuration
app.add_middleware(
    CORSMiddleware,
    allow_origins=settings.CORS_ORIGINS,
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.middleware("http")
async def add_process_time_and_logging(request: Request, call_next):
    start_time = time.perf_counter()
    response = await call_next(request)
    process_time = time.perf_counter() - start_time
    response.headers["X-Process-Time"] = f"{process_time * 1000:.2f}ms"
    logger.info(
        f"{request.method} {request.url.path} - {response.status_code} ({process_time * 1000:.2f}ms)"
    )
    return response


@app.exception_handler(RequestValidationError)
async def validation_exception_handler(request: Request, exc: RequestValidationError):
    """
    Map schema validation errors to HTTP 400 to match Android AuthClient contract.
    """
    errors = [{key: error[key] for key in ("loc", "msg", "type")} for error in exc.errors()]
    message = errors[0].get("msg") if errors else "Invalid request data."
    return JSONResponse(
        status_code=status.HTTP_400_BAD_REQUEST,
        content={"detail": f"Validation error: {message}", "errors": errors},
    )


# Mount API routers
app.include_router(api_router, prefix=settings.API_V1_STR)
app.include_router(health_router)  # /health top-level for orchestrators


@app.get("/", tags=["Info"])
async def root():
    return {
        "service": settings.PROJECT_NAME,
        "version": "1.0.0",
        "docs": "/docs" if not settings.is_production() else "disabled",
    }
