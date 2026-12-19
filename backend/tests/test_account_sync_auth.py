import jwt
import pytest
from fastapi import HTTPException
from fastapi.security import HTTPAuthorizationCredentials
from app.api.v1.account_sync_auth import journal_principal
from app.core.config import settings


def credential(issuer, subject='subject'):
    token = jwt.encode({'iss': issuer, 'sub': subject}, 'test-key-32-bytes-minimum-length-123', algorithm='HS256')
    return HTTPAuthorizationCredentials(scheme='Bearer', credentials=token)


@pytest.mark.asyncio
async def test_firebase_uses_revocation_check_and_verified_subject(monkeypatch, db_session):
    import firebase_admin
    from firebase_admin import auth
    monkeypatch.setattr(settings, 'FIREBASE_PROJECT_ID', 'test-project')
    monkeypatch.setattr(firebase_admin, 'get_app', lambda name: object())
    seen = []
    def verify(token, app, check_revoked):
        seen.append(check_revoked)
        return {'iss': 'https://securetoken.google.com/test-project', 'sub': 'subject'}
    monkeypatch.setattr(auth, 'verify_id_token', verify)
    principal = await journal_principal(credential('https://securetoken.google.com/test-project'), db_session)
    assert (principal.provider, principal.subject) == ('firebase', 'subject')
    assert seen == [True]
    monkeypatch.setattr(auth, 'verify_id_token', lambda *args, **kwargs: (_ for _ in ()).throw(ValueError('revoked')))
    with pytest.raises(HTTPException) as error:
        await journal_principal(credential('https://securetoken.google.com/test-project'), db_session)
    assert error.value.status_code == 401


@pytest.mark.asyncio
async def test_supabase_uses_configured_service_and_subject(monkeypatch, db_session):
    import httpx
    monkeypatch.setattr(settings, 'SUPABASE_URL', 'https://test-project.supabase.co')
    monkeypatch.setattr(settings, 'SUPABASE_ANON_KEY', 'local-public-key')
    requests = []
    class Client:
        def __init__(self, **kwargs): pass
        async def __aenter__(self): return self
        async def __aexit__(self, *args): pass
        async def get(self, url, headers):
            requests.append((url, headers))
            return httpx.Response(200, json={'id':'subject'})
    monkeypatch.setattr(httpx, 'AsyncClient', Client)
    identity = await journal_principal(credential('https://test-project.supabase.co/auth/v1'), db_session)
    assert identity.provider == 'supabase'
    assert requests[0][0] == 'https://test-project.supabase.co/auth/v1/user'
    with pytest.raises(HTTPException):
        await journal_principal(credential('https://other.supabase.co/auth/v1'), db_session)
    with pytest.raises(HTTPException):
        await journal_principal(credential('https://test-project.supabase.co/auth/v1', 'other'), db_session)


@pytest.mark.asyncio
async def test_invalid_credentials_cannot_read_or_erase(client):
    from uuid import uuid4
    claims = dict(iss=settings.JWT_ISSUER, aud=settings.JWT_AUDIENCE,
                  sub=str(uuid4()), sid=str(uuid4()), exp=1)
    expired = jwt.encode(claims, settings.JWT_SECRET_KEY, algorithm=settings.JWT_ALGORITHM)
    malformed = jwt.encode(dict(claims, sub="bad", exp=4102444800), settings.JWT_SECRET_KEY,
                           algorithm=settings.JWT_ALGORITHM)
    for token in (None, "invalid", expired, malformed):
        headers = {"Authorization": f"Bearer {token}"} if token else {}
        for operation in ("push", "erase", "pull", "state"):
            response = await client.request("POST" if operation in ("push", "erase") else "GET",
                                            "/api/v1/account-sync/" + operation, headers=headers)
            assert response.status_code == 401
            assert response.json() == {"detail": "Invalid or expired account credential"}
