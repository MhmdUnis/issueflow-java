# IssueFlow — Setup & Run Guide

## Prerequisites

| Tool | Version | How to verify |
|------|---------|---------------|
| Java | 21+ | `java -version` |
| Docker Desktop | Latest stable | Must be running before starting the database |
| Maven | Bundled | No installation needed — use `./mvnw` wrapper |

> Maven is included via the `mvnw` wrapper. You do not need to install it separately.

---

## Quick Start

### 1. Clone & enter the project

```bash
cd issueflow-java
```

### 2. Start the database

```bash
docker compose up -d
```

This spins up a PostgreSQL container with the following configuration:

| Setting | Value |
|---------|-------|
| Host | `localhost` |
| Port | `5432` |
| Database | `issueflow` |
| Username | `issueflow` |
| Password | `issueflow` |

> If port 5432 is already in use by a local PostgreSQL installation, change the `published` port in `compose.yml` and update `spring.datasource.url` in `application.yaml` to match.

### 3. Build and run the application

```bash
./mvnw spring-boot:run
```

The server starts on **`http://localhost:8080`**.

On first startup, Hibernate creates all tables automatically and a seed admin account is created:

| Field | Value |
|-------|-------|
| username | `admin` |
| password | `admin123` |
| role | `ADMIN` |

### 4. Run the test suite

Tests use an H2 in-memory database — **no Docker required**.

```bash
./mvnw test
```

Expected result: **99 tests, 0 failures, 0 errors**.

### 5. Stop everything

```bash
# Stop the Spring Boot app
Ctrl+C

# Stop and remove the database container
docker compose down
```

---

## Authentication

Every endpoint except `POST /auth/login` requires a valid JWT token.

**Step 1 — Obtain a token:**

```http
POST http://localhost:8080/auth/login
Content-Type: application/json

{
  "username": "admin",
  "password": "admin123"
}
```

**Response:**

```json
{
  "accessToken": "<jwt-token>",
  "tokenType": "Bearer",
  "expiresIn": 3600
}
```

**Step 2 — Include the token in every request:**

```
Authorization: Bearer <jwt-token>
```

> In Postman: open the **Authorization** tab → set type to **Bearer Token** → paste the token.

Tokens expire after **1 hour**. Log in again to get a fresh token.

---

## API Overview

| Domain | Base Path | Notes |
|--------|-----------|-------|
| Authentication | `/auth` | Login, logout, current user |
| Users | `/users` | CRUD + workload info |
| Projects | `/projects` | CRUD, soft delete, restore |
| Tickets | `/tickets` | Full lifecycle management |
| Comments | `/tickets/{id}/comments` | Nested under tickets |
| Dependencies | `/tickets/{id}/dependencies` | Blocker relationships |
| Attachments | `/tickets/{id}/attachments` | File upload/delete |
| Audit Log | `/audit-logs` | Read-only, ADMIN only |
| Mentions | `/users/{id}/mentions` | Comments mentioning a user |
| CSV | `/tickets/export`, `/tickets/import` | Bulk export and import |

Full API contract is documented in `README.md`.

---

## File Attachments

Uploaded files are stored in the `./uploads/` directory, created automatically on first upload.

| Constraint | Value |
|------------|-------|
| Max file size | 10 MB |
| Allowed MIME types | `image/jpeg`, `image/png`, `application/pdf`, `text/plain` |

---

## Troubleshooting

**Port 5432 already in use:**
Change the `published` port in `compose.yml` and update `spring.datasource.url` in `application.yaml` to match.

**`./mvnw: Permission denied`:**
```bash
chmod +x mvnw
```

**Tables not created on startup:**
Ensure Docker is running and the container is healthy before starting the app:
```bash
docker compose ps
```

**JWT token rejected:**
Tokens expire after 1 hour. Re-authenticate via `POST /auth/login` to get a fresh token.
