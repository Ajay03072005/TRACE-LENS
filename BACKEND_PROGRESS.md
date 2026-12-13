# TraceLens Backend Progress

## Phase 0 – Backend Foundation

- **Status**: Complete (automated tests and JAR packaging verified; live PostgreSQL execution pending local DB startup)
- **Migrations**: `V1__init_foundation.sql`

## Phase 1 – Authentication and Authorization

- **Status**: Implemented & unit/security tested (live PostgreSQL + end-to-end HTTP verification pending local PostgreSQL/Docker Desktop startup)
- **Architecture**: Modular Monolith (`com.tracelens`)
- **Database Migration**: `V2__auth_and_users.sql` (`organizations`, `roles` seeded with `ADMIN`/`ENGINEER`/`VIEWER`, `users`, `user_roles`, `refresh_tokens`, `password_reset_tokens`)

### Completed Features

- [x] Organization-scoped registration (`POST /api/v1/auth/register`) with `@StrongPassword`, duplicate email prevention, BCrypt hashing, `ACTIVE` status, and initial `ADMIN` role assignment
- [x] Email/password login (`POST /api/v1/auth/login`) via Spring Security `AuthenticationManager`, generic invalid-credentials error, disabled-account handling, and fixed-window brute-force rate limiting (`LoginRateLimiterService`)
- [x] Stateless HS256 JWT access tokens (`JwtTokenProvider`, `JwtAuthenticationFilter`) configured via `JWT_SECRET`
- [x] Refresh token rotation & reuse detection (`POST /api/v1/auth/refresh`, `RefreshTokenService`) storing SHA-256 hashes and revoking the token family on reuse
- [x] Logout (`POST /api/v1/auth/logout`) revoking the refresh session family and clearing the `HttpOnly` refresh cookie
- [x] Password recovery (`POST /api/v1/auth/forgot-password`, `POST /api/v1/auth/reset-password`) with hashed single-use reset tokens, generic responses, and refresh session revocation
- [x] RBAC (`ADMIN`, `ENGINEER`, `VIEWER`) via `SecurityConfig` and `@PreAuthorize`
- [x] Multi-tenant organization isolation (`OrganizationAccessValidator`)
- [x] User profile & admin user management (`/api/v1/users/me`, `/api/v1/users/me/change-password`, `/api/v1/users`, `/api/v1/users/{id}`, `/api/v1/users/{id}/role`, `/api/v1/users/{id}/status`) with last-admin and self-deactivation safeguards
- [x] React frontend integration (`AuthContext`, `LoginPage`, `RegisterPage`, `ForgotPasswordPage`, `ResetPasswordPage`, `UsersPage`, `SettingsPage` profile/password updates, protected routes, role-based navigation, `HttpOnly` cookie transport + in-memory access token)

### Test & Build Results

- **Backend (`mvn clean test package`)**: 46/46 tests passed (`GlobalExceptionHandlerTest`: 3, `PaginationUtilsTest`: 2, `AuthControllerTest`: 8, `HealthControllerTest`: 4, `UserControllerSecurityTest`: 6, `JwtTokenProviderTest`: 4, `AuthServiceTest`: 5, `PasswordResetServiceTest`: 5, `RefreshTokenServiceTest`: 4, `UserServiceTest`: 5), `BUILD SUCCESS`
- **Frontend (`npm run lint && npm run build`)**: 0 lint errors (3 warnings), `vite build` succeeded

### Known Issues & Pending Work

- Live PostgreSQL connectivity, Flyway `V1` + `V2` execution against PostgreSQL 16, and live Postman/Swagger/browser end-to-end API checks are pending because no PostgreSQL service is installed locally and Docker Desktop (`com.docker.service`) is stopped in this environment.
- Password reset email delivery uses `LoggingPasswordResetNotifier` (logs only non-secret user ID and expiry); wire an SMTP/email provider before production email delivery.
- Rate limiting (`LoginRateLimiterService`) is currently single-instance in-memory; back with Redis or shared store if horizontally scaling.
- Phase 2+ modules (application catalog, telemetry ingestion, incident detection, AI RCA) are not started.
