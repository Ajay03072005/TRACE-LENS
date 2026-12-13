# TraceLens Backend

Spring Boot modular monolith backend for **TraceLens** — AI-Powered Software Failure Detection and Root Cause Analysis Platform.

## Architecture (Phase 0 Foundation)

- **Architecture style**: Modular Monolith (`com.tracelens`)
- **Runtime**: Java 17, Spring Boot 3.4.6, Maven
- **Data & Migrations**: PostgreSQL 16, Spring Data JPA (`ddl-auto: validate`), Flyway (`classpath:db/migration`)
- **API & Cross-Cutting**: Versioned REST API (`/api/v1`), centralized `@RestControllerAdvice` exception handling, standardized `ApiResponse` & `PagedResponse` envelopes, CORS configuration for the Vite frontend, and request correlation (`X-Request-Id` + SLF4J MDC).

### Package Layout

```text
com.tracelens
├── controller      # REST controllers (HealthController in Phase 0)
├── commons
│   ├── config      # AppProperties, CorsConfig
│   ├── exception   # ErrorCode, BaseException hierarchy, GlobalExceptionHandler
│   ├── constants   # ApiConstants
│   ├── util        # PaginationUtils, RequestCorrelationFilter
│   └── validation  # Shared validation annotations/helpers (reserved for next phases)
├── service         # Business services (HealthService in Phase 0)
├── repository      # Spring Data JPA repositories (reserved for next phases)
├── entity          # JPA entities (reserved for next phases)
├── request         # Incoming request DTOs (reserved for next phases)
├── response        # Outgoing response DTOs (ApiResponse, ApiError, PagedResponse, HealthResponse)
└── security        # Security configuration and filters (reserved for auth phase)
```

## Prerequisites

- **Java**: JDK 17+
- **Maven**: 3.9+
- **PostgreSQL**: 16+ (or Docker / Docker Compose)

## Setup Instructions

### 1. Configure environment variables

Create a local `.env` file in `backend/` from `.env.example` (never commit `.env`):

```sh
cd backend
cp .env.example .env
```

Set `DB_PASSWORD` and review `DB_URL`, `DB_USERNAME`, `CORS_ALLOWED_ORIGINS`, and `SPRING_PROFILES_ACTIVE` (`dev` or `prod`).

### 2. Start PostgreSQL

Using Docker Compose:

```sh
cd backend
docker compose --env-file .env up -d
```

Or point `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` to an existing PostgreSQL 16 instance containing the `tracelens` database.

### 3. Build and run automated tests

```sh
cd backend
mvn test
```

### 4. Run the application

Load the environment variables from `.env` and start Spring Boot:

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

Bash:

```sh
cd backend
set -a && source .env && set +a
mvn spring-boot:run
```

Flyway applies `V1__init_foundation.sql` automatically at startup, and Hibernate validates the schema (`ddl-auto: validate`).

## Verify Health Endpoints

- **Application Health API**:

```sh
curl -i http://localhost:8080/api/v1/health
```

- **Spring Boot Actuator Health**:

```sh
curl -i http://localhost:8080/actuator/health
```
