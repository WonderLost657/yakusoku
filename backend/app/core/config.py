"""
Authoritative Configuration & Environment Management for Yakusoku Authentication Backend.
Strict Pydantic v2 BaseSettings loading with production guardrails.
"""

import os
from pathlib import Path
from typing import List, Optional
from pydantic import Field, field_validator
from pydantic_settings import BaseSettings, SettingsConfigDict

BACKEND_DIR = Path(__file__).resolve().parent.parent.parent


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=(str(BACKEND_DIR / ".env"), ".env"),
        env_file_encoding="utf-8",
        case_sensitive=True,
        hide_input_in_errors=True,
        extra="ignore",
    )

    # General
    PROJECT_NAME: str = "Yakusoku Authentication Backend"
    API_V1_STR: str = "/api/v1"
    ENVIRONMENT: str = Field(default="development", description="development, staging, or production")
    DEBUG: bool = False
    DEV_ALLOW_HTTP: bool = Field(default=True, description="Opt-in flag for cleartext HTTP testing on local Wi-Fi")
    HOST: str = "0.0.0.0"
    PORT: int = 8000

    # Supabase Client Configuration
    SUPABASE_URL: Optional[str] = Field(default=None, description="Public Supabase Project URL")
    SUPABASE_ANON_KEY: Optional[str] = Field(default=None, description="Public Supabase Anonymous Client Key")
    SUPABASE_JWT_SECRET: Optional[str] = Field(default=None, description="Supabase JWT secret for token verification")

    FIREBASE_PROJECT_ID: Optional[str] = None

    # Database (Supabase PostgreSQL)
    DATABASE_URL: str = Field(
        default="postgresql+asyncpg://yakusoku_app_user:placeholder_password@localhost:5432/postgres?ssl=require",
        description="Async connection string using asyncpg driver for application runtime",
    )
    DATABASE_MIGRATION_URL: Optional[str] = Field(
        default=None,
        description="Optional privileged connection string for Alembic migrations (e.g. postgres user)",
    )
    DB_SCHEMA: str = "yakusoku_auth"
    DB_POOL_SIZE: int = 10
    DB_MAX_OVERFLOW: int = 5
    DB_POOL_TIMEOUT: float = 30.0
    DB_POOL_RECYCLE: int = 1800
    DB_POOL_PRE_PING: bool = True

    # Security & JWT Tokens
    JWT_SECRET_KEY: str = Field(
        default="change-this-to-a-very-secure-random-256-bit-key-in-production-min32chars",
        description="HMAC SHA-256 signing secret (minimum 32 characters)",
    )
    JWT_ALGORITHM: str = "HS256"
    JWT_ISSUER: str = "yakusoku-auth"
    JWT_AUDIENCE: str = "yakusoku-app"
    ACCESS_TOKEN_EXPIRE_MINUTES: int = 15
    REFRESH_TOKEN_EXPIRE_DAYS: int = 30
    REFRESH_ROTATION_GRACE_SECONDS: int = 10  # Leeway window for overlapping concurrent requests

    # Argon2id Password Hashing Parameters (RFC 9106 / OWASP recommended)
    ARGON2_TIME_COST: int = 3
    ARGON2_MEMORY_COST: int = 65536  # 64 MiB
    ARGON2_PARALLELISM: int = 4

    # Persistent Rate Limiting Parameters
    RATE_LIMIT_LOGIN_MAX: int = 5         # Max 5 attempts per window
    RATE_LIMIT_REGISTER_MAX: int = 3      # Max 3 registrations per window
    RATE_LIMIT_REFRESH_MAX: int = 15      # Max 15 token refreshes per window
    RATE_LIMIT_WINDOW_SECONDS: int = 60   # 1 minute window

    # Crawler & Continuous Provider Discovery Infrastructure
    CRAWLER_ENABLED: bool = True
    CRAWLER_AUTO_START: bool = Field(default=False, description="Auto-start background scheduler in lifespan")
    CRAWLER_DISCOVERY_INTERVAL_MINUTES: int = 30
    CRAWLER_EPISODE_INTERVAL_MINUTES: int = 15
    CRAWLER_REFRESH_INTERVAL_HOURS: int = 24
    CRAWLER_HEALTH_INTERVAL_MINUTES: int = 5
    CRAWLER_MAX_RETRIES: int = 3
    CRAWLER_RETRY_BACKOFF_FACTOR: float = 2.0
    CRAWLER_RATE_LIMIT_DELAY_SECONDS: float = 1.0
    CRAWLER_LOCK_TIMEOUT_SECONDS: int = 300

    # CORS
    CORS_ORIGINS: List[str] = ["*"]

    # Redis Performance Cache Configuration
    REDIS_ENABLED: bool = Field(default=True, description="Enable optional Redis caching")
    REDIS_URL: Optional[str] = Field(default="redis://localhost:6379/0", description="Redis connection URL")
    REDIS_DEFAULT_TTL_SECONDS: int = 300  # 5 minutes
    REDIS_MAX_CONNECTIONS: int = 20
    REDIS_SOCKET_TIMEOUT: float = 2.0

    @field_validator("JWT_SECRET_KEY")
    @classmethod
    def validate_jwt_secret(cls, v: str, info) -> str:
        if info.data.get("ENVIRONMENT", "").lower() == "production" and v.strip() == cls.model_fields["JWT_SECRET_KEY"].default:
            raise ValueError("Set a private JWT signing key for production.")
        if len(v.strip()) < 32:
            raise ValueError("JWT_SECRET_KEY must be at least 32 characters long for security.")
        return v

    def is_production(self) -> bool:
        return self.ENVIRONMENT.lower() == "production"


settings = Settings()
