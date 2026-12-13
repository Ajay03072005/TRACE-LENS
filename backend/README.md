# TraceLens Backend

Spring Boot modular monolith backend for **TraceLens** — AI-Powered Software Failure Detection and Root Cause Analysis Platform.

## Architecture

- **Architecture style**: Modular Monolith (`com.tracelens`)
- **Runtime**: Java 17, Spring Boot 3.4.6, Maven
- **Data & Migrations**: PostgreSQL 16, Spring Data JPA (`ddl-auto: validate`), Flyway (`classpath:db/migration`)
- **Security**: Spring Security (stateless), HS256 JWT access tokens, SHA-256 hashed refresh tokens with family-based rotation and reuse detection, HttpOnly refresh cookies (`X-Auth-Transport: cookie`) + JSON body fallback for API clients, BCrypt (strength 12), method-level RBAC (`ADMIN`, `ENGINEER`, `VIEWER`), organization-level multi-tenant isolation (`OrganizationAccessValidator`), and fixed-window login brute-force rate limiting.

### Package Layout

```text
com.tracelens
├── controller      # REST controllers (HealthController, auth/*, user/*)
├── commons
│   ├── config      # AppProperties, CorsConfig
│   ├── exception   # ErrorCode, BaseException hierarchy, GlobalExceptionHandler
│   ├── constants   # ApiConstants
│   ├── util        # PaginationUtils, RequestCorrelationFilter, TokenHashUtils
│   └── validation  # @StrongPassword validator
├── service         # Business logic (HealthService, auth/*, user/*)
├── repository      # Spring Data JPA repositories (auth/*, user/*)
├── entity          # JPA entities (auth/*, user/*)
├── request         # Incoming request DTOs (auth/*, user/*)
├── response        # Outgoing response DTOs (ApiResponse, ApiError, PagedResponse, auth/*, user/*)
└── security        # SecurityConfig, JwtTokenProvider, JwtAuthenticationFilter, UserPrincipal, handlers
```

## Prerequisites

- **Java**: JDK 17+
- **Maven**: 3.9+
- **PostgreSQL**: 16+ (or Docker / Docker Compose)

## Setup Instructions

### 1. Configure environment variables

Create `backend/.env` from `backend/.env.example` (never commit `.env`):

```sh
cd backend
cp .env.example .env
```

Set `DB_PASSWORD` and `JWT_SECRET` (at least 32 bytes / 256 bits, e.g., `openssl rand -base64 48`).

### 2. Start PostgreSQL

```sh
cd backend
docker compose --env-file .env up -d
```

### 3. Build and run automated tests

```sh
cd backend
mvn test
```

### 4. Run the application

Load `.env` into your shell environment and start Spring Boot:

PowerShell:

```powershell
cd backend
Get-Content .env | ForEach-Object {
  if ($_ -match '^\s*([^#][^=]+)=(.*)$') {
    [Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), 'Process')
  }
}
mvn spring-boot:run
```

Flyway applies `V1__init_foundation.sql` and `V2__auth_and_users.sql` automatically at startup, and Hibernate validates the schema (`ddl-auto: validate`).

## Implemented Endpoints

### Health
- `GET /api/v1/health`
- `GET /actuator/health`

### Authentication (`/api/v1/auth`)
- `POST /api/v1/auth/register` — Creates organization + active `ADMIN` user, returns JWT access token + HttpOnly refresh cookie.
- `POST /api/v1/auth/login` — Authenticates email/password via `AuthenticationManager` with rate limiting.
- `POST /api/v1/auth/refresh` — Rotates refresh token and detects revoked-token reuse.
- `POST /api/v1/auth/logout` — Revokes refresh token family and clears refresh cookie (access tokens expire at configured `exp`).
- `POST /api/v1/auth/forgot-password` — Generates hashed short-lived single-use reset token with generic non-enumerating response.
- `POST /api/v1/auth/reset-password` — Validates reset token, updates BCrypt password, revokes active refresh sessions.

### Users & Admin Management (`/api/v1/users`)
- `GET /api/v1/users/me` — Current authenticated user profile.
- `PUT /api/v1/users/me` — Update current user's `fullName`.
- `PUT /api/v1/users/me/change-password` — Verify current password, update password, revoke active refresh sessions.
- `GET /api/v1/users` (`ADMIN`) — Paginated users scoped strictly to caller's organization.
- `GET /api/v1/users/{id}` (`ADMIN`) — Organization-isolated user details.
- `PUT /api/v1/users/{id}/role` (`ADMIN`) — Update role (`ADMIN`, `ENGINEER`, `VIEWER`) while preserving at least one active admin.
- `PUT /api/v1/users/{id}/status` (`ADMIN`) — Activate/deactivate user (blocks self-deactivation and final-admin deactivation; revokes refresh tokens on disable).
