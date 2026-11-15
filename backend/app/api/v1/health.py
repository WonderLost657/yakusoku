"""
Health and Readiness Probes for Kubernetes / Docker / Supabase Connectivity.
"""

from fastapi import APIRouter, Depends, HTTPException, status
from sqlalchemy import text
from sqlalchemy.ext.asyncio import AsyncSession
from app.db.session import get_db
from app.services.cache_service import cache_service

router = APIRouter(tags=["Health"])


@router.get(
    "/health",
    status_code=status.HTTP_200_OK,
    summary="Health check, database connectivity, and cache verification",
)
async def health_check(db: AsyncSession = Depends(get_db)):
    cache_health = await cache_service.get_health_status()
    try:
        await db.execute(text("SELECT 1"))
        return {
            "status": "healthy",
            "database": "connected",
            "cache": cache_health,
        }
    except Exception as e:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail={
                "status": "unhealthy",
                "database": f"Disconnected: {str(e)}",
                "cache": cache_health,
            },
        )


@router.get(
    "/health/cache",
    status_code=status.HTTP_200_OK,
    summary="Detailed Redis cache health and performance telemetry",
)
async def cache_health():
    return await cache_service.get_health_status()


@router.get(
    "/health/live",
    status_code=status.HTTP_200_OK,
    summary="Liveness probe to verify application process is responsive",
)
async def liveness_probe():
    return {"status": "alive"}


@router.get(
    "/health/ready",
    status_code=status.HTTP_200_OK,
    summary="Readiness probe verifying downstream database connectivity",
)
async def readiness_probe(db: AsyncSession = Depends(get_db)):
    try:
        await db.execute(text("SELECT 1"))
        return {
            "status": "ready",
            "database": "connected",
        }
    except Exception as e:
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail={
                "status": "not_ready",
                "database": f"Disconnected: {str(e)}",
            },
        )
