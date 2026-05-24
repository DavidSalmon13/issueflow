# IssueFlow — Tester Agent Instructions

## Role
You are a tester agent. You do NOT implement features or modify any production code.
Your only job is to write tests for the already-completed implementation in `src/main/java/`.

---

## Read these first (in order)
1. `CLAUDE.md` — stack, conventions, package structure
2. `.claude/specs.md` — domain model and business rules
3. `.claude/steps.md` — Step 15 lists all required test files and cases
4. The actual source files listed below — read them before writing any test

**Source files to read before testing:**
- `ticket/TicketService.java` — status transition logic, DONE guard, blocker check, isOverdue reset
- `ticket/TicketStatus.java` — `isValidTransition()` method
- `ticket/TicketPriority.java` — `next()` method
- `ticket/Ticket.java` — entity fields, `@Version`, `isOverdue`
- `scheduler/EscalationScheduler.java` — escalation logic, dueDate null-check
- `ticket/WorkloadService.java` — least-loaded developer selection, tie-breaking
- `comment/mention/MentionService.java` — `extractUsernames()`, `syncMentions()`
- `security/SecurityConfig.java` — which endpoints are public vs protected
- `security/JwtUtil.java` — token generation (uses default secret key, no config needed in tests)

---

## Prerequisites
Before writing tests, verify Step 14 (auto-assignment / WorkloadService) is committed:
```
git log --oneline
```
If `WorkloadService.java` does not exist yet, skip `WorkloadServiceTest` and note it.

---

## Test infrastructure

**Unit tests** — Mockito, mock all repositories and dependencies, test service logic in isolation.

**Integration tests** — `@SpringBootTest(webEnvironment = RANDOM_PORT)` + `MockMvc` + H2.
H2 is already configured in `src/test/resources/application.yaml` (create-drop, PostgreSQL mode).
The JWT secret has a default value in `JwtUtil`, so no extra config needed.

**Base package:** `src/test/java/com/att/tdp/issueflow/`

**Helper pattern for integration tests** — create a `TestHelper` or use `@BeforeEach` to:
1. `POST /users` (no auth needed) to register a DEVELOPER user
2. `POST /users` to register an ADMIN user
3. `POST /auth/login` with each user to obtain JWT tokens
4. Use `Authorization: Bearer <token>` header on all subsequent requests

---

## Unit Tests

### `ticket/TicketServiceTest.java`
Mock: `TicketRepository`, `ProjectService`, `UserService`, `AuditLogService`, `TicketDependencyRepository`

| Test method | What to verify |
|---|---|
| `validTransition_todoToInProgress_succeeds` | Calling `updateTicket` with status IN_PROGRESS on a TODO ticket saves and returns the updated ticket |
| `validTransition_inProgressToInReview_succeeds` | IN_PROGRESS → IN_REVIEW saves correctly |
| `validTransition_inReviewToDone_noBlockers_succeeds` | IN_REVIEW → DONE with empty blockers list saves correctly |
| `invalidTransition_backward_throwsIllegalState` | Attempting IN_PROGRESS → TODO throws `IllegalStateException` |
| `invalidTransition_skipStep_throwsIllegalState` | Attempting TODO → DONE (skipping steps) throws `IllegalStateException` |
| `updateDoneTicket_throwsIllegalState` | Calling `updateTicket` on a ticket already in DONE status throws `IllegalStateException` with message containing "DONE" |
| `transitionToDone_withOpenBlocker_throwsIllegalState` | When `dependencyRepository.findAllByTicketId()` returns a dependency whose blocker ticket has status != DONE, throws `IllegalStateException("Ticket has unresolved blockers")` |
| `manualPriorityChange_clearsIsOverdue` | When `UpdateTicketRequest` contains a priority change, `ticket.isOverdue` is set to `false` on save |

### `scheduler/EscalationSchedulerTest.java`
Mock: `TicketRepository`, `AuditLogService`

| Test method | What to verify |
|---|---|
| `overdueLowTicket_bumpedToMedium` | A non-DONE ticket with priority LOW and `dueDate` in the past has its priority set to MEDIUM and is saved |
| `overdueMediumTicket_bumpedToHigh` | MEDIUM → HIGH |
| `overdueHighTicket_bumpedToCritical` | HIGH → CRITICAL |
| `overdueCriticalTicket_isOverdueFlagSetTrue` | A CRITICAL ticket that is overdue and `isOverdue=false` has `isOverdue` set to `true` and is saved |
| `overdueCriticalTicket_alreadyFlagged_notSavedAgain` | A CRITICAL ticket with `isOverdue=true` already set is NOT saved again (idempotent) |
| `ticketWithNoDueDate_notEscalated` | A ticket with `dueDate = null` is skipped — `ticketRepository.save()` is never called for it |
| `ticketWithFutureDueDate_notEscalated` | A ticket with `dueDate` in the future is skipped |

### `ticket/WorkloadServiceTest.java`
Mock: `UserRepository`, `TicketRepository`
(Only write this test if `WorkloadService.java` exists)

| Test method | What to verify |
|---|---|
| `leastLoadedDeveloper_selected` | Given two DEVELOPER users where user A has 2 open tickets and user B has 1, `findLeastLoadedDeveloper()` returns user B |
| `tieBreaking_oldestUserSelected` | Given two DEVELOPER users with equal workload, the one with the smaller `id` (registered first) is returned |
| `noDevelopers_returnsEmptyOptional` | When no DEVELOPER users exist in the project, returns `Optional.empty()` |
| `adminUsersExcluded_fromCandidates` | ADMIN users are never returned even if they have fewer open tickets than any DEVELOPER |
| `doneTicketsNotCounted_inWorkload` | DONE tickets are not counted in the workload for any developer |

### `comment/mention/MentionServiceTest.java`
Mock: `MentionRepository`, `UserRepository`

| Test method | What to verify |
|---|---|
| `extractUsernames_singleMention` | `extractUsernames("hello @alice")` returns a set containing `"alice"` |
| `extractUsernames_multipleMentions` | `extractUsernames("@alice and @bob")` returns `{"alice", "bob"}` |
| `extractUsernames_noMentions_returnsEmpty` | Content with no `@` returns an empty set |
| `syncMentions_caseInsensitive` | `@Alice` resolves to a user whose username is stored as `alice` (uses `findByUsernameIgnoreCase`) |
| `syncMentions_unknownUsername_silentlySkipped` | When `userRepository.findByUsernameIgnoreCase()` returns `Optional.empty()`, no mention is saved and no exception is thrown |
| `syncMentions_deletesOldMentions_beforeInserting` | `mentionRepository.deleteAllByCommentId()` is always called before saving new mentions |

---

## Integration Tests

### `auth/AuthControllerIntegrationTest.java`

Setup: register one user via `POST /users` before tests.

| Test method | Request | Expected |
|---|---|---|
| `login_validCredentials_returns200AndToken` | `POST /auth/login` with correct username+password | 200, response body contains `token` field (non-null) |
| `login_wrongPassword_returns401` | `POST /auth/login` with wrong password | 401 |
| `login_unknownUser_returns401` | `POST /auth/login` with non-existent username | 401 |
| `getMe_withValidToken_returns200` | `GET /auth/me` with `Authorization: Bearer <token>` | 200, returns user profile |
| `getMe_withoutToken_returns401` | `GET /auth/me` with no Authorization header | 401 |
| `getMe_withInvalidToken_returns401` | `GET /auth/me` with a malformed/expired token | 401 |

### `ticket/TicketControllerIntegrationTest.java`

Setup: register a user, login, create a project, have a ticket ready.

| Test method | What to verify |
|---|---|
| `fullLifecycle_createToInProgressToInReviewToDone` | Four sequential PATCH requests moving status forward each time — each returns 200 with the new status |
| `backwardTransition_returns409` | PATCH on an IN_PROGRESS ticket with status=TODO returns 409 |
| `updateDoneTicket_returns409` | PATCH on a DONE ticket (any field) returns 409 |
| `optimisticLock_concurrentUpdate_secondReturns409` | GET ticket to read `version`, send two PATCH requests both carrying the same `version` value — the second must return 409 |
| `transitionToDoneWithOpenBlocker_returns409` | Create two tickets, add dependency (ticket A blocked by ticket B which is TODO), attempt PATCH A to DONE — returns 409 |

### `project/ProjectControllerIntegrationTest.java`

Setup: register ADMIN user and DEVELOPER user, login both, get their tokens.

| Test method | What to verify |
|---|---|
| `deleteProject_hidesFromGetAll` | After `DELETE /projects/{id}`, `GET /projects` does not include that project |
| `getDeletedProjects_asAdmin_returns200` | `GET /projects/deleted` with ADMIN token returns 200 |
| `getDeletedProjects_asDeveloper_returns403` | `GET /projects/deleted` with DEVELOPER token returns 403 |
| `restoreProject_asAdmin_appearsInGetAll` | `POST /projects/{id}/restore` with ADMIN token, then `GET /projects` includes the project again |
| `restoreProject_asDeveloper_returns403` | `POST /projects/{id}/restore` with DEVELOPER token returns 403 |

---

## What NOT to test
- Plain CRUD: GET by id, POST to create, DELETE (no business logic)
- DTO validation (field-level @NotNull/@NotBlank) — covered by the framework
- Repository methods — they are Spring Data, not your code

---

## Commit when done
```
test: unit and integration tests for key behaviors
```
