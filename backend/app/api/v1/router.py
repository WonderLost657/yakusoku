"""
API v1 Router aggregation.
"""

from fastapi import APIRouter
from app.api.v1.auth import router as auth_router
from app.api.v1.users import router as users_router
from app.api.v1.health import router as health_router
from app.api.v1.catalog import router as catalog_router
from app.api.v1.recommendations import router as recommendations_router
from app.api.v1.sync import router as sync_router
from app.api.v1.notifications import router as notifications_router
from app.api.v1.mobile import router as mobile_router

from app.api.v1.account_sync import router as account_sync_router

api_router = APIRouter()
api_router.include_router(auth_router)
api_router.include_router(users_router)
api_router.include_router(health_router)
api_router.include_router(catalog_router)
api_router.include_router(recommendations_router)
api_router.include_router(sync_router)
api_router.include_router(account_sync_router)
api_router.include_router(notifications_router)
api_router.include_router(mobile_router)
