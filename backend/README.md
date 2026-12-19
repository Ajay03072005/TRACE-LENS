# TraceLens Backend

Spring Boot modular monolith backend for **TraceLens** — AI-Powered Software Failure Detection and Root Cause Analysis Platform.

## Architecture

- **Architecture style**: Modular Monolith (`com.tracelens`)
- **Runtime**: Java 17, Spring Boot 3.4.6, Maven
- **Data & Migrations**: PostgreSQL 16, Spring Data JPA (`ddl-auto: validate`), Flyway (`classpath:db/migration`)
- **Security**:
  - **User Authentication**: Stateless Spring Security, HS256 JWT access tokens, SHA-256 hashed refresh tokens with family-based rotation and reuse detection, HttpOnly refresh cookies (`X-Auth-Transport: cookie`) + JSON body fallback, BCrypt (strength 12), method-level RBAC (`ADMIN`, `ENGINEER`, `VIEWER`), organization-level multi-tenant isolation (`OrganizationAccessValidator`), and fixed-window login brute-force rate limiting.
  - **Application API Keys (Phase 3 Preparation)**: Separate `ApiKeyAuthenticationService` validating `tl_live_...` high-entropy keys by SHA-256 hash lookup, status/expiration checks, active-application verification, and `last_used_at` tracking without interfering with user JWT authentication.
  - **Integration Credentials**: Sensitive fields inside integration configuration JSON are encrypted at rest with AES-256-GCM (`IntegrationSecretCipher`) using `INTEGRATION_ENCRYPTION_KEY` and masked in all API responses.

### Package Layout

```text
com.tracelens
├── controller
│   ├── HealthController.java
│   ├── auth/
│   ├── user/
│   └── application/        # ApplicationController, ApplicationApiKeyController, ApplicationIntegrationController
├── commons
│   ├── config/             # AppProperties, CorsConfig
│   ├── exception/          # ErrorCode, BaseException hierarchy, GlobalExceptionHandler
│   ├── constants/          # ApiConstants
│   ├── util/               # PaginationUtils, RequestCorrelationFilter, TokenHashUtils
│   └── validation/         # @StrongPassword validator
├── service
│   ├── HealthService.java
│   ├── auth/
│   ├── user/
│   └── application/        # ApplicationService, ApplicationApiKeyService, ApiKeyAuthenticationService, IntegrationService, IntegrationSecretCipher, ApplicationConnectionStatusService
├── repository
│   ├── auth/
│   ├── user/
│   └── application/        # ApplicationRepository, ApplicationApiKeyRepository, IntegrationRepository
├── entity
│   ├── auth/
│   ├── user/
│   └── application/        # Application, ApplicationApiKey, Integration, status/type enums
├── request
│   ├── auth/
│   ├── user/
│   └── application/
├── response
│   ├── auth/
│   ├── user/
│   └── application/
└── security
    ├── config/
    ├── filter/
    ├── jwt/
    ├── principal/
    ├── handler/
    └── apikey/             # ApplicationApiKeyContext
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

Set `DB_PASSWORD`, `JWT_SECRET`, and `INTEGRATION_ENCRYPTION_KEY` (each secret requires at least 32 bytes / 256 bits, e.g., `openssl rand -base64 48`).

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

Flyway applies `V1__init_foundation.sql`, `V2__auth_and_users.sql`, and `V3__applications_and_integrations.sql` automatically at startup, and Hibernate validates the schema (`ddl-auto: validate`).

## Implemented Endpoints

### Health
- `GET /api/v1/health`
- `GET /actuator/health`

### Authentication (`/api/v1/auth`)
- `POST /api/v1/auth/register`
- `POST /api/v1/auth/login`
- `POST /api/v1/auth/refresh`
- `POST /api/v1/auth/logout`
- `POST /api/v1/auth/forgot-password`
- `POST /api/v1/auth/reset-password`

### Users & Admin Management (`/api/v1/users`)
- `GET /api/v1/users/me`
- `PUT /api/v1/users/me`
- `PUT /api/v1/users/me/change-password`
- `GET /api/v1/users` (`ADMIN`)
- `GET /api/v1/users/{id}` (`ADMIN`)
- `PUT /api/v1/users/{id}/role` (`ADMIN`)
- `PUT /api/v1/users/{id}/status` (`ADMIN`)

### Applications, API Keys & Integrations (`/api/v1/applications`)
- `POST /api/v1/applications` (`ADMIN`) — Register application in caller's organization.
- `GET /api/v1/applications` (`ADMIN`, `ENGINEER`, `VIEWER`) — Paginated, filterable application listing with computed connection status.
- `GET /api/v1/applications/{id}` (`ADMIN`, `ENGINEER`, `VIEWER`) — Organization-scoped application details.
- `PUT /api/v1/applications/{id}` (`ADMIN`) — Update application metadata.
- `PATCH /api/v1/applications/{id}/status` (`ADMIN`) — Activate, deactivate, or archive application (archiving revokes active API keys).
- `DELETE /api/v1/applications/{id}` (`ADMIN`) — Safe archival when historical keys/integrations/ingestion exist; deletes only when unreferenced.
- `GET /api/v1/applications/{id}/health` (`ADMIN`, `ENGINEER`, `VIEWER`) — Real connection status evaluation.
- `GET /api/v1/applications/{id}/activity` (`ADMIN`, `ENGINEER`, `VIEWER`) — Recorded lifecycle and key/integration activity events.
- `POST /api/v1/applications/{id}/api-keys` (`ADMIN`) — Generate high-entropy API key (plaintext returned once).
- `GET /api/v1/applications/{id}/api-keys` (`ADMIN`, `ENGINEER`) — List masked API keys.
- `GET /api/v1/applications/{id}/api-keys/{keyId}` (`ADMIN`, `ENGINEER`) — Masked API key details.
- `POST /api/v1/applications/{id}/api-keys/{keyId}/rotate` (`ADMIN`) — Revoke existing key and issue new key (plaintext returned once).
- `DELETE /api/v1/applications/{id}/api-keys/{keyId}` (`ADMIN`) — Revoke API key.
- `POST /api/v1/applications/{id}/integrations` (`ADMIN`) — Register integration with AES-256-GCM encrypted credentials.
- `GET /api/v1/applications/{id}/integrations` (`ADMIN`, `ENGINEER`, `VIEWER`) — Paginated integration listing with masked secrets.
- `GET /api/v1/applications/{id}/integrations/{integrationId}` (`ADMIN`, `ENGINEER`, `VIEWER`) — Masked integration details.
- `PUT /api/v1/applications/{id}/integrations/{integrationId}` (`ADMIN`) — Update integration configuration (preserving masked secrets).
- `PATCH /api/v1/applications/{id}/integrations/{integrationId}/status` (`ADMIN`) — Update lifecycle status (`CONFIGURED`, `DISCONNECTED`, `ERROR`, `DISABLED`).
- `DELETE /api/v1/applications/{id}/integrations/{integrationId}` (`ADMIN`) — Delete integration.
