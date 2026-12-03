# Authentication — JWT + Spring Security component

This folder is a standalone source component. It is **not** a second Maven project:
`backend/pom.xml` adds `../authentication/src/main/java` through
`build-helper-maven-plugin`, so the security code compiles into the single backend jar.

Keeping it separate lets one team member own login, tokens and route protection without
touching the ingestion or ledger packages.

## Files

```
authentication/
├── README.md
└── src/main/java/com/munimai/authentication/
    ├── config/
    │   ├── AuthProperties.java        # munimai.auth.* binding
    │   ├── AuthBootstrap.java         # seeds the demo owner on first start
    │   └── SecurityConfig.java        # stateless filter chain, CORS, public routes
    ├── domain/
    │   ├── AppUser.java
    │   └── UserRole.java              # OWNER, ADMIN, STAFF
    ├── repository/
    │   └── AppUserRepository.java
    ├── security/
    │   ├── JwtAuthenticationFilter.java
    │   ├── RestAuthenticationEntryPoint.java
    │   └── RestAccessDeniedHandler.java
    ├── service/
    │   └── JwtService.java            # HMAC-SHA256 issue/verify, no external JWT lib
    └── web/
        ├── AuthController.java        # POST /api/auth/login, GET /api/auth/me
        └── AuthDtos.java
```

## Token model

- **Algorithm:** HMAC-SHA256 over a compact `header.payload.signature` string.
- **Claims:** subject (username), user id, display name, role, issuer, issued-at, expiry.
- **Transport:** `Authorization: Bearer <token>`.
- **Storage:** stateless — no server session. The demo UI keeps the token in
  `localStorage`; production deployments should prefer an HttpOnly cookie or a hardened
  token strategy.
- **Default TTL:** 8 hours (`munimai.auth.ttl-minutes`, default `480`).

`JwtAuthenticationFilter` validates the signature and expiry, loads the user, and sets an
`Authentication` with `ROLE_<role>` authorities. Invalid or expired tokens are ignored and
the request falls through to the entry point, which returns a JSON `401`.

## Route policy

Public:

- `/`, `/index.html`, `/app.js`, `/styles.css`, `/favicon.svg`
- `/api/auth/login`
- `/api/health`
- `/api/webhooks/**` (Meta cannot send a dashboard JWT)
- `/h2-console/**` (demo only)
- `/error`

Everything under `/api/**` else requires a valid token. Method-level rules use
`@EnableMethodSecurity`; contact creation is restricted to `OWNER`/`ADMIN`.

CSRF is disabled because the API is stateless and token-based. CORS allows any origin
pattern for the demo with credentials off.

## Bootstrap user

`AuthBootstrap` runs after startup and creates the owner only when the user table is
empty:

| Username | Password | Role |
|---|---|---|
| `owner` | `munimai123` | OWNER |

Override or disable it:

```powershell
$env:MUNIMAI_AUTH_BOOTSTRAP_USERNAME = "shop"
$env:MUNIMAI_AUTH_BOOTSTRAP_PASSWORD = "use-a-real-secret"
$env:MUNIMAI_AUTH_BOOTSTRAP_ENABLED  = "false"
$env:MUNIMAI_AUTH_SECRET             = "at-least-32-random-characters"
```

`MUNIMAI_AUTH_SECRET` has a development default. **Change it before any shared or public
deployment**, and disable bootstrap once real users are provisioned.

## Endpoints

| Method | Path | Auth | Response |
|---|---|---|---|
| `POST` | `/api/auth/login` | public | `{token, tokenType, expiresAt, user}` |
| `GET` | `/api/auth/me` | bearer | current `user` |

```powershell
$login = Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/auth/login `
  -ContentType "application/json" `
  -Body '{"username":"owner","password":"munimai123"}'
Invoke-RestMethod -Uri http://localhost:8080/api/dashboard `
  -Headers @{ Authorization = "Bearer $($login.token)" }
```

## Rules for this component

1. Depend only on `com.munimai.common` (`ApiError`, exceptions). Do not import ingestion,
   ledger or contact packages.
2. Do not add a second `SecurityFilterChain`. Extend the existing one.
3. Password hashing is BCrypt via the `PasswordEncoder` bean; never store plaintext.
4. Keep the public-route list explicit. Adding a new static asset means adding its path
   to `SecurityConfig`.
5. The backend excludes Spring Boot's `UserDetailsServiceAutoConfiguration`, so there is
   no generated in-memory user — authentication is exclusively JWT + `AppUserRepository`.
