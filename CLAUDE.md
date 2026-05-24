# IssueFlow — Agent Instructions

## What this project is
RESTful backend API for IssueFlow, a ticket management platform. TDP 2026 home assignment.
Java 21 + Spring Boot 3.4.2. PostgreSQL in production, H2 in-memory for tests.

## How to determine your current position
1. Read `.claude/steps.md` to see all steps
2. Run `git log --oneline` to see which steps are already committed
3. Pick up at the first uncommitted step — do not redo completed steps

## Stack
- Java 21, Spring Boot 3.4.2, Maven (use `./mvnw`)
- Spring Data JPA + Hibernate — `ddl-auto: update` in prod, `create-drop` in tests. **Hibernate owns the schema. Do NOT write SQL to schema.sql.**
- Spring Security + JJWT `0.12.x` (`jjwt-api`, `jjwt-impl`, `jjwt-jackson`) for JWT auth
- PostgreSQL via `compose.yml` (prod), H2 in-memory (tests — already configured in `src/test/resources/application.yaml`)
- Lombok — use on all entities and DTOs
- Commons CSV (`commons-csv:1.10.0`) — already in pom, use for ticket export/import
- Multipart uploads already configured at 10MB max in `application.yaml`

## Package structure (domain-first)
```
com.att.tdp.issueflow/
  user/         — User, UserController, UserService, UserRepository, DTOs
  project/      — Project, ProjectController, ProjectService, ProjectRepository, DTOs
  ticket/       — Ticket, TicketController, TicketService, TicketRepository, DTOs
    dependency/ — TicketDependency, DependencyController, DependencyService, DependencyRepository
  comment/      — Comment, CommentController, CommentService, CommentRepository, DTOs
    mention/    — Mention, MentionService, MentionRepository
  auth/         — AuthController, AuthService, LoginRequest, AuthResponse, TokenDenyList
  security/     — JwtUtil, JwtAuthFilter, SecurityConfig, UserDetailsServiceImpl
  audit/        — AuditLog, AuditLogController, AuditLogService, AuditLogRepository
  attachment/   — Attachment, AttachmentController, AttachmentService, AttachmentRepository
  scheduler/    — EscalationScheduler
  common/       — GlobalExceptionHandler, ApiError, EntityNotFoundException
```

## Constraints — never violate these

**Ticket status transitions:** `TODO → IN_PROGRESS → IN_REVIEW → DONE` only. No backward moves. A DONE ticket cannot be updated at all (throw 409).

**Optimistic locking:** `Ticket` and `Comment` entities must have a `@Version private Long version` field. Map `ObjectOptimisticLockingFailureException` → 409 Conflict in `GlobalExceptionHandler`.

**Soft delete:** `Ticket` and `Project` have a `deletedAt` timestamp (null = active). All standard queries must filter `deletedAt IS NULL`. Only ADMIN can list deleted records or restore them.

**Roles:** `ADMIN` and `DEVELOPER` only. Enforce at service layer.

**JWT:** Every endpoint except `POST /auth/login` and `POST /auth/register` requires a valid `Authorization: Bearer <token>` header.

**Attachments:** Store file bytes in DB as `byte[]` column (`@Lob`). No local filesystem. Validate: max 10MB, allowed types: `image/png`, `image/jpeg`, `application/pdf`, `text/plain`.

**Audit log:** Every state-changing operation must call `AuditLogService.log()`. Auto-assign and auto-escalate use actor = `"SYSTEM"`.

**Auto-escalation idempotency:** A `CRITICAL` ticket is never escalated further. A manual PATCH to priority clears `isOverdue` and resets the escalation cycle.

**Ticket dependency blocking:** A ticket cannot transition to `DONE` if it has unresolved blockers (open `TicketDependency` entries pointing to non-DONE tickets).

**Schema:** Do not modify `schema.sql`. Its placeholder content (`task` table) can be cleared or left — Hibernate will manage all real tables.

## Coding conventions
- Lombok: `@Data`, `@Builder`, `@NoArgsConstructor`, `@AllArgsConstructor` on entities and DTOs
- Controllers return `ResponseEntity<T>` always
- Use `@Valid` on all `@RequestBody` parameters
- Enums for `UserRole`, `TicketStatus`, `TicketPriority`, `TicketType` — validate at DTO layer with `@NotNull`
- Timestamps: `@CreationTimestamp` / `@UpdateTimestamp` on `createdAt` / `updatedAt`
- Custom exception `EntityNotFoundException extends RuntimeException` → 404 in GlobalExceptionHandler
- `ConstraintViolationException` / `MethodArgumentNotValidException` → 400
- `ObjectOptimisticLockingFailureException` → 409
- `IllegalStateException` (used for business rule violations like invalid transitions) → 409

## Testing conventions
- Unit tests (Mockito): test service logic in isolation — mock repositories
- Integration tests (`@SpringBootTest` + `MockMvc`): test critical API flows end-to-end with H2
- Focus tests on non-trivial behavior only:
  - Status transition validation (valid and invalid moves, DONE immutability)
  - Optimistic lock → 409
  - Dependency blocking (cannot transition to DONE with open blockers)
  - Auto-escalation (priority bumps correctly, CRITICAL is idempotent)
  - Auto-assignment (least-loaded developer, tie-breaking by registration order)
  - JWT auth (missing token → 401, expired token → 401, valid token → 200)
- Do NOT write tests for plain CRUD (GET by id, basic create/delete)
