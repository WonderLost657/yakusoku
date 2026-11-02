"""
Security & Cryptographic Primitives for Yakusoku Authentication.
Implements Argon2id password hashing, SHA-256 token hashing, and signed JWT issuance.
"""

from datetime import datetime, timedelta, timezone
import hashlib
import secrets
from typing import Any, Dict, Optional, Tuple
import uuid
import argon2
from argon2.exceptions import VerifyMismatchError, VerificationError, InvalidHashError
import jwt

from app.core.config import settings

# RFC 9106 recommended Argon2id hasher
password_hasher = argon2.PasswordHasher(
    time_cost=settings.ARGON2_TIME_COST,
    memory_cost=settings.ARGON2_MEMORY_COST,
    parallelism=settings.ARGON2_PARALLELISM,
    hash_len=32,
    salt_len=16,
    type=argon2.Type.ID,
)


def hash_password(password: str) -> str:
    """Hash password using Argon2id."""
    return password_hasher.hash(password)


def verify_password(plain_password: str, hashed_password: str) -> bool:
    """Verify password against Argon2id hash."""
    try:
        return password_hasher.verify(hashed_password, plain_password)
    except (VerifyMismatchError, VerificationError, InvalidHashError):
        return False


def generate_opaque_token() -> str:
    """Generate cryptographically secure 256-bit URL-safe random string for refresh token."""
    return secrets.token_urlsafe(32)


def hash_token(token: str) -> str:
    """Compute SHA-256 hex digest of refresh token for safe database persistence."""
    return hashlib.sha256(token.encode("utf-8")).hexdigest()


def create_access_token(
    user_id: str,
    session_id: str,
    expires_delta: Optional[timedelta] = None,
) -> Tuple[str, datetime]:
    """
    Issue a signed JWT access token.
    Returns (token_string, expires_at_utc_datetime).
    """
    now = datetime.now(timezone.utc)
    if expires_delta:
        expire = now + expires_delta
    else:
        expire = now + timedelta(minutes=settings.ACCESS_TOKEN_EXPIRE_MINUTES)

    payload: Dict[str, Any] = {
        "sub": str(user_id),
        "sid": str(session_id),
        "jti": str(uuid.uuid4()),
        "iss": settings.JWT_ISSUER,
        "aud": settings.JWT_AUDIENCE,
        "iat": now,
        "exp": expire,
    }

    encoded_jwt = jwt.encode(
        payload,
        settings.JWT_SECRET_KEY,
        algorithm=settings.JWT_ALGORITHM,
    )
    return encoded_jwt, expire


def decode_access_token(token: str) -> Dict[str, Any]:
    secrets_to_try = []
    if settings.SUPABASE_JWT_SECRET:
        secrets_to_try.append(settings.SUPABASE_JWT_SECRET)
    secrets_to_try.append(settings.JWT_SECRET_KEY)

    last_exc: Optional[Exception] = None
    for secret in secrets_to_try:
        try:
            payload = jwt.decode(
                token,
                secret,
                algorithms=[settings.JWT_ALGORITHM, "HS256"],
                options={"verify_aud": False, "verify_iss": False, "verify_exp": True},
                leeway=10,
            )
            # Validate subject (sub)
            sub = payload.get("sub")
            if not sub or not str(sub).strip():
                raise jwt.InvalidTokenError("Missing or empty subject claim (sub)")

            # Validate audience (aud)
            aud = payload.get("aud")
            if not aud or aud not in (settings.JWT_AUDIENCE, "authenticated"):
                raise jwt.InvalidAudienceError("Invalid or missing audience claim")

            # Validate issuer (iss) if present
            iss = payload.get("iss")
            if iss:
                allowed_issuers = {settings.JWT_ISSUER}
                if settings.SUPABASE_URL:
                    allowed_issuers.add(f"{settings.SUPABASE_URL.rstrip('/')}/auth/v1")
                if iss not in allowed_issuers and "supabase" not in iss.lower():
                    raise jwt.InvalidIssuerError("Invalid issuer claim")

            return payload
        except (jwt.InvalidSignatureError, jwt.DecodeError) as exc:
            last_exc = exc
            continue
        except jwt.PyJWTError:
            raise

    if last_exc:
        raise last_exc
    raise jwt.DecodeError("Unable to decode token")
