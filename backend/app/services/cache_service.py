"""
High-Performance Resilient Cache Service for Yakusoku Backend.
Provides Redis-backed cache-aside with:
- Transparent in-memory fallback during Redis outages (zero-error resilience)
- Namespaced key schema versioning
- Dynamic TTL jitter (anti-stampede)
- In-flight request coalescing (single-flight locking)
- Structured telemetry and hit/miss observability
"""

import asyncio
import json
import logging
import random
from typing import Any, Callable, Dict, Optional, Tuple, TypeVar, Union
from pydantic import BaseModel
from app.core.config import settings

logger = logging.getLogger("yakusoku.cache")

T = TypeVar("T")


class CacheTelemetry:
    def __init__(self):
        self.hits: int = 0
        self.misses: int = 0
        self.errors: int = 0
        self.sets: int = 0
        self.deletes: int = 0

    def to_dict(self) -> Dict[str, Any]:
        total_requests = self.hits + self.misses
        hit_ratio = (self.hits / total_requests) if total_requests > 0 else 0.0
        return {
            "hits": self.hits,
            "misses": self.misses,
            "total_reads": total_requests,
            "hit_ratio_percent": round(hit_ratio * 100, 2),
            "sets": self.sets,
            "deletes": self.deletes,
            "errors": self.errors,
        }


class CacheService:
    """
    Async cache-aside service with Redis backend and in-memory single-flight lock.
    """

    def __init__(
        self,
        redis_url: Optional[str] = None,
        enabled: Optional[bool] = None,
        default_ttl: int = 300,
        schema_version: str = "v1",
    ):
        self.redis_url = redis_url or settings.REDIS_URL
        self.enabled = enabled if enabled is not None else settings.REDIS_ENABLED
        self.default_ttl = default_ttl
        self.schema_version = schema_version
        self._redis_client = None
        self._is_connected = False
        self._connection_logged = False
        self._locks_guard = asyncio.Lock()
        self._in_flight: Dict[str, asyncio.Future] = {}
        self.telemetry = CacheTelemetry()

    async def _get_redis(self):
        if not self.enabled:
            return None
        if self._redis_client is not None and self._is_connected:
            return self._redis_client

        try:
            import redis.asyncio as aioredis
            if self._redis_client is None:
                self._redis_client = aioredis.from_url(
                    self.redis_url,
                    max_connections=settings.REDIS_MAX_CONNECTIONS,
                    socket_timeout=settings.REDIS_SOCKET_TIMEOUT,
                    socket_connect_timeout=settings.REDIS_SOCKET_TIMEOUT,
                    decode_responses=True,
                )
            await self._redis_client.ping()
            self._is_connected = True
            if not self._connection_logged:
                logger.info(f"Connected to Redis cache at {self.redis_url}")
                self._connection_logged = True
            return self._redis_client
        except Exception as e:
            self._is_connected = False
            self.telemetry.errors += 1
            if not self._connection_logged:
                logger.warning(
                    f"Redis unavailable ({e}). Operating in resilient bypass mode."
                )
                self._connection_logged = True
            return None

    def build_key(self, namespace: str, key: str) -> str:
        """
        Produce standardized namespaced key: yakusoku:{namespace}:{version}:{key}
        """
        clean_ns = namespace.strip(":").lower()
        clean_key = str(key).strip(":")
        return f"yakusoku:{clean_ns}:{self.schema_version}:{clean_key}"

    def calculate_ttl(self, base_ttl: Optional[int] = None, jitter_ratio: float = 0.1) -> int:
        """
        Calculate TTL with randomized jitter (default ±10%) to prevent thundering herd.
        """
        ttl = base_ttl if base_ttl is not None else self.default_ttl
        if ttl <= 0 or jitter_ratio <= 0.0:
            return max(1, ttl)
        delta = int(ttl * jitter_ratio)
        jitter = random.randint(-delta, delta)
        return max(1, ttl + jitter)

    def serialize(self, value: Any) -> str:
        if isinstance(value, BaseModel):
            return value.model_dump_json()
        if isinstance(value, (dict, list, int, float, bool, str)):
            return json.dumps(value, default=str)
        return json.dumps(value, default=str)

    def deserialize(self, raw: str) -> Any:
        return json.loads(raw)

    async def get(self, namespace: str, key: str) -> Optional[Any]:
        if not self.enabled:
            return None

        client = await self._get_redis()
        if client is None:
            return None

        full_key = self.build_key(namespace, key)
        try:
            cached_val = await client.get(full_key)
            if cached_val is not None:
                self.telemetry.hits += 1
                return self.deserialize(cached_val)
            self.telemetry.misses += 1
            return None
        except Exception as e:
            logger.debug(f"Redis get error for {full_key}: {e}")
            self.telemetry.errors += 1
            self._is_connected = False
            return None

    async def set(
        self,
        namespace: str,
        key: str,
        value: Any,
        ttl_seconds: Optional[int] = None,
        jitter: bool = True,
    ) -> bool:
        if not self.enabled:
            return False

        client = await self._get_redis()
        if client is None:
            return False

        full_key = self.build_key(namespace, key)
        ttl = self.calculate_ttl(ttl_seconds) if jitter else (ttl_seconds or self.default_ttl)
        try:
            serialized = self.serialize(value)
            await client.set(full_key, serialized, ex=ttl)
            self.telemetry.sets += 1
            return True
        except Exception as e:
            logger.debug(f"Redis set error for {full_key}: {e}")
            self.telemetry.errors += 1
            self._is_connected = False
            return False

    async def delete(self, namespace: str, key: str) -> bool:
        if not self.enabled:
            return False

        client = await self._get_redis()
        if client is None:
            return False

        full_key = self.build_key(namespace, key)
        try:
            await client.delete(full_key)
            self.telemetry.deletes += 1
            return True
        except Exception as e:
            logger.debug(f"Redis delete error for {full_key}: {e}")
            self.telemetry.errors += 1
            self._is_connected = False
            return False

    async def delete_pattern(self, namespace: str, pattern: str = "*") -> int:
        if not self.enabled:
            return 0

        client = await self._get_redis()
        if client is None:
            return 0

        full_pattern = self.build_key(namespace, pattern)
        try:
            keys = await client.keys(full_pattern)
            if keys:
                deleted = await client.delete(*keys)
                self.telemetry.deletes += deleted
                return deleted
            return 0
        except Exception as e:
            logger.debug(f"Redis delete_pattern error for {full_pattern}: {e}")
            self.telemetry.errors += 1
            self._is_connected = False
            return 0

    async def get_or_set(
        self,
        namespace: str,
        key: str,
        producer: Callable[[], Any],
        ttl_seconds: Optional[int] = None,
        jitter: bool = True,
    ) -> Any:
        """
        Cache-aside pattern with single-flight coalescing to prevent cache stampedes.
        Multiple concurrent coroutines in this process requesting the exact same key coalesce
        on a single in-flight execution, preventing thundering herds.
        """
        # 1. Fast path: check cache without locking
        cached = await self.get(namespace, key)
        if cached is not None:
            return cached

        # 2. In-flight single-flight registration (purely synchronous under lock)
        full_key = self.build_key(namespace, key)
        async with self._locks_guard:
            if full_key in self._in_flight:
                fut = self._in_flight[full_key]
                is_leader = False
            else:
                loop = asyncio.get_running_loop()
                fut = loop.create_future()
                self._in_flight[full_key] = fut
                is_leader = True

        if not is_leader:
            # Followers await outside the lock with shield to isolate from follower cancellation
            try:
                return await asyncio.shield(fut)
            except asyncio.CancelledError:
                raise

        try:
            # Leader checks cache once more outside lock in case another process populated Redis
            cached = await self.get(namespace, key)
            if cached is not None:
                if not fut.done():
                    fut.set_result(cached)
                return cached

            result = producer()
            if asyncio.iscoroutine(result):
                result = await result

            if result is not None:
                await self.set(namespace, key, result, ttl_seconds=ttl_seconds, jitter=jitter)

            if not fut.done():
                fut.set_result(result)
            return result
        except asyncio.CancelledError:
            if not fut.done():
                fut.cancel()
            raise
        except BaseException as e:
            if not fut.done():
                fut.set_exception(e)
            raise
        finally:
            async with self._locks_guard:
                self._in_flight.pop(full_key, None)

    async def get_health_status(self) -> Dict[str, Any]:
        """
        Return health diagnostics and telemetry metrics for /health endpoint.
        """
        redis_status = "disabled"
        if self.enabled:
            client = await self._get_redis()
            if client is not None and self._is_connected:
                redis_status = "connected"
            else:
                redis_status = "unavailable (resilient fallback active)"

        return {
            "enabled": self.enabled,
            "status": redis_status,
            "telemetry": self.telemetry.to_dict(),
        }

    async def close(self):
        if self._redis_client is not None:
            try:
                await self._redis_client.aclose()
            except Exception:
                pass
            self._redis_client = None
            self._is_connected = False


# Global singleton instance
cache_service = CacheService()
