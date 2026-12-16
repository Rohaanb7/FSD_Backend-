# FSD-19 — Meeting Scheduling Management System (Backend)

A Spring Boot 3.4.5 + Spring Security 6 + MongoDB backend that enables **ORGANIZER** users to schedule meetings and assign **PARTICIPANT** users while strictly preventing overlapping participant time conflicts.

---

## 1. Project Overview

The Meeting Scheduling Management System enforces stateless **JWT authentication via HttpOnly cookies (`accessToken`) + CSRF protection (`X-XSRF-TOKEN`)** (with optional `Authorization: Bearer` fallback), role-based access control, and persistent storage across two MongoDB collections (`users` and `meetings`).

**Critical Business Rule Enforced:**
- A participant **cannot** be scheduled for overlapping meetings (`existing.startTime < new.endTime && new.startTime < existing.endTime` on the same `meetingDate`). Any conflicting assignment returns `409 Conflict` with conflict details and rolls back without partial persistence.

---

## 2. Tech Stack Used

- **Language & Framework**: Java 17+, Spring Boot 3.4.5, Spring Web, Spring Validation
- **Security**: Spring Security 6, JJWT 0.12.6 (HS256), BCrypt password hashing, HttpOnly `accessToken` cookie + `XSRF-TOKEN` / `X-XSRF-TOKEN` CSRF protection
- **Database**: MongoDB (`users` and `meetings` collections via Spring Data MongoDB)
- **API Docs**: Springdoc OpenAPI / Swagger UI 2.8.6 (`/swagger-ui.html`, `/v3/api-docs`)
- **Build & Testing**: Maven Wrapper (`mvnw` / `mvnw.cmd`), JUnit 5 + Spring Boot MockMvc

---

## 3. User Roles & Permissions

| Role | Capabilities |
|---|---|
| `ORGANIZER` | Register & log in; create meetings with date and time range (`endTime > startTime`); list registered `PARTICIPANT` users; assign or remove participants (conflict-checked); view all scheduled meetings |
| `PARTICIPANT` | Register & log in; view only meetings they are invited to (`/api/meetings`, `/api/meetings/my`, `/api/meetings/{id}`); blocked (`403 Forbidden`) from organizer actions or uninvited meetings |

---

## 4. API Endpoints

All mutating requests (`POST`, `DELETE`) require the `X-XSRF-TOKEN` header matching the `XSRF-TOKEN` cookie from `GET /api/auth/csrf` (handled automatically in Swagger UI).

### Health & CSRF
| Method | Endpoint | Access | Description |
|---|---|---|---|
| `GET` | `/`, `/api/health` | Public | Service health check |
| `GET` | `/api/auth/csrf` | Public | Issues `XSRF-TOKEN` cookie and returns `{ headerName, token }` |

### Authentication & Users
| Method | Endpoint | Access | Description |
|---|---|---|---|
| `POST` | `/api/auth/register` | Public | Register user (`name`, `email`, `password`, `role`: `ORGANIZER` or `PARTICIPANT`) |
| `POST` | `/api/auth/login` | Public | Authenticate user and set HttpOnly `accessToken` cookie |
| `POST` | `/api/auth/logout` | Public | Clear `accessToken` cookie (`Max-Age=0`) |
| `GET` | `/api/users/me` | Authenticated | Fetch authenticated user's profile from MongoDB |
| `GET` | `/api/users/participants` | `ORGANIZER` | Paginated list of registered `PARTICIPANT` users |

### Meetings & Participant Scheduling
| Method | Endpoint | Access | Description |
|---|---|---|---|
| `POST` | `/api/meetings` | `ORGANIZER` | Schedule a meeting (`title`, `description`, `meetingDate`, `startTime`, `endTime`, optional `participantIds`) |
| `GET` | `/api/meetings` | Authenticated | `ORGANIZER`: all meetings; `PARTICIPANT`: only invited meetings |
| `GET` | `/api/meetings/my` | `PARTICIPANT` | List meetings the authenticated participant is invited to |
| `GET` | `/api/meetings/{id}` | Authenticated | Get meeting details (`403` if `PARTICIPANT` is not invited) |
| `POST` | `/api/meetings/{id}/participants` | `ORGANIZER` | Assign participants; rejects overlaps with `409 Conflict` |
| `DELETE` | `/api/meetings/{id}/participants/{participantId}` | `ORGANIZER` | Remove a participant from a meeting |

---

## 5. Database Schema (MongoDB Collections)

### `users` collection
| Field | Type | Constraints / Notes |
|---|---|---|
| `id` | `String` (`_id`) | Primary key |
| `name` | `String` | Required |
| `email` | `String` | `@Indexed(unique = true)` (stored lowercase) |
| `passwordHash` | `String` | BCrypt hash (never exposed in DTOs) |
| `role` | `Role` | `ORGANIZER` or `PARTICIPANT` |
| `active` | `Boolean` | Default `true` |
| `createdAt`, `updatedAt`, `lastLoginAt` | `Instant` | ISO-8601 timestamps |

### `meetings` collection
| Field | Type | Constraints / Notes |
|---|---|---|
| `id` | `String` (`_id`) | Primary key |
| `title`, `description` | `String` | Meeting metadata |
| `meetingDate` | `LocalDate` | Compound-indexed with `startTime`, `endTime` |
| `startTime`, `endTime` | `LocalTime` | `endTime > startTime` validated |
| `organizer` | `UserSnapshot` | Embedded `{ userId, name, email }` |
| `participantIds` | `List<String>` | `@Indexed` for fast overlap and invite queries |
| `participants` | `List<ParticipantSnapshot>` | Embedded `{ userId, name, email, assignedAt }` |
| `createdAt`, `updatedAt`, `version` | `Instant`, `Long` | Audit timestamps + `@Version` optimistic lock |

---

## 6. Steps to Run Locally

### Prerequisites
- JDK 17+ (tested on JDK 24)
- MongoDB running locally on `27017` (or set `MONGODB_URI` for MongoDB Atlas)

### Configuration & Start
```bash
cp .env.example .env
# Edit .env with your MONGODB_URI and a private Base64 JWT_SECRET
./mvnw.cmd spring-boot:run
```
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- Run automated tests:
  ```bash
  ./mvnw.cmd test
  ```

---

## 7. Links & Deployment

- **GitHub Repository (Backend)**: https://github.com/Rohaanb7/FSD_Backend-.git
- **GitHub Repository (Frontend)**: https://github.com/Rohaanb7/FSD_Frontend.git
- **Live Frontend URL (Vercel)**: https://fsd-frontend-blush.vercel.app/
- **Live Backend URL (Render)**: https://fsd19-meeting-backend.onrender.com
- **Live Swagger UI**: https://fsd19-meeting-backend.onrender.com/swagger-ui.html
- **Health Check**: https://fsd19-meeting-backend.onrender.com/api/health
- **Deploy Live on Render (Docker / Blueprint)**:
  1. In Render (`https://render.com`), choose **New + -> Web Service** (or **Blueprint** using `render.yaml`) and connect `Rohaanb7/FSD_Backend-` (`main` branch, Runtime: **Docker** via `Dockerfile`).
  2. Set `MONGODB_URI` (MongoDB Atlas connection string, ensuring Network Access allows `0.0.0.0/0`), a private Base64 `JWT_SECRET`, `COOKIE_SECURE=true`, `COOKIE_SAME_SITE=None`, and `FRONTEND_ORIGIN=http://localhost:5173,https://fsd-frontend-blush.vercel.app`.
