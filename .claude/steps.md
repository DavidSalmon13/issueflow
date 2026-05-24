# IssueFlow — Implementation Steps

Each step = one git commit. At the start of every session:
1. Read this file
2. Run `git log --oneline` to find where you left off
3. Implement the next uncommitted step, then commit

---

## Step 1 — Foundation: pom.xml + common error handling

**Files to create/modify:**
- `pom.xml` — add dependencies:
  - `spring-boot-starter-security`
  - `jjwt-api:0.12.3`, `jjwt-impl:0.12.3`, `jjwt-jackson:0.12.3` (runtime scope for impl)
  - `spring-boot-starter-test` already present — ensure `spring-security-test` is included
- `src/main/resources/schema.sql` — clear placeholder content (empty file or a comment)
- `common/EntityNotFoundException.java` — extends RuntimeException, takes entity name + id
- `common/ApiError.java` — fields: `status (int)`, `error (String)`, `message (String)`, `timestamp (LocalDateTime)`
- `common/GlobalExceptionHandler.java` — `@RestControllerAdvice` handling:
  - `EntityNotFoundException` → 404
  - `MethodArgumentNotValidException` → 400 with field errors
  - `ConstraintViolationException` → 400
  - `ObjectOptimisticLockingFailureException` → 409 "Resource was modified by another user"
  - `IllegalStateException` → 409 (business rule violations)
  - `IllegalArgumentException` → 400

**Commit message:** `feat: foundation - add security/JWT deps and global error handling`

---

## Step 2 — User module

**Files to create:**
- `user/UserRole.java` — enum: `ADMIN`, `DEVELOPER`
- `user/User.java` — JPA entity with all fields from specs.md (use Lombok @Data, @Builder, etc.)
- `user/UserRepository.java` — extends JpaRepository; add `findByUsername(String)`, `existsByEmail(String)`, `existsByUsername(String)`
- `user/dto/CreateUserRequest.java` — `username, email, fullName, role, password` (all @NotBlank / @NotNull)
- `user/dto/UpdateUserRequest.java` — `fullName, role` (optional fields)
- `user/dto/UserResponse.java` — all fields except password
- `user/UserService.java` — CRUD; hash password with BCryptPasswordEncoder on create; throw EntityNotFoundException when user not found
- `user/UserController.java` — REST endpoints per specs.md Users table

**Commit message:** `feat: user module - CRUD endpoints`

---

## Step 3 — Auth module (JWT)

**Files to create:**
- `security/JwtUtil.java` — generate token (username, roles, expiry 24h), validate token, extract username. Use JJWT 0.12.x API (Jwts.builder(), Jwts.parser()).
- `security/UserDetailsServiceImpl.java` — implements UserDetailsService, loads User by username from UserRepository
- `security/JwtAuthFilter.java` — extends OncePerRequestFilter; extracts Bearer token, validates, sets SecurityContext; skip if token is in deny-list
- `security/SecurityConfig.java` — @Configuration @EnableWebSecurity; permit POST /auth/login and POST /users (register); require auth on all others; stateless session; add JwtAuthFilter before UsernamePasswordAuthenticationFilter; expose AuthenticationManager bean; BCryptPasswordEncoder bean
- `auth/TokenDenyList.java` — in-memory `Set<String>` with `add(token)` and `contains(token)` methods
- `auth/dto/LoginRequest.java` — `username, password`
- `auth/dto/AuthResponse.java` — `token, username, role`
- `auth/AuthService.java` — authenticate via AuthenticationManager, generate JWT, return AuthResponse; logout adds token to deny-list
- `auth/AuthController.java` — POST /auth/login, POST /auth/logout, GET /auth/me

**Commit message:** `feat: auth module - JWT login/logout/me`

---

## Step 4 — Project module

**Files to create:**
- `project/Project.java` — JPA entity per specs.md (include `deletedAt`)
- `project/ProjectRepository.java` — `findAllByDeletedAtIsNull()`, `findByIdAndDeletedAtIsNull(Long id)`, `findAllByDeletedAtIsNotNull()`
- `project/dto/CreateProjectRequest.java` — `name, description, ownerId`
- `project/dto/UpdateProjectRequest.java` — `name, description`
- `project/dto/ProjectResponse.java`
- `project/ProjectService.java` — CRUD; soft-delete sets `deletedAt = now()`; restore sets `deletedAt = null`; validate ownerId exists
- `project/ProjectController.java` — all endpoints per specs.md Projects table

**Commit message:** `feat: project module - CRUD with soft delete`

---

## Step 5 — Ticket module (core)

**Files to create:**
- `ticket/TicketStatus.java` — enum: `TODO, IN_PROGRESS, IN_REVIEW, DONE` with `isValidTransition(TicketStatus next)` helper method
- `ticket/TicketPriority.java` — enum: `LOW, MEDIUM, HIGH, CRITICAL` with `next()` helper that returns one level up (CRITICAL.next() = CRITICAL)
- `ticket/TicketType.java` — enum: `BUG, FEATURE, TECHNICAL`
- `ticket/Ticket.java` — JPA entity per specs.md (include `@Version version`, `deletedAt`, `isOverdue`, `dueDate`)
- `ticket/TicketRepository.java` — `findAllByProjectIdAndDeletedAtIsNull(Long)`, `findByIdAndDeletedAtIsNull(Long)`, `findAllByProjectIdAndDeletedAtIsNotNull(Long)`, `findAllByDeletedAtIsNullAndStatusNot(TicketStatus)` (for escalation scheduler)
- `ticket/dto/CreateTicketRequest.java` — all fields per specs.md
- `ticket/dto/UpdateTicketRequest.java` — `title, description, status, priority, assigneeId` (all optional)
- `ticket/dto/TicketResponse.java` — all fields including `isOverdue`, `mentionedUsers` placeholder
- `ticket/TicketService.java`:
  - create: validate projectId, assigneeId; enforce DONE transition blocked by dependencies (add after Step 8, leave TODO comment for now)
  - update: reject if current status is DONE; validate status transition using TicketStatus helper; if priority manually set, clear `isOverdue`
  - soft-delete, restore
- `ticket/TicketController.java` — all endpoints per specs.md Tickets table (exclude export/import — Step 10)

**Commit message:** `feat: ticket module - core CRUD with status transition validation`

---

## Step 6 — Comment module

**Files to create:**
- `comment/Comment.java` — JPA entity per specs.md (include `@Version version`)
- `comment/CommentRepository.java` — `findAllByTicketId(Long ticketId)`
- `comment/dto/CreateCommentRequest.java` — `content, authorId`
- `comment/dto/UpdateCommentRequest.java` — `content`
- `comment/dto/CommentResponse.java` — include `mentionedUsers: List<MentionedUserDto>` (populated in Step 12; return empty list for now)
- `comment/CommentService.java` — CRUD; validate ticketId and authorId exist
- `comment/CommentController.java` — all endpoints per specs.md Comments table

**Commit message:** `feat: comment module - CRUD with optimistic locking`

---

## Step 7 — Audit Log module

**Files to create:**
- `audit/AuditLog.java` — JPA entity per specs.md
- `audit/AuditLogRepository.java` — `findAll()` plus dynamic filtering (use `JpaSpecificationExecutor` or a custom query with optional params)
- `audit/AuditLogService.java` — single `log(entityType, entityId, action, actor, actorId, details)` method; `details` is a simple JSON string built with a Map converted to JSON (use Jackson ObjectMapper)
- `audit/AuditLogController.java` — `GET /audit-logs` with optional query params: `entityType, entityId, action, actor`

**Wire audit logging into existing services:**
- `UserService` — log CREATE, UPDATE, DELETE
- `ProjectService` — log CREATE, UPDATE, DELETE (soft-delete counts as DELETE)
- `TicketService` — log CREATE, UPDATE, DELETE
- `CommentService` — log CREATE, UPDATE, DELETE

**Commit message:** `feat: audit log module - append-only action history`

---

## Step 8 — Ticket Dependencies module

**Files to create:**
- `ticket/dependency/TicketDependency.java` — JPA entity per specs.md
- `ticket/dependency/TicketDependencyRepository.java` — `findAllByTicketId(Long)`, `existsByTicketIdAndBlockerId(Long, Long)`, `deleteByTicketIdAndBlockerId(Long, Long)`
- `ticket/dependency/TicketDependencyService.java`:
  - addDependency: validate both tickets exist, belong to same project, not duplicate
  - listDependencies: return blocker ticket details
  - removeDependency
- `ticket/dependency/DependencyController.java` — three endpoints per specs.md

**Update TicketService:**
- In `updateTicket`: before allowing transition to DONE, call `TicketDependencyRepository` to check for any blocker tickets whose status != DONE. If any exist, throw `IllegalStateException("Ticket has unresolved blockers")`

**Commit message:** `feat: ticket dependencies - blocker relationships with DONE guard`

---

## Step 9 — Attachment module

**Files to create:**
- `attachment/Attachment.java` — JPA entity per specs.md (`@Lob` on `fileData`)
- `attachment/AttachmentRepository.java` — `findAllByTicketId(Long)`
- `attachment/AttachmentService.java`:
  - upload: validate contentType is allowed, fileSize <= 10MB (double-check even though Spring config limits it), store bytes
  - download: return `ResponseEntity<byte[]>` with correct Content-Type and Content-Disposition headers
  - delete
- `attachment/AttachmentController.java` — four endpoints per specs.md; use `@RequestParam MultipartFile file` for upload

**Commit message:** `feat: attachment module - file upload stored in DB`

---

## Step 10 — CSV Export/Import

**Files to create:**
- `ticket/TicketExportImportService.java`:
  - export: query tickets by projectId, write CSV with Apache Commons CSV (fields: id, title, description, status, priority, type, assigneeId), return byte[]
  - import: parse CSV (handle quoted fields), create tickets in bulk, collect errors per row, return `ImportResult { int created, int failed, List<String> errors }`
- `ticket/dto/ImportResult.java` — `created, failed, errors`

**Update TicketController:**
- `GET /tickets/export?projectId={id}` — returns CSV with `Content-Disposition: attachment; filename="tickets.csv"`
- `POST /tickets/import` — accepts `MultipartFile file` + `Long projectId` as `@RequestParam`

**Commit message:** `feat: CSV export/import for tickets`

---

## Step 11 — Soft Delete endpoints (ADMIN-only)

Most soft-delete logic is already in Project (Step 4) and Ticket (Step 5). This step adds:

**Update ProjectController:**
- `GET /projects/deleted` — call `projectService.getDeletedProjects()`; check authenticated user role == ADMIN, else 403
- `POST /projects/{id}/restore` — ADMIN only

**Update TicketController:**
- `GET /tickets/deleted?projectId={id}` — ADMIN only
- `POST /tickets/{id}/restore` — ADMIN only

**Create a reusable `@AdminOnly` check in services or a helper method in a base class.**

**Commit message:** `feat: soft delete restore endpoints (ADMIN only)`

---

## Step 12 — @Mention mechanism in Comments

**Files to create:**
- `comment/mention/Mention.java` — JPA entity per specs.md
- `comment/mention/MentionRepository.java` — `findAllByCommentId(Long)`, `deleteAllByCommentId(Long)`, `findAllByUserId(Long, Sort sort)`
- `comment/mention/MentionService.java`:
  - `extractUsernames(String content)` — regex `@(\w+)` case-insensitive
  - `syncMentions(Long commentId, String content)` — parse @mentions, resolve usernames (case-insensitive lookup), delete old Mention records for this comment, insert new ones; silently skip unknown usernames
- `comment/dto/MentionedUserDto.java` — `id, username, fullName`

**Update CommentService:**
- After create/update: call `mentionService.syncMentions(comment.getId(), comment.getContent())`
- After delete: call `mentionRepository.deleteAllByCommentId(commentId)`

**Update CommentResponse:**
- Populate `mentionedUsers` list from `MentionRepository`

**Update UserController:**
- `GET /users/{userId}/mentions` — return all comments where user was mentioned, newest first

**Commit message:** `feat: @mention mechanism in comments`

---

## Step 13 — Auto-Escalation Scheduler

**Files to create:**
- `scheduler/EscalationScheduler.java` — `@Component`, `@EnableScheduling` on main app class
  - `@Scheduled(fixedRate = 60000)` — runs every 60 seconds
  - Query: all non-DONE, non-deleted tickets where `dueDate IS NOT NULL AND dueDate < now()`
  - For each: if priority != CRITICAL → bump priority one level via `TicketPriority.next()`; if priority was already CRITICAL → set `isOverdue = true`
  - Save ticket, log to AuditLog with `actor = "SYSTEM"`, `action = "AUTO_ESCALATE"`, `actorId = null`

**Update IssueFlowApplication:**
- Add `@EnableScheduling`

**Update TicketService.updateTicket:**
- If request includes a priority change: set `isOverdue = false` (reset escalation cycle)

**Commit message:** `feat: auto-escalation scheduler for overdue tickets`

---

## Step 14 — Auto-Assignment by Workload

**Files to create:**
- `ticket/WorkloadService.java`:
  - `getWorkload(Long projectId)` — for each DEVELOPER, count non-DONE tickets in project; return sorted list of `WorkloadEntry { userId, username, openTicketCount }`
  - `findLeastLoadedDeveloper(Long projectId)` — return Optional<User>; null if no developers; ties broken by user.id ascending (oldest registration first)
- `ticket/dto/WorkloadEntry.java` — `userId, username, openTicketCount`

**Update TicketService.createTicket:**
- If `assigneeId == null`: call `workloadService.findLeastLoadedDeveloper(projectId)`
- If developer found: set `assigneeId`, log AuditLog with `actor = "SYSTEM"`, `action = "AUTO_ASSIGN"`, details include assigned userId

**Update ProjectController:**
- `GET /projects/{projectId}/workload` — delegate to `workloadService.getWorkload(projectId)`

**Commit message:** `feat: auto-assignment by developer workload`

---

## Step 15 — Tests

**Unit tests** (`src/test/java/com/att/tdp/issueflow/`):

- `ticket/TicketServiceTest.java`:
  - valid status transitions pass
  - invalid backward transitions throw IllegalStateException
  - update on DONE ticket throws IllegalStateException
  - dependency blocker prevents DONE transition
  - manual priority change clears isOverdue

- `scheduler/EscalationSchedulerTest.java`:
  - overdue LOW ticket becomes MEDIUM
  - overdue CRITICAL ticket stays CRITICAL, isOverdue set true
  - ticket with no dueDate is not escalated

- `ticket/WorkloadServiceTest.java`:
  - least-loaded developer is selected
  - tie broken by oldest user id
  - no developers → returns empty Optional

- `comment/mention/MentionServiceTest.java`:
  - @mentions parsed from content
  - unknown usernames silently skipped
  - case-insensitive username matching

**Integration tests** (`@SpringBootTest` + `MockMvc`):

- `auth/AuthControllerIntegrationTest.java`:
  - POST /auth/login with valid credentials → 200 + token
  - POST /auth/login with wrong password → 401
  - GET /auth/me with valid token → 200
  - GET /auth/me without token → 401

- `ticket/TicketControllerIntegrationTest.java`:
  - full lifecycle: create → IN_PROGRESS → IN_REVIEW → DONE
  - backward transition → 409
  - concurrent update (send two PATCH requests with same version) → second gets 409

- `project/ProjectControllerIntegrationTest.java`:
  - soft delete hides project from GET /projects
  - ADMIN restore makes it visible again
  - non-ADMIN cannot access GET /projects/deleted → 403

**Commit message:** `test: unit and integration tests for key behaviors`

---

## Step 16 — Documentation

**Files to create/update:**
- `run.md` — exact steps: install dependencies, start DB (`docker compose up -d`), build (`./mvnw clean package`), run (`./mvnw spring-boot:run`), run tests (`./mvnw test`)
- `prompts.md` — add session summaries for all steps completed (see prompts.md template)

**Commit message:** `docs: run.md setup instructions`
