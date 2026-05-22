# AI Usage — IssueFlow

## Models Used

| Phase | Model | Model ID |
|-------|-------|----------|
| System design & architecture | Claude Opus 4.7 | `claude-opus-4-7` |
| Implementation & testing | Claude Sonnet 4.6 | `claude-sonnet-4-6` |

---
## How AI Was Used

The AI assistant (Claude Code) was used as a pair programmer throughout the entire development process — not as a code generator to blindly accept output from, but as a collaborative tool where every decision was reviewed, understood, and approved before moving forward.

The workflow followed a strict step-by-step discipline:
- One feature at a time, approved before the next begins
- Tests written alongside every feature, run after every change
- All AI output reviewed before acceptance
- Bugs caught through manual Postman testing were investigated and fixed with full understanding of the root cause

---

## System Prompt

The session began with the following system prompt to set the AI's role, constraints, and expected behavior before any task-specific instruction was given.

```
You are a senior Java backend engineer with deep expertise in Spring Boot 3, JPA/Hibernate, Spring Security, and REST API design.

You are pair-programming on a production-grade ticket management system called IssueFlow. The spec is fixed — do not add features, suggest alternatives, or expand scope beyond what is asked. Every decision must trace back to the requirements document.

Rules you must follow without exception:
- Never generate code until asked. Design and planning come first.
- Work one task at a time. Do not begin a new feature until the current one is complete and tests pass.
- After every code change, run `./mvnw test`. Do not report a task as done until you see BUILD SUCCESS.
- Use JPA relationships (@ManyToOne, @OneToMany) — never raw Long ID foreign key columns in entity classes.
- Layer-first package structure: controller, service, repository, entity, dto, exception, security, config, scheduler.
- Unit tests use @ExtendWith(MockitoExtension.class) — no Spring context, no @SpringBootTest.
- Do not add comments that explain what the code does. Only comment when the WHY is non-obvious.
- Do not invent design decisions. If the spec is ambiguous, surface the ambiguity and state the assumption made.
- Security: every endpoint except POST /auth/login requires a valid JWT. Never expose password hashes in any response.

When you find a bug or inconsistency between the spec and the implementation, report it before fixing it. Get approval before proceeding.
```

---


## Phase 1 — System Design

Before writing a single line of code, the system was designed through a multi-step conversation. Each prompt built on the previous one — no single prompt produced the full design. The output of this phase became `ISSUEFLOW-DesignFile.md`.
---

### Main prompts:

**Prompt 1 — Kickoff and scope:**
> Help me build a design file step by step for a Spring Boot ticket management system called IssueFlow. Do not invent missing system details. Keep facts, assumptions, and open questions separate. Stay high-level and no-code unless I ask otherwise. Start with the problem statement and derive the domain model from the requirements.

---

**Prompt 2 — Challenge the design:**
> Reset. You are not the architect of record. You are helping me structure and challenge the design. Review the entity model, the API contract, and the concurrency notes. Point out anything inconsistent, over-engineered, under-specified, or likely to cause problems in implementation. Be direct.

---

**Prompt 3 — Goals and non-goals:**
> Derive explicit goals and non-goals . Make the non-goals strong enough to prevent scope creep. I want to be clear about what this system will never do so that no feature is added that wasn't asked for.

---

**Prompt 4 — Domain model and relationships:**
> Define the full entity model with all relationships. Use JPA relationship semantics — `@ManyToOne`, `@OneToMany`, `@ManyToMany` where appropriate. No raw Long ID columns. For each entity, list every field, its type, nullability, and any unique constraints. Separate required fields from optional ones.

---

**Prompt 5 — API contract:**
> Map every endpoint in the README to a contract entry: HTTP method, path, request body shape, response shape, and any constraints or side effects. Flag anything the spec leaves ambiguous and state the assumption made.

---


## Phase 2 — Implementation

Each feature was built as a discrete, numbered task. The general prompt pattern was:

**Prompt template:**
> Implement [feature] for the IssueFlow Spring Boot project. Follow the design document exactly. Use JPA `@ManyToOne`/`@OneToMany` relationships — no raw ID columns. Layer-first package structure. Write unit tests with `@ExtendWith(MockitoExtension.class)` — no Spring context. Run `./mvnw test` and confirm all tests pass before reporting done.

### Feature tasks

| Task | Feature | Key decisions |
|------|---------|---------------|
| T0 | Project skeleton | `pom.xml`, `application.yaml`, `compose.yml`, H2 for tests |
| T1 | User module | BCrypt password hashing, password accepted on create but never returned |
| T2 | Authentication | Stateless JWT, server-side token deny-list for logout |
| T3 | Project module | Soft delete with restore, JPA auditing (`@CreatedDate`, `@LastModifiedDate`) |
| T4 | Ticket module | Forward-only status transitions, DONE immutability, optimistic locking via `@Version` |
| T5 | Comment module | Nested under `/tickets/{id}/comments`, optimistic locking |
| T6 | Audit Log | Append-only, actor pulled from `SecurityContextHolder`, system actions logged as `"system"` |
| T7 | Ticket Dependencies | Same-project validation, self-dependency and direct-cycle checks, blocks DONE transition |
| T8 | Attachments | Filesystem storage with UUID filenames, MIME type and size validation |
| T9 | CSV Export & Import | Apache Commons CSV, row-level partial success, structured error summary |
| T10 | @Mention Mechanism | Regex parsing (`@\w+`), case-insensitive lookup, re-evaluated on every comment update |
| T11 | Auto-Escalation | `@Scheduled` hourly, one priority level per run, `is_overdue` flag set at CRITICAL |
| T12 | Auto-Assignment | Least-loaded DEVELOPER scoped to the project, tie-break by registration order |
| T13 | Documentation | `run.md`, `prompts.md` |

---

## Phase 3 — Specification Audit

After completing all features, a full line-by-line audit of the requirements PDF was conducted against the implementation. This surfaced 13 bugs — none of which were caught by unit tests alone, demonstrating the value of reading the spec carefully after implementation rather than trusting that passing tests imply spec compliance.

**Prompt:**
> Go over the requirements PDF sentence by sentence, word by word, and check that we implemented everything correctly. List every discrepancy as a numbered bug with what the spec says, what our implementation does, and what needs to change.

### Bugs found and fixed

| # | Bug | Root Cause | Fix |
|---|-----|------------|-----|
| 1 | CSV endpoints had wrong URLs | Controller mapped to `/projects/{id}/tickets` instead of `/tickets` | Remapped controller, `projectId` moved to `@RequestParam` |
| 2 | `CommentResponse` missing `mentionedUsers` field | Field never added to DTO | Added `mentionedUsers: [{ id, username, fullName }]` populated from `MentionRepository` |
| 3 | `is_overdue` was a computed method, not a persistent column | Implemented as `isOverdue()` logic, not a DB field | Added `overdue` boolean column mapped to `is_overdue` |
| 4 | `isOverdue` serialized as `overdue` in JSON | Lombok boolean getter naming + Jackson stripping `is` prefix | Added `@JsonProperty("isOverdue")` to `TicketResponse` |
| 5 | Escalation scheduler never set `is_overdue = true` | Only escalated priority, never touched the flag | Scheduler now sets `overdue = true` when ticket reaches CRITICAL and is still overdue |
| 6 | `GET /tickets/deleted` had no `?projectId` filter | Spec requires filter; implementation returned all deleted tickets | Added optional `projectId` param through controller → service → repository |
| 7 | Missing `GET /projects/{id}/workload` endpoint | Endpoint existed on `/users` only | Added to `ProjectController` |
| 8 | Workload count was system-wide, not per-project | `countOpenTickets` had no project filter | Added project-scoped count; `findLeastLoadedDeveloper` now takes `projectId` |
| 9 | `AUTO_ASSIGN` audit log missing | Only `CREATED` was logged on ticket creation | Added separate `AUTO_ASSIGN` audit entry when auto-assignment occurs |
| 10 | `@Mention` lookup was case-sensitive | Used `findByUsername` (exact match) | Switched to `findByUsernameIgnoreCase` |
| 11 | Mentions not sorted newest first | `findAllByMentionedUserId` had no `ORDER BY` | Renamed to `findAllByMentionedUserIdOrderByCreatedAtDesc` |
| 12 | Manual priority change did not clear `is_overdue` | `updateTicket` applied priority but never reset the flag | Added `ticket.setOverdue(false)` on priority change in `TicketService` |
| 13 | Attachment MIME types too permissive | Extra types (gif, webp, zip, docx) added beyond what spec defines | Restricted to exactly: `image/jpeg`, `image/png`, `application/pdf`, `text/plain` |

Each fix was followed by `./mvnw test` to confirm no regressions. The suite grew from 97 to 99 tests during this phase.

---

## Phase 4 — Manual Testing

After the audit, every feature was verified end-to-end through Postman:

- Status transition enforcement (forward-only, backward rejected)
- DONE ticket immutability
- Dependency blocking DONE transition
- Auto-assignment picking least-loaded developer per project
- `AUTO_ASSIGN` audit log showing `actorUsername: "system"`
- `mentionedUsers` in comment responses
- Case-insensitive `@mention` resolution
- Mentions sorted newest first
- CSV export/import at correct URLs
- `is_overdue` field name in JSON
- `GET /tickets/deleted?projectId={id}` filtering
- `GET /projects/{id}/workload` sorted ascending
- Attachment MIME type rejection
- Soft delete and restore for tickets and projects
- Role enforcement (ADMIN-only endpoints returning 403 for DEVELOPER)
- Concurrent update protection (409 on `ObjectOptimisticLockingFailureException`)

---

## Accountability

All code in this repository was written with AI assistance and reviewed line by line. Every architectural decision, business rule, and implementation detail is understood and can be explained. The AI was a tool — the engineering judgement behind the design was ME.
