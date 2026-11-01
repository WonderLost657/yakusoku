# Yakusoku Authentication Backend

Standalone, high-performance authentication and session management microservice for the Yakusoku anime streaming ecosystem.

Built with **FastAPI**, **SQLAlchemy 2.x (asyncpg)**, and hosted on **Supabase Managed PostgreSQL**.

---

## 1. Architectural Philosophy

- **FastAPI Owns Authentication**: FastAPI owns user identities, registration, password hashing (Argon2id), JWT access token generation, cryptographically secure opaque refresh tokens, session lifecycle, and token rotation.
- **Supabase as Managed PostgreSQL**: Supabase provides persistent, highly-available PostgreSQL hosting. We deliberately do **not** use Supabase Auth or store user records in `auth.users`, preserving complete architectural autonomy and zero vendor lock-in.
- **Schema Isolation**: All authentication tables reside within a dedicated PostgreSQL schema (`yakusoku_auth`). Access is revoked from Supabase's `anon` and `authenticated` roles so table contents are completely invisible to Supabase's auto-generated PostgREST APIs.
- **Theft & Reuse Mitigation**: Token rotation implements atomic single-use refresh token exchange with lineage tracking (`token_family_id`). Any replay of an already consumed token triggers immediate revocation of all sessions in that family.
- **Persistent Rate Limiting**: Request rate limits (login, registration, refresh) are stored and enforced directly in PostgreSQL (`yakusoku_auth.rate_limit_buckets`), guaranteeing persistence across restarts and multi-instance scaling without requiring Redis.

---

## 2. Supabase Database Setup & Security Hardening

Run the following SQL commands in the **Supabase Dashboard SQL Editor** to establish the isolated schema and configure least-privilege access:

```sql
-- 1. Create dedicated schema
CREATE SCHEMA IF NOT EXISTS yakusoku_auth;

-- 2. Revoke all access from PostgREST public roles (anon and authenticated)
REVOKE ALL ON SCHEMA yakusoku_auth FROM anon, authenticated;
REVOKE ALL ON ALL TABLES IN SCHEMA yakusoku_auth FROM anon, authenticated;
REVOKE ALL ON ALL ROUTINES IN SCHEMA yakusoku_auth FROM anon, authenticated;
REVOKE ALL ON ALL SEQUENCES IN SCHEMA yakusoku_auth FROM anon, authenticated;

-- 3. Create dedicated application user (replace 'YOUR_STRONG_PASSWORD')
CREATE ROLE yakusoku_app_user WITH LOGIN PASSWORD 'YOUR_STRONG_PASSWORD';

-- 4. Grant least-privilege permissions to application user
GRANT USAGE ON SCHEMA yakusoku_auth TO yakusoku_app_user;
GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA yakusoku_auth TO yakusoku_app_user;
GRANT USAGE, SELECT, UPDATE ON ALL SEQUENCES IN SCHEMA yakusoku_auth TO yakusoku_app_user;

-- 5. Ensure future tables created by Alembic migrations inherit permissions
ALTER DEFAULT PRIVILEGES IN SCHEMA yakusoku_auth 
    GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO yakusoku_app_user;
ALTER DEFAULT PRIVILEGES IN SCHEMA yakusoku_auth 
    GRANT USAGE, SELECT, UPDATE ON SEQUENCES TO yakusoku_app_user;
```

---

## 3. Configuration & Environment Variables

Copy `.env.example` to `.env`:

```bash
cp .env.example .env
```

### Connection Strategy

Supabase provides two connection types in the Project Settings -> Database dashboard:

1. **Direct Connection (IPv6 enabled)**:
   ```env
   DATABASE_URL="postgresql+asyncpg://yakusoku_app_user:<PASSWORD>@db.<PROJECT-REF>.supabase.co:5432/postgres?ssl=require"
   ```
2. **Shared Session Pooler (IPv4 compatible, Port 5432)**:
   ```env
   DATABASE_URL="postgresql+asyncpg://yakusoku_app_user.<PROJECT-REF>:<PASSWORD>@aws-0-<REGION>.pooler.supabase.com:5432/postgres?ssl=require"
   ```

*Note: Always specify `?ssl=require` and use the session pooler (Port 5432) rather than transaction pooler (Port 6543) for this persistent FastAPI backend.*

### Generating a Secure JWT Secret

```bash
openssl rand -hex 32
```
Paste the generated 64-character string into `JWT_SECRET_KEY` in `.env`.

---

## 4. Running Migrations

Apply database migrations using Alembic:

```bash
# Using local virtualenv
alembic upgrade head
```

---

## 5. Local Development & Testing

### Prerequisites
- Python 3.12+
- Virtual environment

### Setup
```bash
python3 -m venv .venv
source .venv/bin/activate
pip install -r requirements.txt
```

### Running the Test Suite
The automated test suite runs completely hermetically in-memory using `aiosqlite` with schema translation:

```bash
pytest
```

### Running the Development Server
```bash
uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload
```
Swagger UI will be available at `http://localhost:8000/docs`.

---

## 6. Docker Deployment

The application is containerized with a lean, multi-stage Dockerfile running as a non-privileged `appuser`.
In accordance with Milestone 11B architecture, **no local PostgreSQL container is deployed**; FastAPI connects directly to Supabase over encrypted TLS.

### Build and Run with Docker Compose:
```bash
docker compose up --build -d
```

### Check Container Health:
```bash
docker compose ps
curl http://localhost:8000/health
```

---

## 7. Android Client API Contract

All endpoints match the wire contract implemented in the Yakusoku Android application (`AuthClient.kt` & `AuthModels.kt`):

| Method | Endpoint | Description | Request Body | Response (Success) |
|---|---|---|---|---|
| `POST` | `/api/v1/auth/register` | Register new account | `{"username": "...", "email": "...", "password": "..."}` | `201 Created` (`AuthResponse`) |
| `POST` | `/api/v1/auth/login` | Authenticate with credentials | `{"emailOrUsername": "...", "password": "..."}` | `200 OK` (`AuthResponse`) |
| `POST` | `/api/v1/auth/refresh` | Rotate refresh token | `{"refreshToken": "..."}` | `200 OK` (`AuthResponse`) |
| `POST` | `/api/v1/auth/logout` | Revoke active session | Optional `{"refreshToken": "..."}` or `Bearer <token>` | `200 OK` (`MessageResponse`) |
| `GET` | `/api/v1/auth/me` | Fetch authenticated profile | Header: `Authorization: Bearer <token>` | `200 OK` (`AuthUserResponse`) |
| `GET` | `/api/v1/users/me` | Extended user profile | Header: `Authorization: Bearer <token>` | `200 OK` (`UserProfileResponse`) |
| `GET` | `/health` | Health & DB connection probe | None | `200 OK` `{"status": "healthy"}` |

### Wire Timestamps
All timestamps (`user.createdAt`, `tokens.expiresAt`) are serialized as **64-bit integer epoch milliseconds** (e.g. `1793466760613`), adhering to Android `Long` time parsing.

### Android Local LAN Wi-Fi Testing
1. Determine host machine LAN IP (e.g., `192.168.1.50`).
2. Set `DEV_ALLOW_HTTP=true` in `.env`.
3. Start backend: `uvicorn app.main:app --host 0.0.0.0 --port 8000`.
4. In Yakusoku Android App Settings -> Account -> Auth Host, set `http://192.168.1.50:8000`.
