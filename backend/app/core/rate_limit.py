"""
PostgreSQL-backed Persistent Rate Limiter.
Ensures rate limits survive application restarts and scale across multiple backend replicas
without requiring external infrastructure like Redis.
"""

from datetime import datetime, timezone
import math
from fastapi import HTTPException, status
from sqlalchemy.ext.asyncio import AsyncSession
from sqlalchemy.exc import IntegrityError
from app.models.rate_limit import RateLimitBucket


async def enforce_rate_limit(
    db: AsyncSession,
    action: str,
    identifier: str,
    max_requests: int,
    window_seconds: int = 60,
) -> None:
    """
    Enforce a persistent rate limit for an action and identifier (such as client IP).
    Raises HTTPException(429) if threshold is exceeded.
    """
    key = f"{action}:{identifier}"
    now = datetime.now(timezone.utc)

    # 1. Attempt to fetch with row-level lock
    bucket = await db.get(RateLimitBucket, key, with_for_update=True)

    if bucket is None:
        # Create initial bucket
        bucket = RateLimitBucket(key=key, window_start=now, request_count=1)
        db.add(bucket)
        try:
            await db.commit()
            return
        except IntegrityError:
            # Concurrent insert occurred; rollback and retrieve locked row
            await db.rollback()
            bucket = await db.get(RateLimitBucket, key, with_for_update=True)
            if bucket is None:
                return

    # 2. Evaluate window
    window_start = bucket.window_start
    if window_start.tzinfo is None:
        window_start = window_start.replace(tzinfo=timezone.utc)
    elapsed = (now - window_start).total_seconds()
    if elapsed >= window_seconds:
        # Window expired, reset counter and window start
        bucket.window_start = now
        bucket.request_count = 1
        await db.commit()
        return

    # 3. Within window: check quota
    if bucket.request_count >= max_requests:
        retry_after = max(1, math.ceil(window_seconds - elapsed))
        await db.commit()
        raise HTTPException(
            status_code=status.HTTP_429_TOO_MANY_REQUESTS,
            detail=f"Too many requests for {action}. Please retry after {retry_after} seconds.",
            headers={"Retry-After": str(retry_after)},
        )

    # 4. Increment quota
    bucket.request_count += 1
    await db.commit()
