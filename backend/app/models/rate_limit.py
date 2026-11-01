"""
Persistent Rate Limiting Model.
Enforces request rate limiting in PostgreSQL without external dependencies (e.g. Redis).
"""

from datetime import datetime, timezone
from sqlalchemy import DateTime, Integer, String
from sqlalchemy.orm import Mapped, mapped_column
from app.db.base import Base


class RateLimitBucket(Base):
    __tablename__ = "rate_limit_buckets"

    key: Mapped[str] = mapped_column(
        String(128),
        primary_key=True,
    )
    window_start: Mapped[datetime] = mapped_column(
        DateTime(timezone=True),
        default=lambda: datetime.now(timezone.utc),
        nullable=False,
    )
    request_count: Mapped[int] = mapped_column(
        Integer,
        default=1,
        nullable=False,
    )
