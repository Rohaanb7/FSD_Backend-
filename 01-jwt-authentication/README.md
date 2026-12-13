# Spring Boot JWT Bearer Authentication

A runnable learning project using Java 17, Spring Boot 3.4.5, Spring Security 6, MongoDB and JJWT 0.12.6.

## Requirements
- JDK 17+
- Maven 3.6+
- MongoDB running locally, or a MongoDB Atlas connection string

## Run
1. Start MongoDB.
2. From this directory run:

   ```bash
   mvn spring-boot:run
   ```

3. The API starts at `http://localhost:8080`.

The default JWT secret in `application.properties` is for local development only. Set a private Base64-encoded 256-bit-or-longer secret in `JWT_SECRET` for any shared or deployed environment. You can generate one with:

```bash
openssl rand -base64 32
```

Optional environment variables:
- `MONGODB_URI`
- `JWT_SECRET`
- `JWT_ACCESS_EXPIRATION_MS` (default 900000)
- `JWT_REFRESH_EXPIRATION_MS` (default 604800000)

## API walkthrough

### Register
`POST /api/auth/register`

```json
{
  "name": "John",
  "email": "john@example.com",
  "password": "John@12345"
}
```

Registration always assigns `USER`; clients cannot choose their own role.

### Login
`POST /api/auth/login`

```json
{
  "email": "john@example.com",
  "password": "John@12345"
}
```

Copy `accessToken` and `refreshToken` from the response.

### Call a protected endpoint
`GET /api/users/profile`

Header:
`Authorization: Bearer <accessToken>`

### Refresh
`POST /api/auth/refresh`

```json
{
  "refreshToken": "<refreshToken>"
}
```

### Admin endpoint
`GET /api/admin/dashboard`

A normal USER token receives 403. The default ADMIN is created at start-up via `AdminInitializer`, or you can update a user document in MongoDB:

```javascript
db.users.updateOne(
  { email: "john@example.com" },
  { $set: { roles: ["ADMIN"] } }
)
```

## Notes and production hardening
- Access tokens are short-lived (15 minutes); refresh tokens last 7 days by default.
- This teaching implementation uses stateless refresh tokens. A refresh token remains valid until expiry. Production systems should persist hashed refresh-token identifiers, rotate refresh tokens, detect reuse, and support revocation/logout.
- Use HTTPS, secure secret storage, rate limiting, audit logging, and an explicit CORS allowlist when connecting a browser frontend.
- The local development secret is public in this source tree. Replace it before deployment.
- MongoDB's unique email index is declared with `@Indexed(unique = true)`. Ensure index creation is enabled/managed in your deployment; the registration code also checks for an existing email.

## Package layout
Same layer order as the approval-workflow guide (`com.example.jwtauth`):

| Package | Classes |
|---|---|
| `model/enums` | Role |
| `model` | User |
| `dto/auth` | RegisterRequest, LoginRequest, RefreshRequest, AuthResponse |
| `dto/user` | ProfileResponse, UserSummaryResponse, UserDashboardResponse |
| `dto/admin` | AdminDashboardResponse, CreateUserRequest, UpdateRolesRequest |
| `dto/common` | ApiResponse, ApiErrorResponse |
| `exception` | GlobalExceptionHandler |
| `repository` | UserRepository |
| `config` | OpenApiConfig, AdminInitializer |
| `mapper` | UserMapper |
| `security` | JwtService, JwtAuthenticationFilter, CustomUserDetailsService, SecurityConfig |
| `service` | AuthService, UserService |
| `controller` | AuthController, UserController, AdminController |

## Swagger UI
Open http://localhost:8080/swagger-ui.html (OpenAPI JSON: `/v3/api-docs`).
1. Run `POST /api/auth/login` and copy `accessToken`.
2. Click **Authorize**, paste the token (without `Bearer`) and close.
3. Run the protected endpoints.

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
