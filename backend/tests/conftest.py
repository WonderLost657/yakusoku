"""
Pytest Fixtures for Hermetic In-Memory Asynchronous Testing.
Uses SQLite with aiosqlite and schema translation to test models, endpoints,
and concurrency without requiring external network connectivity or database instances.
"""

from typing import AsyncGenerator
from pathlib import Path
from tempfile import TemporaryDirectory
import pytest_asyncio
from httpx import ASGITransport, AsyncClient
from sqlalchemy.ext.asyncio import AsyncSession, async_sessionmaker, create_async_engine

from app.core.config import settings
from app.models import Base
from app.db.session import get_db
from app.main import app

# Test SQLite file-based engine with schema translation
_test_directory = TemporaryDirectory(prefix="yakusoku-pytest-")
TEST_DATABASE_PATH = str(Path(_test_directory.name) / "test.db")
TEST_DATABASE_URL = f"sqlite+aiosqlite:///{TEST_DATABASE_PATH}"

test_engine = create_async_engine(
    TEST_DATABASE_URL,
    connect_args={"check_same_thread": False},
    execution_options={"schema_translate_map": {settings.DB_SCHEMA: None, "public": None}},
    future=True,
)

TestingSessionLocal = async_sessionmaker(
    bind=test_engine,
    class_=AsyncSession,
    autocommit=False,
    autoflush=False,
    expire_on_commit=False,
)


@pytest_asyncio.fixture(scope="function", autouse=True)
async def setup_test_db():
    """Create fresh schema for each test."""
    async with test_engine.begin() as conn:
        await conn.run_sync(Base.metadata.drop_all)
        await conn.run_sync(Base.metadata.create_all)
    yield


@pytest_asyncio.fixture(scope="function")
async def client() -> AsyncGenerator[AsyncClient, None]:
    """Provide an HTTP test client with independent session per request."""
    async def override_get_db() -> AsyncGenerator[AsyncSession, None]:
        async with TestingSessionLocal() as session:
            try:
                yield session
            except Exception:
                await session.rollback()
                raise
            finally:
                await session.close()

    app.dependency_overrides[get_db] = override_get_db

    transport = ASGITransport(app=app)
    async with AsyncClient(transport=transport, base_url="http://testserver") as ac:
        yield ac

    app.dependency_overrides.clear()


@pytest_asyncio.fixture(scope="function")
async def db_session() -> AsyncGenerator[AsyncSession, None]:
    """Provide a direct AsyncSession for unit testing crawler logic."""
    async with TestingSessionLocal() as session:
        yield session

