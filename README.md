# FSD Backend — Spring Boot JWT Authentication & MongoDB

This repository contains both Spring Boot 3.4.5 + Spring Security 6 + MongoDB JWT backend implementations built with Java 17, JJWT 0.12.6, and OpenAPI/Swagger UI:

1. **[01-jwt-authentication](./01-jwt-authentication)** — Stateless JWT **Bearer Token** authentication (`Authorization: Bearer <token>`).
2. **[02-jwt-cookie-authentication](./02-jwt-cookie-authentication)** — Stateless JWT authentication stored in **HttpOnly cookies** (`ACCESS_TOKEN`, `REFRESH_TOKEN`) with **CSRF protection** (`X-XSRF-TOKEN`) and credentialed CORS.

## Prerequisites
- JDK 17+
- Maven 3.6+
- MongoDB running locally on port `27017` (or provide `MONGODB_URI` for MongoDB Atlas)

## Environment Variables
Do **not** commit credentials or production secrets to version control. Configure them via environment variables:

| Variable | Purpose | Default (local dev) |
|---|---|---|
| `MONGODB_URI` | MongoDB connection string | `mongodb://localhost:27017/jwt_auth_db` / `jwt_cookie_auth_db` |
| `JWT_SECRET` | Base64-encoded 256-bit+ HS256 secret | Dev-only fallback |
| `JWT_ACCESS_EXPIRATION_MS` | Access token lifetime (ms) | `900000` (15 min) |
| `JWT_REFRESH_EXPIRATION_MS` | Refresh token lifetime (ms) | `604800000` (7 days) |
| `ADMIN_NAME` | Startup default admin name | `Administrator` |
| `ADMIN_EMAIL` | Startup default admin email | `admin@example.com` |
| `ADMIN_PASSWORD` | Startup default admin password | `Admin@12345` |
| `COOKIE_SECURE` | Cookie project only (`true` for HTTPS) | `false` |
| `COOKIE_SAME_SITE` | Cookie project only (`Lax` or `None`) | `Lax` |
| `FRONTEND_ORIGIN` | Cookie project CORS origin | `http://localhost:5173` |

## Quick Start

### Run Project 1 (Bearer Token)
```bash
mvn -f 01-jwt-authentication/pom.xml spring-boot:run
```

### Run Project 2 (HttpOnly Cookie + CSRF)
```bash
mvn -f 02-jwt-cookie-authentication/pom.xml spring-boot:run
```

Swagger UI for whichever service is running: `http://localhost:8080/swagger-ui.html`
