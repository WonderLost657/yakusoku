"""
Authentication Integration Tests.
Verifies registration, login, refresh, logout, profile endpoints, and error handling.
"""

import pytest
from httpx import AsyncClient


@pytest.mark.asyncio
async def test_register_and_login_flow(client: AsyncClient):
    # 1. Register new user
    register_payload = {
        "username": "tanjirou",
        "email": "tanjirou@demon-slayer.org",
        "password": "TotalConcentrationWaterBreathing10!",
    }
    reg_resp = await client.post("/api/v1/auth/register", json=register_payload)
    assert reg_resp.status_code == 201, reg_resp.text
    reg_data = reg_resp.json()

    # Check user response attributes
    assert reg_data["user"]["username"] == "tanjirou"
    assert reg_data["user"]["email"] == "tanjirou@demon-slayer.org"
    assert "id" in reg_data["user"]
    assert isinstance(reg_data["user"]["createdAt"], int)

    # Check tokens response attributes
    assert "accessToken" in reg_data["tokens"]
    assert "refreshToken" in reg_data["tokens"]
    assert isinstance(reg_data["tokens"]["expiresAt"], int)

    access_token = reg_data["tokens"]["accessToken"]
    refresh_token = reg_data["tokens"]["refreshToken"]

    # 2. Duplicate registration should return 409
    dup_resp = await client.post("/api/v1/auth/register", json=register_payload)
    assert dup_resp.status_code == 409

    # 3. Login with email
    login_email_payload = {
        "emailOrUsername": "tanjirou@demon-slayer.org",
        "password": "TotalConcentrationWaterBreathing10!",
    }
    login_resp1 = await client.post("/api/v1/auth/login", json=login_email_payload)
    assert login_resp1.status_code == 200
    assert login_resp1.json()["user"]["id"] == reg_data["user"]["id"]

    # 4. Login with username
    login_user_payload = {
        "emailOrUsername": "tanjirou",
        "password": "TotalConcentrationWaterBreathing10!",
    }
    login_resp2 = await client.post("/api/v1/auth/login", json=login_user_payload)
    assert login_resp2.status_code == 200

    # 5. Login with invalid password returns 401
    bad_login_payload = {
        "emailOrUsername": "tanjirou",
        "password": "wrongpassword",
    }
    bad_resp = await client.post("/api/v1/auth/login", json=bad_login_payload)
    assert bad_resp.status_code == 401

    # 6. Verify /api/v1/auth/me with Bearer token
    me_resp = await client.get(
        "/api/v1/auth/me",
        headers={"Authorization": f"Bearer {access_token}"},
    )
    assert me_resp.status_code == 200
    assert me_resp.json()["id"] == reg_data["user"]["id"]

    # 7. Verify /api/v1/auth/me without token returns 401
    unauth_resp = await client.get("/api/v1/auth/me")
    assert unauth_resp.status_code == 401

    # 8. Refresh token rotation
    refresh_resp = await client.post(
        "/api/v1/auth/refresh",
        json={"refreshToken": refresh_token},
    )
    assert refresh_resp.status_code == 200
    new_tokens = refresh_resp.json()["tokens"]
    assert new_tokens["accessToken"] != access_token
    assert new_tokens["refreshToken"] != refresh_token

    # 9. Logout revokes session
    logout_resp = await client.post(
        "/api/v1/auth/logout",
        headers={"Authorization": f"Bearer {new_tokens['accessToken']}"},
    )
    assert logout_resp.status_code == 200

    # 10. Once logged out, the revoked session access token should fail
    post_logout_me = await client.get(
        "/api/v1/auth/me",
        headers={"Authorization": f"Bearer {new_tokens['accessToken']}"},
    )
    assert post_logout_me.status_code == 401
