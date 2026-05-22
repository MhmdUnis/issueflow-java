# IssueFlow — Design Document

---

## 1. Overview

IssueFlow is a RESTful backend API for a lightweight project and issue tracking platform. It manages users, projects, tickets, and comments, with supporting concerns around authentication, audit history, file attachments, bulk data operations, and automated background behaviors.

**Tech stack (fixed by the assignment):**
- Java 21
- Spring Boot 3.4.2
- Spring Data JPA / Hibernate
- PostgreSQL (via Docker)
- H2 (test environment)
- Maven (mvnw wrapper)

**What the system does:**
- Maintains a registry of users with two roles: ADMIN and DEVELOPER
- Organizes work into projects, each owned by a user
- Tracks tickets (issues) within projects through a fixed lifecycle
- Supports comments on tickets with @mention associations
- Automatically escalates ticket priority when deadlines pass
- Automatically assigns tickets to the least-loaded developer
- Keeps an append-only audit log of every state-changing action
- Allows bulk ticket export and import via CSV
- Supports soft delete and restore for tickets and projects

**What the system does not do:**
- No frontend — backend API only
- No email or push notifications — mentions are retrievable via API only
- No project membership management — all DEVELOPERs are system-wide
- No hard delete for tickets or projects
- No attachment download or listing endpoint

---

## 2. Goals & Non-Goals

### Goals

1. **Correctness against the API contract** — every endpoint in `README.md` is implemented exactly as specified: same path, same request body, same response shape.
2. **Data integrity** — invalid values never enter the system; all constraints (status transitions, enum values, DONE immutability, dependency blocking) are enforced at the service layer.
3. **Concurrency safety** — two users acting on the same ticket or comment at the same time produce a clear 409 conflict, not silent data corruption.
4. **Complete audit trail** — every state-changing action, whether user-initiated or system-initiated, is recorded and queryable.
5. **Automated background behaviors** — priority escalation runs every hour without manual intervention; unassigned tickets are auto-assigned at creation time.
6. **Secure by default** — all endpoints except `POST /auth/login` require a valid JWT; passwords are never stored in plain text or exposed in responses.
7. **Runnable from scratch** — anyone following `run.md` can start the database, build the project, run the app, and run the tests with no prior setup knowledge.

### Non-Goals

1. **Frontend or UI** — out of scope entirely.
2. **External notifications** — no email, SMS, or push. Mentions are persisted and retrievable via API only.
3. **Project membership management** — no endpoints to add or remove users from a project. All DEVELOPERs are candidates system-wide.
4. **Hard delete** — tickets and projects are never permanently deleted through the API.
5. **Attachment download or listing** — only upload and delete are defined by the spec.
6. **Pagination on standard list endpoints** — only the mentions endpoint defines pagination; others return full lists.
7. **Rate limiting, CORS, or observability** — not required by the spec.

---

## 3. Domain Model

### 3.1 Entities

**User**
The identity behind all actions in the system. Has a role (ADMIN or DEVELOPER). Every ticket assignment, comment, and project ownership traces back to a user.

**Project**
The top-level container for tickets. Has exactly one owner (a User). No membership concept — all DEVELOPERs in the system are candidates for auto-assignment within any project.

**Ticket**
The core work item. Belongs to exactly one Project. Optionally assigned to one User (DEVELOPER). Has a fixed lifecycle: `TODO → IN_PROGRESS → IN_REVIEW → DONE`. Cannot move backward. Cannot be updated once DONE. Carries an optional `dueDate` and an `isOverdue` flag managed by the escalation scheduler.

**Comment**
Attached to exactly one Ticket. Authored by one User. Content may contain `@username` mentions. Immutable authorship — only content can be updated.

**Mention**
An association between a Comment and a User. Created when `@username` is parsed from comment content. Re-evaluated on every comment update. Belongs to one Comment, references one User.

**TicketDependency**
A directional relationship between two Tickets: one ticket is blocked by another. Both tickets must belong to the same Project. A ticket with unresolved (non-DONE) blockers cannot transition to DONE.

**Attachment**
A file attached to a Ticket. Stores filename, content type, and file path on the local filesystem. Max 10MB. Allowed types: image/png, image/jpeg, application/pdf, text/plain.

**AuditLog**
An append-only record of every state-changing action in the system. Records the action type, the entity affected, who performed it (a User or SYSTEM), and a timestamp. Never updated or deleted.

### 3.2 Relationships

```
User ──< Project            (one user owns many projects)
User ──< Ticket             (one user is assigned many tickets)
Project ──< Ticket          (one project contains many tickets)
Ticket ──< Comment          (one ticket has many comments)
User ──< Comment            (one user authors many comments)
Comment ──< Mention         (one comment has many mentions)
User ──< Mention            (one user is mentioned in many comments)
Ticket ──< Attachment       (one ticket has many attachments)
Ticket ──< TicketDependency (one ticket blocks or is blocked by many tickets)
```

### 3.3 Key Constraints (domain level)

- A ticket's status moves forward only: `TODO → IN_PROGRESS → IN_REVIEW → DONE`
- A ticket cannot be updated once its status is `DONE`
- A ticket cannot transition to `DONE` if it has any blocker tickets that are not `DONE`
- Both tickets in a dependency must belong to the same project
- Only users with role `DEVELOPER` are candidates for auto-assignment
- Mentions are re-evaluated on every comment update — added or removed accordingly
- Escalation only applies to tickets with a `dueDate` set
- A CRITICAL ticket is never escalated further

---

## 4. API Contract Summary

Source of truth is `README.md`. This section summarizes all endpoints grouped by domain, with notes on constraints or behaviors that affect the contract beyond simple CRUD.

### 4.1 Users

| Method | Path | Notes |
|--------|------|-------|
| GET | `/users` | Returns all users |
| GET | `/users/:userId` | 404 if not found |
| POST | `/users` | Accepts password (BCrypt hashed); never returns password |
| POST | `/users/update/:userId` | Updates fullName and/or role only |
| DELETE | `/users/:userId` | Hard delete |

### 4.2 Authentication

| Method | Path | Notes |
|--------|------|-------|
| POST | `/auth/login` | Only unprotected endpoint; returns signed JWT |
| POST | `/auth/logout` | Invalidates token via server-side deny-list |
| GET | `/auth/me` | Returns profile of the authenticated user |

### 4.3 Projects

| Method | Path | Notes |
|--------|------|-------|
| GET | `/projects` | Excludes soft-deleted records |
| GET | `/projects/:projectId` | 404 if not found or soft-deleted |
| POST | `/projects` | `ownerId` must reference a valid user |
| PATCH | `/projects/:projectId` | Updates name and/or description only |
| DELETE | `/projects/:projectId` | Soft delete |
| GET | `/projects/deleted` | ADMIN only; lists soft-deleted projects |
| POST | `/projects/:projectId/restore` | ADMIN only; restores a soft-deleted project |
| GET | `/projects/:projectId/workload` | Returns all DEVELOPERs with their open ticket count |

### 4.4 Tickets

| Method | Path | Notes |
|--------|------|-------|
| GET | `/tickets?projectId=:id` | Excludes soft-deleted; requires projectId |
| GET | `/tickets/:ticketId` | 404 if not found or soft-deleted |
| POST | `/tickets` | Triggers auto-assignment if assigneeId absent |
| PATCH | `/tickets/:ticketId` | Blocked if status is DONE; forward-only status; optimistic locking |
| DELETE | `/tickets/:ticketId` | Soft delete |
| GET | `/tickets/deleted?projectId=:id` | ADMIN only |
| POST | `/tickets/:ticketId/restore` | ADMIN only |
| GET | `/tickets/export?projectId=:id` | Returns CSV file |
| POST | `/tickets/import` | Multipart: file + projectId; returns created/failed/errors summary |

### 4.5 Comments

| Method | Path | Notes |
|--------|------|-------|
| GET | `/tickets/:ticketId/comments` | Includes mentionedUsers in each comment |
| POST | `/tickets/:ticketId/comments` | Parses @mentions from content |
| PATCH | `/tickets/:ticketId/comments/:commentId` | Re-evaluates mentions; optimistic locking |
| DELETE | `/tickets/:ticketId/comments/:commentId` | Hard delete |

### 4.6 Audit Log

| Method | Path | Notes |
|--------|------|-------|
| GET | `/audit-logs` | Filterable by: entityType, entityId, action, actor |

### 4.7 Ticket Dependencies

| Method | Path | Notes |
|--------|------|-------|
| POST | `/tickets/:ticketId/dependencies` | Body: `{ "blockedBy": id }`; both tickets must be in same project |
| GET | `/tickets/:ticketId/dependencies` | Returns all tickets blocking this ticket |
| DELETE | `/tickets/:ticketId/dependencies/:blockerId` | Removes the dependency |

### 4.8 Attachments

| Method | Path | Notes |
|--------|------|-------|
| POST | `/tickets/:ticketId/attachments` | Multipart file; max 10MB; allowed MIME types only |
| DELETE | `/tickets/:ticketId/attachments/:attachmentId` | Removes file and DB record |

### 4.9 Mentions

| Method | Path | Notes |
|--------|------|-------|
| GET | `/users/:userId/mentions` | Returns comments mentioning this user, newest first; supports page/pageSize |

### 4.10 Behaviors triggered by endpoints

| Trigger | Behavior |
|---------|----------|
| `POST /tickets` with no `assigneeId` | Auto-assigns to least-loaded DEVELOPER; recorded in audit log as SYSTEM / AUTO_ASSIGN |
| `PATCH /tickets/:id` with `priority` field | Clears `isOverdue`, resets escalation cycle |
| `POST /tickets/:id/comments` or `PATCH` | Parses and persists @mentions from content |
| Scheduler (every hour) | Escalates priority of overdue tickets; sets `isOverdue` when CRITICAL |

---

## 5. Data Model

### 5.1 users

| Column | Type | Constraints |
|--------|------|-------------|
| id | bigint | PK, auto-generated |
| username | varchar | NOT NULL, UNIQUE |
| email | varchar | NOT NULL, UNIQUE |
| full_name | varchar | NOT NULL |
| role | varchar | NOT NULL, enum: ADMIN, DEVELOPER |
| password_hash | varchar | NOT NULL, never exposed in responses |
| created_at | timestamp | NOT NULL, set on insert |
| updated_at | timestamp | NOT NULL, set on update |

### 5.2 projects

| Column | Type | Constraints |
|--------|------|-------------|
| id | bigint | PK, auto-generated |
| name | varchar | NOT NULL |
| description | varchar | nullable |
| owner_id | bigint | FK → users.id, NOT NULL |
| deleted | boolean | NOT NULL, default false |
| created_at | timestamp | NOT NULL |
| updated_at | timestamp | NOT NULL |

### 5.3 tickets

| Column | Type | Constraints |
|--------|------|-------------|
| id | bigint | PK, auto-generated |
| title | varchar | NOT NULL |
| description | varchar | nullable |
| status | varchar | NOT NULL, enum: TODO, IN_PROGRESS, IN_REVIEW, DONE |
| priority | varchar | NOT NULL, enum: LOW, MEDIUM, HIGH, CRITICAL |
| type | varchar | NOT NULL, enum: BUG, FEATURE, TECHNICAL |
| project_id | bigint | FK → projects.id, NOT NULL |
| assignee_id | bigint | FK → users.id, nullable |
| due_date | timestamp | nullable |
| is_overdue | boolean | NOT NULL, default false |
| deleted | boolean | NOT NULL, default false |
| version | bigint | NOT NULL, default 0 — optimistic locking |
| created_at | timestamp | NOT NULL |
| updated_at | timestamp | NOT NULL |

### 5.4 comments

| Column | Type | Constraints |
|--------|------|-------------|
| id | bigint | PK, auto-generated |
| ticket_id | bigint | FK → tickets.id, NOT NULL |
| author_id | bigint | FK → users.id, NOT NULL |
| content | text | NOT NULL |
| version | bigint | NOT NULL, default 0 — optimistic locking |
| created_at | timestamp | NOT NULL |
| updated_at | timestamp | NOT NULL |

### 5.5 mentions

| Column | Type | Constraints |
|--------|------|-------------|
| id | bigint | PK, auto-generated |
| comment_id | bigint | FK → comments.id, NOT NULL |
| user_id | bigint | FK → users.id, NOT NULL |
| created_at | timestamp | NOT NULL |

Unique constraint on (comment_id, user_id).

### 5.6 ticket_dependencies

| Column | Type | Constraints |
|--------|------|-------------|
| ticket_id | bigint | FK → tickets.id, NOT NULL |
| blocker_id | bigint | FK → tickets.id, NOT NULL |

Composite PK on (ticket_id, blocker_id). ticket_id ≠ blocker_id enforced at service layer.

### 5.7 attachments

| Column | Type | Constraints |
|--------|------|-------------|
| id | bigint | PK, auto-generated |
| ticket_id | bigint | FK → tickets.id, NOT NULL |
| filename | varchar | NOT NULL |
| content_type | varchar | NOT NULL |
| file_path | varchar | NOT NULL |
| created_at | timestamp | NOT NULL |

### 5.8 audit_logs

| Column | Type | Constraints |
|--------|------|-------------|
| id | bigint | PK, auto-generated |
| action | varchar | NOT NULL — e.g. CREATE, UPDATE, DELETE, AUTO_ASSIGN, ESCALATE |
| entity_type | varchar | NOT NULL — e.g. TICKET, PROJECT, USER, COMMENT |
| entity_id | bigint | NOT NULL |
| performed_by | bigint | FK → users.id, nullable — null when actor is SYSTEM |
| actor | varchar | NOT NULL — USER or SYSTEM |
| timestamp | timestamp | NOT NULL |

Append-only — no updates, no deletes.

### 5.9 token_denylist

| Column | Type | Constraints |
|--------|------|-------------|
| id | bigint | PK, auto-generated |
| token | varchar | NOT NULL, UNIQUE |
| expires_at | timestamp | NOT NULL |

Used to invalidate JWT tokens on logout. Expired entries can be periodically cleaned up.

---

## 6. Cross-Cutting Concerns

### 6.1 Authentication & Authorization

**Authentication**
- All endpoints except `POST /auth/login` require a valid JWT in the `Authorization: Bearer <token>` header
- On login: credentials verified against BCrypt hash, JWT signed and returned with `expiresIn: 3600`
- On logout: token added to `token_denylist` table; every subsequent request checks the denylist before proceeding
- On `GET /auth/me`: returns the profile of the user extracted from the JWT
- First ADMIN user seeded via `data.sql` at application startup

**Authorization**
Spec-strict — only two explicit role restrictions:
- `GET /tickets/deleted`, `GET /projects/deleted` — ADMIN only
- `POST /tickets/:id/restore`, `POST /projects/:id/restore` — ADMIN only

All other endpoints are accessible to any authenticated user regardless of role.

### 6.2 Validation & Error Handling

**Input validation**
- All request bodies validated via Spring `@Valid` and Bean Validation annotations
- Enum fields (status, priority, type, role) reject any value not in the defined set
- Required fields reject null or blank values
- FK references (projectId, assigneeId, ownerId) validated at service layer — 404 if referenced entity does not exist or is soft-deleted

**Error response shape**
```json
{
  "status": 400,
  "error": "Bad Request",
  "message": "...",
  "timestamp": "..."
}
```

**HTTP status codes**

| Situation | Status |
|-----------|--------|
| Successful operation | 200 OK |
| Resource not found | 404 Not Found |
| Validation failure | 400 Bad Request |
| Duplicate unique field | 409 Conflict |
| Optimistic lock conflict | 409 Conflict |
| Unauthorized (no/invalid token) | 401 Unauthorized |
| Forbidden (wrong role) | 403 Forbidden |
| Business rule violation | 422 Unprocessable Entity |

Single `@ControllerAdvice` class handles all exceptions and maps them to the consistent error shape.

### 6.3 Concurrency

- Tickets and comments carry a `version` column (JPA `@Version`)
- Every PATCH request must succeed against the current version; a stale version returns 409 Conflict
- The escalation scheduler updates tickets within its own transaction — no version conflict with concurrent user PATCHes

### 6.4 Audit Logging

- Every state-changing action is recorded after it succeeds
- Read operations (GET) are never logged
- User-initiated actions: recorded at service layer with `actor = USER`, `performed_by = userId`
- System-initiated actions: recorded with `actor = SYSTEM`, `performed_by = null`
- Filterable by: `entityType`, `entityId`, `action`, `actor`
- Audit log rows are never updated or deleted

### 6.5 Soft Delete

- Tickets and projects carry a `deleted` boolean column, default false
- All standard list and fetch endpoints filter out `deleted = true` rows
- DELETE endpoints set `deleted = true` — no row is ever removed from the DB
- Restore endpoints set `deleted = false` — ADMIN only
- `/deleted` endpoints return only `deleted = true` rows — ADMIN only
- User deletion is hard delete — spec soft-deletes tickets and projects only

### 6.6 Scheduled Jobs

**Priority Escalation — runs every hour via `@Scheduled`**
1. Query all tickets where `dueDate < now()` and `status != DONE` and `deleted = false`
2. For each ticket where `priority != CRITICAL`: promote priority one level
3. For each ticket now at CRITICAL and still overdue: set `is_overdue = true`
4. Record each change in audit log with `actor = SYSTEM`, `action = ESCALATE`
5. Idempotent — CRITICAL tickets are never escalated further

---

## 7. Extended Features

### 7.1 Audit Log
- Covered fully in section 6.4
- Endpoint: `GET /audit-logs` with optional query params: `entityType`, `entityId`, `action`, `actor`
- Response includes: id, action, entityType, entityId, performedBy, actor, timestamp

### 7.2 Ticket Dependencies
- A ticket can be blocked by one or more other tickets
- Both tickets must exist and belong to the same project — validated at service layer
- A ticket cannot transition to DONE if any of its blockers have a status other than DONE
- The dependency is directional: ticket X is blocked by ticket Y
- No circular dependency detection is required by the spec

### 7.3 Attachment Management
- Files stored on local filesystem under `./uploads/`
- DB row stores: filename, content type, file path, ticket reference
- Validation at upload:
  - Size: reject if > 10MB
  - MIME type: reject if not image/png, image/jpeg, application/pdf, or text/plain
- No listing or download endpoint — spec does not define them

### 7.4 Ticket Export & Import

**Export**
- `GET /tickets/export?projectId=:id`
- Returns a CSV file (Content-Type: text/csv)
- Fields: id, title, description, status, priority, type, assigneeId
- Uses Apache Commons CSV (already on classpath) to handle embedded commas and quotes

**Import**
- `POST /tickets/import` — multipart/form-data: `file` (CSV) + `projectId` (form field)
- Row schema: title, description, status, priority, type, assigneeId (id is ignored — generated by system)
- Each row processed independently — partial success is allowed
- Returns: `{ "created": n, "failed": n, "errors": [ "row 3: invalid status 'CLOSED'" ] }`
- Uses Apache Commons CSV for parsing

### 7.5 Soft Delete
- Covered fully in section 6.5
- Tickets: `GET /tickets/deleted?projectId=:id`, `POST /tickets/:id/restore`
- Projects: `GET /projects/deleted`, `POST /projects/:id/restore`
- Both operations ADMIN only

### 7.6 @Mention Mechanism
- On comment create or update: parse `@username` tokens from content (case-insensitive)
- For each matched username: look up user, create a mention row linking comment → user
- On update: diff old and new mention sets — insert new, delete removed
- Unknown usernames (no matching user) are silently ignored — stored as literal text only
- `GET /users/:userId/mentions`: returns comments mentioning the user, newest first, with pagination
- Every comment response includes `mentionedUsers: [{ id, username, fullName }]`

### 7.7 Auto-Escalation
- Scheduler runs every hour via `@Scheduled(fixedRate = 3600000)`
- Targets: tickets where `dueDate` is set, `dueDate < now()`, `status != DONE`, `deleted = false`
- Escalation ladder: LOW → MEDIUM → HIGH → CRITICAL (one level per run)
- At CRITICAL + overdue: set `is_overdue = true`
- Manual priority change via PATCH: clears `is_overdue`, resets cycle from new priority
- Escalation never modifies `status`
- Each escalation recorded in audit log with `actor = SYSTEM`, `action = ESCALATE`

### 7.8 Auto-Assignment by Workload
- Triggered on `POST /tickets` when `assigneeId` is absent
- Queries all users with `role = DEVELOPER` system-wide
- Workload = count of non-DONE tickets currently assigned to each DEVELOPER
- Assigns to the DEVELOPER with the lowest count
- Tie-break: oldest registration (lowest `created_at`)
- If no DEVELOPERs exist: ticket created with `assigneeId = null`, no error
- Recorded in audit log with `actor = SYSTEM`, `action = AUTO_ASSIGN`
- Not triggered on PATCH — creation only

**Workload endpoint**
- `GET /projects/:projectId/workload`
- Returns all DEVELOPERs in the system with their open ticket count for that project
- Sorted by `openTicketCount` ascending

---

## 8. Testing Strategy

Following Spring Boot testing standards (`spring-boot-starter-test` already on classpath, H2 for test DB).

### 8.1 What to test

**Service layer (unit tests)**
- Status transition validation — forward only, reject backward
- DONE ticket immutability — reject any update
- Dependency blocking — cannot transition to DONE with unresolved blockers
- Auto-assignment logic — least-loaded DEVELOPER selected; tie-break by registration order
- Escalation logic — correct priority promotion; idempotent at CRITICAL; `is_overdue` flag behavior
- @mention parsing — correct extraction, re-evaluation on update, unknown usernames ignored
- Soft delete — deleted records hidden from standard queries
- BCrypt password hashing — raw password never stored

**Controller layer (integration tests with MockMvc)**
- JWT protection — 401 on missing/invalid token
- Role enforcement — 403 on DEVELOPER accessing ADMIN-only endpoints
- Input validation — 400 on missing required fields, invalid enum values
- Optimistic lock conflict — 409 on stale version
- Business rule violations — 422 on backward status, update to DONE ticket
- CSV export — correct content type and field order
- CSV import — correct created/failed/errors summary
- Attachment upload — reject oversized files and disallowed MIME types

### 8.2 What not to test
- Framework behavior (Spring Security filter chain, JPA query execution)
- Read-only GET endpoints beyond basic happy path

---

## 9. Decisions Log

All ambiguities resolved before implementation. Facts, assumptions, and open questions kept separate throughout the design process.

| # | Topic | Decision | Source |
|---|-------|----------|--------|
| 1 | Password on user create | Add `password` field to `POST /users`; store BCrypt hash; never expose in responses | Gap in spec — industry standard |
| 2 | Bootstrap / first user | Seed first ADMIN user via `data.sql` at startup | Gap in spec — Spring Boot best practice |
| 3 | Token invalidation | Server-side deny-list (`token_denylist` table) | Spec offers either/or — best practice |
| 4 | Role restrictions | Spec-strict — only soft-delete listing/restore are ADMIN only | Spec §3.5 |
| 5 | Unprotected endpoints | Only `POST /auth/login` is exempt from JWT | Spec §2.2 |
| 6 | Concurrency mechanism | Optimistic locking via JPA `@Version`; conflict returns 409 | Gap in spec — best practice |
| 7 | Escalation cadence | Every hour via `@Scheduled` | Gap in spec — best practice |
| 8 | Project membership | All DEVELOPERs system-wide; no project-scoped membership | Gap in spec — simplest consistent reading |
| 9 | Attachment storage | Local filesystem `./uploads/`; path stored in DB | Gap in spec — decided with user |
| 10 | Attachment listing/download | Not implemented | Spec does not define these endpoints |
| 11 | Import row schema | Same as export minus `id`: title, description, status, priority, type, assigneeId | Gap in spec — agreed with user |
| 12 | Mention notification | Persistence is the notification; no external channel | Gap in spec — agreed with user |
| 13 | Unknown @mentions | Silently ignored — stored as literal text | Gap in spec — safest default |
| 14 | User deletion | Hard delete | Spec §3.5 specifies soft delete for tickets and projects only |
| 15 | `type` field mutability | Immutable after creation | Spec §2.4 lists updatable fields; type excluded |
| 16 | `isOverdue` clearing | Only manual priority change via PATCH clears it | Spec §3.7 |
| 17 | Circular dependencies | Not detected or prevented | Spec does not require it |
| 18 | Import partial failure | Row-level commit — partial success allowed | Implied by `{ created, failed }` response shape |
