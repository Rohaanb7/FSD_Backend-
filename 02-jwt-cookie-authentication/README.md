# Spring Boot JWT Authentication with HttpOnly Cookies

Java 17, Spring Boot 3.4.5, Spring Security 6, MongoDB, JJWT 0.12.6.

## Run
- Start MongoDB.
- Set `JWT_SECRET` to a private Base64-encoded 256-bit secret for anything beyond local development (`openssl rand -base64 32`).
- Run `mvn spring-boot:run`.
- API base URL: `http://localhost:8080`.

Environment variables:
- `MONGODB_URI`
- `JWT_SECRET`
- `JWT_ACCESS_EXPIRATION_MS` (default 15 minutes)
- `JWT_REFRESH_EXPIRATION_MS` (default 7 days)
- `COOKIE_SECURE` (false for local HTTP; true for HTTPS)
- `COOKIE_SAME_SITE` (Lax by default; use None only with HTTPS and a deliberate cross-site deployment)
- `FRONTEND_ORIGIN` (exact origin, default http://localhost:5173)

## Browser flow
1. GET `/api/auth/csrf` with `credentials: "include"`. Read the returned token and headerName.
2. POST `/api/auth/register` or `/api/auth/login` with `credentials: "include"` and the CSRF header.
3. The server sets `ACCESS_TOKEN` and `REFRESH_TOKEN` as HttpOnly cookies. Tokens are not returned in JSON.
4. Call protected APIs with `credentials: "include"`. The browser sends the access cookie automatically.
5. POST `/api/auth/refresh` with credentials and CSRF header. The refresh cookie is sent automatically.
6. POST `/api/auth/logout` with credentials and CSRF header. Both auth cookies are cleared.

The CSRF token is not a JWT and does not authenticate a user. It is intentionally available to frontend JavaScript so the frontend can echo it in `X-XSRF-TOKEN`. The access and refresh JWT cookies remain HttpOnly.

## Endpoints
- GET `/api/auth/csrf`
- POST `/api/auth/register`
- POST `/api/auth/login`
- POST `/api/auth/refresh`
- POST `/api/auth/logout`
- GET `/api/users/profile` (authenticated)
- GET `/api/users/dashboard` (USER or ADMIN)
- GET `/api/admin/dashboard` (ADMIN)
- GET `/api/admin/users` (ADMIN)
- POST `/api/admin/users` (ADMIN)
- PUT `/api/admin/users/{id}/roles` (ADMIN)

## Example browser fetch
```js
const csrfResponse = await fetch("http://localhost:8080/api/auth/csrf", {
  credentials: "include"
});
const { data: { token, headerName } } = await csrfResponse.json();

await fetch("http://localhost:8080/api/auth/login", {
  method: "POST",
  credentials: "include",
  headers: {
    "Content-Type": "application/json",
    [headerName]: token
  },
  body: JSON.stringify({
    email: "john@example.com",
    password: "John@12345"
  })
});

// No token extraction or localStorage/sessionStorage.
// The browser stores and sends HttpOnly cookies.
const profile = await fetch("http://localhost:8080/api/users/profile", {
  credentials: "include"
});
```

## Security notes
- Auth JWTs are HttpOnly, SameSite=Lax by default, and Secure is configurable. Enable Secure in HTTPS deployments.
- CSRF protection is enabled using CookieCsrfTokenRepository. Fetch a CSRF token and echo it in the configured request header for unsafe methods.
- CORS allows one exact frontend origin and credentials; configure the production origin explicitly.
- This teaching sample's refresh JWT is stateless. For production, persist hashed refresh-token identifiers, rotate them, detect reuse and revoke on logout. In this sample logout clears browser cookies but cannot revoke a copied refresh token.
- Configure TLS, rate limiting, audit logging, key rotation, and robust account lifecycle controls before production.

## Package layout
Same layer order as the approval-workflow guide (`com.example.jwtauth`):

| Package | Classes |
|---|---|
| `model/enums` | Role |
| `model` | User |
| `dto/auth` | RegisterRequest, LoginRequest, RefreshRequest |
| `dto/user` | ProfileResponse, UserSummaryResponse, UserDashboardResponse |
| `dto/admin` | AdminDashboardResponse, CreateUserRequest, UpdateRolesRequest |
| `dto/common` | ApiResponse, ApiErrorResponse |
| `exception` | GlobalExceptionHandler |
| `repository` | UserRepository |
| `config` | OpenApiConfig, AdminInitializer |
| `mapper` | UserMapper |
| `security` | JwtService, AuthTokens, AuthCookieService, JwtAuthenticationFilter, CustomUserDetailsService, SecurityConfig |
| `service` | AuthService, UserService |
| `controller` | AuthController, CsrfController, UserController, AdminController |

## Swagger UI
Open http://localhost:8080/swagger-ui.html (OpenAPI JSON: `/v3/api-docs`).
1. Run `GET /api/auth/csrf`.
2. Run `POST /api/auth/login`; the browser stores the HttpOnly cookies.
3. Run the protected endpoints. The cookie is sent automatically and Swagger UI adds `X-XSRF-TOKEN`.

## Role-based access
| Endpoint | USER | ADMIN |
|---|---|---|
| `GET /api/users/profile` | yes | yes |
| `GET /api/users/dashboard` | yes | yes |
| `GET /api/admin/dashboard` | 403 | yes |
| `GET /api/admin/users` | 403 | yes |
| `POST /api/admin/users` | 403 | yes |
| `PUT /api/admin/users/{id}/roles` | 403 | yes |

Registration always gives `USER`. Roles are read from MongoDB on every request, so a role change applies to the next request.

## Admin accounts
- Public `POST /api/auth/register` always creates a **USER**. Nobody can make themselves ADMIN.
- At start-up, `AdminInitializer` creates the first ADMIN if the database has none:
  `admin@example.com` / `Admin@12345` by default. Set `ADMIN_NAME`, `ADMIN_EMAIL` and `ADMIN_PASSWORD` for anything beyond local development.
- An ADMIN creates more users or admins with `POST /api/admin/users`:
  `{ "name": "Priya", "email": "priya@example.com", "password": "Priya@12345", "roles": ["ADMIN"] }`

## Response format
Every success: `{ "success": true, "message": "...", "data": { ... }, "timestamp": "..." }`

Every error (validation, 401, 403, 404, 409, 500 ...):
`{ "success": false, "message": "...", "status": 400, "path": "/api/...", "timestamp": "...", "errors": { "field": "message" } }`
