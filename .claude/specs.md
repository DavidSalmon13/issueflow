# IssueFlow — Project Specifications

## Tech Stack
- Java 21, Spring Boot 3.4.2
- Spring Data JPA + Hibernate (ddl-auto: update)
- Spring Security + JJWT 0.12.x
- PostgreSQL (prod), H2 (tests)
- Lombok, Commons CSV, Multipart (10MB)

---

## Domain Model

### User
| Field | Type | Notes |
|---|---|---|
| id | Long (PK, auto) | |
| username | String (unique, not null) | |
| email | String (unique, not null) | |
| fullName | String (not null) | |
| role | UserRole enum | ADMIN, DEVELOPER |
| password | String (not null) | BCrypt hashed |
| createdAt | LocalDateTime | @CreationTimestamp |
| updatedAt | LocalDateTime | @UpdateTimestamp |

### Project
| Field | Type | Notes |
|---|---|---|
| id | Long (PK, auto) | |
| name | String (not null) | |
| description | String | |
| ownerId | Long (FK → User) | |
| deletedAt | LocalDateTime | null = active (soft delete) |
| createdAt | LocalDateTime | |
| updatedAt | LocalDateTime | |

### Ticket
| Field | Type | Notes |
|---|---|---|
| id | Long (PK, auto) | |
| title | String (not null) | |
| description | String | |
| status | TicketStatus enum | TODO, IN_PROGRESS, IN_REVIEW, DONE |
| priority | TicketPriority enum | LOW, MEDIUM, HIGH, CRITICAL |
| type | TicketType enum | BUG, FEATURE, TECHNICAL |
| projectId | Long (FK → Project) | |
| assigneeId | Long (FK → User, nullable) | auto-assigned if absent on create |
| dueDate | LocalDateTime (nullable) | for auto-escalation |
| isOverdue | boolean | set true when CRITICAL and overdue |
| deletedAt | LocalDateTime | soft delete |
| version | Long | @Version — optimistic locking |
| createdAt | LocalDateTime | |
| updatedAt | LocalDateTime | |

### Comment
| Field | Type | Notes |
|---|---|---|
| id | Long (PK, auto) | |
| ticketId | Long (FK → Ticket) | |
| authorId | Long (FK → User) | |
| content | String (not null) | may contain @username mentions |
| version | Long | @Version — optimistic locking |
| createdAt | LocalDateTime | |
| updatedAt | LocalDateTime | |

### Mention
| Field | Type | Notes |
|---|---|---|
| id | Long (PK, auto) | |
| commentId | Long (FK → Comment) | |
| userId | Long (FK → User) | the mentioned user |
| createdAt | LocalDateTime | |

### AuditLog
| Field | Type | Notes |
|---|---|---|
| id | Long (PK, auto) | |
| entityType | String | e.g. "TICKET", "PROJECT", "COMMENT" |
| entityId | Long | |
| action | String | e.g. "CREATE", "UPDATE", "DELETE", "AUTO_ASSIGN", "AUTO_ESCALATE" |
| actor | String | username or "SYSTEM" |
| actorId | Long (nullable) | null for SYSTEM |
| details | String | JSON string with changed fields |
| timestamp | LocalDateTime | @CreationTimestamp |

### Attachment
| Field | Type | Notes |
|---|---|---|
| id | Long (PK, auto) | |
| ticketId | Long (FK → Ticket) | |
| fileName | String | original filename |
| contentType | String | validated: png, jpeg, pdf, text/plain |
| fileData | byte[] | @Lob — stored in DB |
| fileSize | Long | bytes |
| uploadedById | Long (FK → User) | |
| createdAt | LocalDateTime | |

### TicketDependency
| Field | Type | Notes |
|---|---|---|
| id | Long (PK, auto) | |
| ticketId | Long (FK → Ticket) | the blocked ticket |
| blockerId | Long (FK → Ticket) | the blocking ticket |

Both tickets must belong to the same project. No circular dependency check required.

---

## API Surface

### Auth
| Method | Path | Auth | Description |
|---|---|---|---|
| POST | /auth/login | No | Returns JWT token |
| POST | /auth/logout | Yes | Adds token to deny-list |
| GET | /auth/me | Yes | Returns current user profile |

### Users
| Method | Path | Auth | Description |
|---|---|---|---|
| POST | /users | No | Register user (with password) |
| GET | /users | Yes | List all users |
| GET | /users/{id} | Yes | Get user by id |
| PUT | /users/{id} | Yes | Update fullName, role |
| DELETE | /users/{id} | Yes | Delete user |
| GET | /users/{userId}/mentions | Yes | Comments mentioning this user |

### Projects
| Method | Path | Auth | Description |
|---|---|---|---|
| POST | /projects | Yes | Create project |
| GET | /projects | Yes | List all active projects |
| GET | /projects/{id} | Yes | Get project by id |
| PUT | /projects/{id} | Yes | Update name, description |
| DELETE | /projects/{id} | Yes | Soft-delete project |
| GET | /projects/deleted | Yes (ADMIN) | List soft-deleted projects |
| POST | /projects/{id}/restore | Yes (ADMIN) | Restore soft-deleted project |
| GET | /projects/{projectId}/workload | Yes | Developer workload in project |

### Tickets
| Method | Path | Auth | Description |
|---|---|---|---|
| POST | /tickets | Yes | Create ticket (auto-assigns if no assigneeId) |
| GET | /tickets?projectId={id} | Yes | List tickets for project |
| GET | /tickets/{id} | Yes | Get ticket by id |
| PATCH | /tickets/{id} | Yes | Update ticket fields |
| DELETE | /tickets/{id} | Yes | Soft-delete ticket |
| GET | /tickets/deleted?projectId={id} | Yes (ADMIN) | List soft-deleted tickets |
| POST | /tickets/{id}/restore | Yes (ADMIN) | Restore soft-deleted ticket |
| GET | /tickets/export?projectId={id} | Yes | Export tickets as CSV |
| POST | /tickets/import | Yes | Import tickets from CSV (multipart) |

### Ticket Dependencies
| Method | Path | Auth | Description |
|---|---|---|---|
| POST | /tickets/{ticketId}/dependencies | Yes | Add blocker |
| GET | /tickets/{ticketId}/dependencies | Yes | List blockers |
| DELETE | /tickets/{ticketId}/dependencies/{blockerId} | Yes | Remove blocker |

### Attachments
| Method | Path | Auth | Description |
|---|---|---|---|
| POST | /tickets/{ticketId}/attachments | Yes | Upload file |
| GET | /tickets/{ticketId}/attachments | Yes | List attachments for ticket |
| GET | /attachments/{id} | Yes | Download attachment |
| DELETE | /attachments/{id} | Yes | Delete attachment |

### Comments
| Method | Path | Auth | Description |
|---|---|---|---|
| POST | /tickets/{ticketId}/comments | Yes | Add comment |
| GET | /tickets/{ticketId}/comments | Yes | List comments for ticket |
| PUT | /comments/{id} | Yes | Update comment content |
| DELETE | /comments/{id} | Yes | Delete comment |

### Audit Log
| Method | Path | Auth | Description |
|---|---|---|---|
| GET | /audit-logs | Yes | List all logs, optional filter by entityType, entityId, action, actor |

---

## Key Business Rules

### Status Transitions
`TODO → IN_PROGRESS → IN_REVIEW → DONE`
- No backward transitions
- DONE tickets cannot be updated (any field)
- Cannot transition to DONE if ticket has unresolved blockers

### Optimistic Locking
- `Ticket` and `Comment` carry `@Version Long version`
- Concurrent write → `ObjectOptimisticLockingFailureException` → 409 Conflict

### Soft Delete
- `Project` and `Ticket` use `deletedAt` timestamp
- Standard list/get endpoints filter `deletedAt IS NULL`
- ADMIN-only: list deleted, restore

### Auto-Escalation (runs on a schedule)
- For every non-DONE ticket where `dueDate < now` and `priority != CRITICAL`: bump priority one level
- When priority reaches CRITICAL and ticket is still overdue: set `isOverdue = true`
- CRITICAL tickets are never escalated further (idempotent)
- Manual PATCH to priority clears `isOverdue` and resets the cycle
- Log to AuditLog: actor = SYSTEM, action = AUTO_ESCALATE

### Auto-Assignment
- On ticket creation, if `assigneeId` is absent: find all DEVELOPER users in the project
- Workload = count of non-DONE tickets assigned to each developer in the same project
- Assign to developer with lowest workload; tie → oldest registration (smallest id)
- If no developers: leave `assigneeId = null`, no error
- Log to AuditLog: actor = SYSTEM, action = AUTO_ASSIGN

### @Mentions
- Parse `@username` patterns from comment content (case-insensitive)
- Resolve to User records; ignore unknown usernames silently
- On comment update: diff old vs new mentions, insert new, delete removed
- `GET /users/{userId}/mentions` returns comments mentioning that user, newest first
- Each comment response includes `mentionedUsers: [{id, username, fullName}]`

### Attachments
- Max 10MB (enforced at application layer — Spring multipart config already set)
- Allowed MIME types: `image/png`, `image/jpeg`, `application/pdf`, `text/plain`
- Stored as `byte[]` in DB

### CSV Export/Import
- Export fields: `id, title, description, status, priority, type, assigneeId`
- Import: multipart with `projectId` form field; returns `{ created, failed, errors[] }`
- Use Apache Commons CSV; handle embedded commas and quotes correctly
