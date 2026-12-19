"""
Asynchronous Database Engine and Session Factory.
Supports Supabase-hosted PostgreSQL with asyncpg, connection pooling, and SSL encryption.
"""

from typing import AsyncGenerator
from fastapi import HTTPException
from sqlalchemy.exc import TimeoutError as PoolTimeout
from sqlalchemy.ext.asyncio import (
    AsyncEngine,
    AsyncSession,
    async_sessionmaker,
    create_async_engine,
)
from app.core.config import settings


def get_engine_args(url: str) -> dict:
    args = {
        "echo": settings.DEBUG,
        "future": True,
    }
    if url.startswith("sqlite"):
        args["execution_options"] = {"schema_translate_map": {settings.DB_SCHEMA: None, "public": None}}
    else:
        # PostgreSQL / asyncpg configuration
        args.update({
            "pool_pre_ping": settings.DB_POOL_PRE_PING,
            "pool_size": settings.DB_POOL_SIZE,
            "max_overflow": settings.DB_MAX_OVERFLOW,
            "pool_timeout": settings.DB_POOL_TIMEOUT,
            "pool_recycle": settings.DB_POOL_RECYCLE,
        })
    return args


engine: AsyncEngine = create_async_engine(
    settings.DATABASE_URL,
    **get_engine_args(settings.DATABASE_URL),
)

async_session_factory = async_sessionmaker(
    bind=engine,
    class_=AsyncSession,
    autocommit=False,
    autoflush=False,
    expire_on_commit=False,
)


async def get_db() -> AsyncGenerator[AsyncSession, None]:
    """
    FastAPI dependency that yields an isolated asynchronous database session.
    Automatically handles rollback on unhandled exceptions and closes session cleanly.
    """
    async with async_session_factory() as session:
        try:
            yield session
        except PoolTimeout:
            await session.rollback()
            raise HTTPException(503, "Database busy") from None
        except Exception:
            await session.rollback()
            raise
        finally:
            await session.close()
