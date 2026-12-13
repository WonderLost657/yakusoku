"""
Security & Cryptography Unit Tests.
Verifies Argon2id parameters, JWT claims and tampering resilience,
and refresh token entropy and hashing.
"""

from datetime import datetime, timedelta, timezone
import pytest
import jwt
from app.core.config import Settings, settings
from app.core.security import (
    create_access_token,
    decode_access_token,
    generate_opaque_token,
    hash_password,
    hash_token,
    verify_password,
)


def test_production_requires_private_signing_key(monkeypatch):
    monkeypatch.delenv("JWT_SECRET_KEY", raising=False)
    with pytest.raises(ValueError, match="private JWT signing key"):
        Settings(_env_file=None, ENVIRONMENT="production")


def test_argon2id_hashing():
    pwd = "SecureMasterPassword123!"
    hashed = hash_password(pwd)

    # Must start with argon2id indicator
    assert hashed.startswith("$argon2id$")
    assert verify_password(pwd, hashed) is True
    assert verify_password("WrongPassword123!", hashed) is False
    assert verify_password("", hashed) is False


def test_refresh_token_entropy_and_hash():
    tok1 = generate_opaque_token()
    tok2 = generate_opaque_token()

    assert tok1 != tok2
    assert len(tok1) >= 40  # URL-safe base64 of 32 bytes is ~43 chars

    hash1 = hash_token(tok1)
    hash2 = hash_token(tok2)

    assert hash1 != hash2
    assert len(hash1) == 64  # SHA-256 hex digest length
    assert hash_token(tok1) == hash1  # Deterministic hash


def test_jwt_claims_and_validation():
    user_id = "11111111-2222-3333-4444-555555555555"
    session_id = "66666666-7777-8888-9999-000000000000"

    token_str, exp_dt = create_access_token(user_id=user_id, session_id=session_id)
    payload = decode_access_token(token_str)

    assert payload["sub"] == user_id
    assert payload["sid"] == session_id
    assert payload["iss"] == settings.JWT_ISSUER
    assert payload["aud"] == settings.JWT_AUDIENCE
    assert "jti" in payload
    assert "exp" in payload
    assert "iat" in payload


def test_tampered_jwt_rejected():
    token_str, _ = create_access_token(user_id="user-1", session_id="session-1")

    # Tamper with the token string
    tampered = token_str[:-4] + "abcd"

    with pytest.raises(jwt.PyJWTError):
        decode_access_token(tampered)


def test_expired_jwt_rejected():
    # Issue a token expired 1 minute ago
    expired_delta = timedelta(minutes=-1)
    expired_token, _ = create_access_token(
        user_id="user-1",
        session_id="session-1",
        expires_delta=expired_delta,
    )

    with pytest.raises(jwt.ExpiredSignatureError):
        decode_access_token(expired_token)


def test_missing_sub_rejected():
    payload = {
        "aud": settings.JWT_AUDIENCE,
        "iss": settings.JWT_ISSUER,
        "exp": (datetime.now(timezone.utc) + timedelta(minutes=15)).timestamp(),
    }
    token = jwt.encode(payload, settings.JWT_SECRET_KEY, algorithm="HS256")
    with pytest.raises(jwt.InvalidTokenError):
        decode_access_token(token)


def test_invalid_audience_rejected():
    payload = {
        "sub": "user-123",
        "aud": "rogue-client",
        "iss": settings.JWT_ISSUER,
        "exp": (datetime.now(timezone.utc) + timedelta(minutes=15)).timestamp(),
    }
    token = jwt.encode(payload, settings.JWT_SECRET_KEY, algorithm="HS256")
    with pytest.raises(jwt.InvalidAudienceError):
        decode_access_token(token)


def test_invalid_issuer_rejected():
    payload = {
        "sub": "user-123",
        "aud": settings.JWT_AUDIENCE,
        "iss": "untrusted-issuer",
        "exp": (datetime.now(timezone.utc) + timedelta(minutes=15)).timestamp(),
    }
    token = jwt.encode(payload, settings.JWT_SECRET_KEY, algorithm="HS256")
    with pytest.raises(jwt.InvalidIssuerError):
        decode_access_token(token)

