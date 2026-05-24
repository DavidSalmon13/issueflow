# IssueFlow — AI Agent Prompts Log

**Model used:** claude-sonnet-4-6

---

## Pre-Implementation: Architecture Planning Session

**Purpose:** Full drill-me session to establish project architecture before writing any code.

**Prompt:**
> Look at the TDP_issue_requirements carefully. Before we start planning the structure of the project, I want to figure out how to structure my agent folders. I was thinking about a file specs.md, which the agent will look for reference about the high level structure of my project, step-by-step.md, which based on the specs.md file will tell the agent the exact steps, by order, he needs to take to finish the project, agent_state.json, which at each prompt will tell the agent what step he is currently on. Do you think this is a good plan?

**Key decisions made during this session:**
- Stack: Java 21 + Spring Boot 3.4.2 (skeleton already provided)
- JWT library: JJWT 0.12.x
- Package structure: domain-first (`user/`, `ticket/`, `project/`, etc.)
- Schema management: Hibernate DDL auto (no manual schema.sql)
- Concurrent locking: optimistic (`@Version`) → 409 on conflict
- All 8 extended features implemented (sections 3.1–3.8)
- Attachment storage: database (`@Lob byte[]`)
- Testing strategy: unit tests (Mockito) for business logic + integration tests (@SpringBootTest + MockMvc) for critical flows
- Agent state tracking: git log replaces agent_state.json

**Output:** `CLAUDE.md`, `.claude/specs.md`, `.claude/steps.md`, `prompts.md`

---

## Session 1 — Step 1: Foundation

**Prompt:**
> Read CLAUDE.md, .claude/specs.md, and .claude/steps.md. Check git log to find where we left off. Implement the next incomplete step.

**What was built:**
- Added `spring-boot-starter-security`, `jjwt-api/impl/jackson 0.12.3`, and `spring-security-test` to `pom.xml`
- Cleared `schema.sql` placeholder content
- Created `common/EntityNotFoundException` (extends RuntimeException, maps to 404)
- Created `common/ApiError` DTO with `status`, `error`, `message`, `timestamp`
- Created `common/GlobalExceptionHandler` (`@RestControllerAdvice`) handling EntityNotFoundException → 404, MethodArgumentNotValidException → 400, ConstraintViolationException → 400, ObjectOptimisticLockingFailureException → 409, IllegalStateException → 409, IllegalArgumentException → 400

---

## Session 2 — Step 2: User Module

**Prompt:**
> Read CLAUDE.md, .claude/specs.md, and .claude/steps.md. Check git log to find where we left off. Implement the next incomplete step.

**What was built:**
- `UserRole` enum (`ADMIN`, `DEVELOPER`)
- `User` JPA entity with Lombok (`@Data`, `@Builder`, etc.), BCrypt-hashed password field
- `UserRepository` with `findByUsername`, `existsByEmail`, `existsByUsername`
- `CreateUserRequest`, `UpdateUserRequest`, `UserResponse` DTOs with `@Valid` annotations
- `UserService` — full CRUD; BCrypt password hashing on create
- `UserController` — REST endpoints: POST /users, GET /users, GET /users/{id}, PATCH /users/{id}, DELETE /users/{id}

---

## Session 3 — Step 3: Auth Module

**Prompt:**
> Read CLAUDE.md, .claude/specs.md, and .claude/steps.md. Check git log to find where we left off. Implement the next incomplete step.

**What was built:**
- `JwtUtil` — JJWT 0.12.x token generation (24h expiry), validation, username extraction
- `UserDetailsServiceImpl` — loads `User` by username for Spring Security
- `JwtAuthFilter` — `OncePerRequestFilter`; extracts Bearer token, validates, sets `SecurityContextHolder`; checks `TokenDenyList`
- `SecurityConfig` — stateless session, permits `POST /auth/login` and `POST /users`, requires auth everywhere else; exposes `AuthenticationManager` and `BCryptPasswordEncoder` beans
- `TokenDenyList` — in-memory `Set<String>` for logout
- `LoginRequest`, `AuthResponse` DTOs
- `AuthService` — authenticates via `AuthenticationManager`, returns JWT
- `AuthController` — `POST /auth/login`, `POST /auth/logout`, `GET /auth/me`

---

## Session 4 — Step 4: Project Module

**Prompt:**
> Read CLAUDE.md, .claude/specs.md, and .claude/steps.md. Check git log to find where we left off. Implement the next incomplete step.

**What was built:**
- `Project` JPA entity with `deletedAt` soft-delete field
- `ProjectRepository` with `findAllByDeletedAtIsNull`, `findByIdAndDeletedAtIsNull`, `findAllByDeletedAtIsNotNull`
- `CreateProjectRequest`, `UpdateProjectRequest`, `ProjectResponse` DTOs
- `ProjectService` — CRUD with soft-delete (`deletedAt = now()`) and restore (`deletedAt = null`); validates `ownerId` exists
- `ProjectController` — GET /projects, POST /projects, GET /projects/{id}, PATCH /projects/{id}, DELETE /projects/{id}; audit logging wired for all mutations

---

## Session 5 — Step 5: Ticket Module (core)

**Prompt:**
> Read CLAUDE.md, .claude/specs.md, and .claude/steps.md. Check git log to find where we left off. Implement the next incomplete step. For the status transition logic, make sure the DONE state is truly immutable — any PATCH on a DONE ticket should be rejected, not just status changes. Also, TicketStatus.isValidTransition() should only allow the forward sequence TODO → IN_PROGRESS → IN_REVIEW → DONE, and reject any other moves including skipping steps.

**What was built:**
- `TicketStatus` enum (`TODO`, `IN_PROGRESS`, `IN_REVIEW`, `DONE`) with `isValidTransition(next)` helper
- `TicketPriority` enum (`LOW`, `MEDIUM`, `HIGH`, `CRITICAL`) with `next()` helper (CRITICAL.next() = CRITICAL)
- `TicketType` enum (`BUG`, `FEATURE`, `TECHNICAL`)
- `Ticket` JPA entity with `@Version version`, `deletedAt`, `isOverdue`, `dueDate`
- `TicketRepository` with queries for active, deleted, and scheduler use
- `CreateTicketRequest`, `UpdateTicketRequest`, `TicketResponse` DTOs
- `TicketService` — create/update/soft-delete/restore; enforces status transitions; rejects updates to DONE tickets; clears `isOverdue` on manual priority change
- `TicketController` — full CRUD (excluding export/import)

---

## Session 6 — Step 6: Comment Module

**Prompt:**
> Read CLAUDE.md, .claude/specs.md, and .claude/steps.md. Check git log to find where we left off. Implement the next incomplete step.

**What was built:**
- `Comment` JPA entity with `@Version version` for optimistic locking
- `CommentRepository` with `findAllByTicketId`
- `CreateCommentRequest`, `UpdateCommentRequest`, `CommentResponse` DTOs (`mentionedUsers` placeholder empty list)
- `CommentService` — CRUD; validates `ticketId` and `authorId` exist
- `CommentController` — GET /tickets/{ticketId}/comments, POST /tickets/{ticketId}/comments, PATCH /comments/{id}, DELETE /comments/{id}

---

## Session 7 — Step 7: Audit Log Module

**Prompt:**
> Read CLAUDE.md, .claude/specs.md, and .claude/steps.md. Check git log to find where we left off. Implement the next incomplete step.

**What was built:**
- `AuditLog` JPA entity (append-only: entityType, entityId, action, actor, actorId, details, timestamp)
- `AuditLogRepository` with `JpaSpecificationExecutor` for dynamic filtering
- `AuditLogService.log()` — builds JSON details string with Jackson `ObjectMapper`
- `AuditLogController` — `GET /audit-logs` with optional query params (`entityType`, `entityId`, `action`, `actor`)
- Wired audit logging into `UserService`, `ProjectService`, `TicketService`, `CommentService` for CREATE, UPDATE, DELETE actions

---

## Session 8 — Step 8: Ticket Dependencies

**Prompt:**
> Read CLAUDE.md, .claude/specs.md, and .claude/steps.md. Check git log to find where we left off. Implement the next incomplete step. When validating addDependency, the spec says both tickets must belong to the same project — make sure to enforce that and throw an appropriate 4xx error if they don't. Also confirm the DONE-blocking guard in TicketService is checking the blocker's current status, not its type or the dependency direction.

**What was built:**
- `TicketDependency` JPA entity (ticket → blocker relationship)
- `TicketDependencyRepository` with `findAllByTicketId`, `existsByTicketIdAndBlockerId`, `deleteByTicketIdAndBlockerId`
- `TicketDependencyService` — addDependency (validates both tickets exist and belong to the same project, prevents duplicates), listDependencies, removeDependency
- `DependencyController` — POST /tickets/{id}/blockers, GET /tickets/{id}/blockers, DELETE /tickets/{id}/blockers/{blockerId}
- Updated `TicketService.updateTicket` to check for unresolved blockers before allowing transition to DONE

---

## Session 9 — Step 9: Attachment Module

**Prompt:**
> Read CLAUDE.md, .claude/specs.md, and .claude/steps.md. Check git log to find where we left off. Implement the next incomplete step.

**What was built:**
- `Attachment` JPA entity with `@Lob byte[] fileData` (stored in DB)
- `AttachmentRepository` with `findAllByTicketId`
- `AttachmentService` — upload (validates content type: png/jpeg/pdf/txt and size ≤ 10MB), download (returns `ResponseEntity<byte[]>` with proper headers), delete
- `AttachmentController` — POST /tickets/{id}/attachments (multipart), GET /tickets/{id}/attachments, GET /attachments/{id}/download, DELETE /attachments/{id}
- `AttachmentResponse` DTO (excludes raw bytes)

---

## Session 10 — Step 10: CSV Export/Import

**Prompt:**
> Read CLAUDE.md, .claude/specs.md, and .claude/steps.md. Check git log to find where we left off. Implement the next incomplete step.

**What was built:**
- `TicketExportImportService` — export: queries tickets by projectId and writes CSV (Apache Commons CSV) with fields id, title, description, status, priority, type, assigneeId; import: parses CSV rows, creates tickets in bulk, collects per-row errors
- `ImportResult` DTO with `created`, `failed`, `errors`
- Updated `TicketController` with `GET /tickets/export?projectId={id}` (returns CSV with Content-Disposition header) and `POST /tickets/import` (accepts multipart file + projectId)

---

## Session 11 — Step 11: Soft Delete Endpoints

**Prompt:**
> Read CLAUDE.md, .claude/specs.md, and .claude/steps.md. Check git log to find where we left off. Implement the next incomplete step.

**What was built:**
- `AdminOnly` helper class for ADMIN role enforcement
- Updated `ProjectController` with `GET /projects/deleted` and `POST /projects/{id}/restore` (ADMIN only, 403 for non-ADMINs)
- Updated `TicketController` with `GET /tickets/deleted?projectId={id}` and `POST /tickets/{id}/restore` (ADMIN only)

---

## Session 12 — Step 12: @Mention Mechanism

**Prompt:**
> Read CLAUDE.md, .claude/specs.md, and .claude/steps.md. Check git log to find where we left off. Implement the next incomplete step. For the mention sync, make sure the username lookup is case-insensitive — @JDoe and @jdoe should resolve to the same user. On comment update, the old mentions should be fully replaced (delete all for that comment, then re-insert) rather than a diff, to keep it simple. Unknown usernames should be silently skipped, not rejected.

**What was built:**
- `Mention` JPA entity linking a comment to a mentioned user
- `MentionRepository` with `findAllByCommentId`, `deleteAllByCommentId`, `findAllByUserId`
- `MentionService` — `extractUsernames` via `@(\w+)` regex; `syncMentions` deletes old Mention rows and inserts new ones; silently skips unknown usernames; case-insensitive lookup
- `MentionedUserDto` — `id`, `username`, `fullName`
- Updated `CommentService` to call `syncMentions` after create/update and `deleteAllByCommentId` after delete
- Updated `CommentResponse` to populate `mentionedUsers` from `MentionRepository`
- Added `GET /users/{userId}/mentions` to `UserController` returning all comments where user was mentioned, newest first

---

## Session 13 — Step 13: Auto-Escalation Scheduler

**Prompt:**
> Read CLAUDE.md, .claude/specs.md, and .claude/steps.md. Check git log to find where we left off. Implement the next incomplete step.

**What was built:**
- `EscalationScheduler` (`@Component`, `@Scheduled(fixedRate=60000)`) — queries all non-DONE non-deleted tickets with `dueDate < now()`; bumps priority one level for non-CRITICAL tickets; sets `isOverdue = true` for already-CRITICAL tickets; saves and logs to AuditLog with `actor = "SYSTEM"`, `action = "AUTO_ESCALATE"`
- Added `@EnableScheduling` to `IssueFlowApplication`
- Updated `TicketService.updateTicket` to clear `isOverdue = false` when a manual priority change is made

---

## Session 14 — Step 14: Auto-Assignment by Workload

**Prompt:**
> Read CLAUDE.md, .claude/specs.md, and .claude/steps.md. Check git log to find where we left off. Implement the next incomplete step. For the workload calculation, only count non-DONE tickets (DONE tickets shouldn't add to a developer's load). Ties should be broken by user.id ascending so the oldest registered developer gets the work — this makes the assignment deterministic and fair. If there are no DEVELOPER-role users in the project at all, leave assigneeId null and don't throw an error.

**What was built:**
- `WorkloadService` — `getWorkload(projectId)`: counts non-DONE open tickets per DEVELOPER in the project; `findLeastLoadedDeveloper(projectId)`: returns least-loaded developer (tie-broken by oldest `user.id`)
- `WorkloadEntry` DTO — `userId`, `username`, `openTicketCount`
- Updated `TicketService.createTicket` to auto-assign the least-loaded developer when `assigneeId` is null; logs to AuditLog with `actor = "SYSTEM"`, `action = "AUTO_ASSIGN"`
- Added `GET /projects/{projectId}/workload` to `ProjectController`

---

## Session 15 — Step 15: Tests

**Prompt:**
> Read CLAUDE.md, .claude/specs.md, and .claude/steps.md. Check git log to find where we left off. Implement the next incomplete step.

**What was built:**

Unit tests (Mockito):
- `TicketServiceTest` — valid/invalid status transitions, DONE immutability, dependency blocker guard, manual priority change clears `isOverdue`
- `EscalationSchedulerTest` — LOW→MEDIUM escalation, CRITICAL idempotency with `isOverdue` flag, no-dueDate ticket skipped
- `WorkloadServiceTest` — least-loaded developer selected, tie broken by oldest user id, empty Optional when no developers exist
- `MentionServiceTest` — @mention extraction from comment content, unknown usernames silently skipped, case-insensitive username matching

Integration tests (`@SpringBootTest` + `MockMvc` + H2):
- `AuthControllerIntegrationTest` — valid login → 200 + token, wrong password → 401, GET /auth/me with valid token → 200, GET /auth/me without token → 401
- `TicketControllerIntegrationTest` — full TODO→IN_PROGRESS→IN_REVIEW→DONE lifecycle, backward transition → 409, concurrent optimistic-lock conflict → 409
- `ProjectControllerIntegrationTest` — soft delete hides project, ADMIN restore makes it visible, non-ADMIN accessing /projects/deleted → 403

---

## Session 16 — Step 16: Documentation

**Prompt:**
> Read CLAUDE.md, .claude/specs.md, and .claude/steps.md. Check git log to find where we left off. Implement the next incomplete step.

**What was built:**
- `run.md` — setup and run instructions covering prerequisites (Java 21, Docker), `docker compose up -d` for PostgreSQL, `./mvnw clean package`, `./mvnw spring-boot:run`, `./mvnw test`, and a quick first-steps guide (register + login)
- `prompts.md` — filled in all 16 session summaries describing what was built in each step
