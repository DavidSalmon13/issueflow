# IssueFlow — Setup & Run Instructions

## Prerequisites

- **Java 21** — https://adoptium.net (download Temurin 21 LTS)
- **Docker Desktop** — https://docs.docker.com/desktop
- **Maven** — bundled via `./mvnw`, no installation needed

---

## 1. Start the database

```bash
docker compose up -d
```

This starts a PostgreSQL 15 container on port `5432` with:
- Database: `issueflow`
- Username: `issueflow`
- Password: `issueflow`

Hibernate manages the schema automatically (`ddl-auto: update`).

---

## 2. Build the project

```bash
./mvnw clean package -DskipTests
```

---

## 3. Run the application

```bash
./mvnw spring-boot:run
```

The API will be available at `http://localhost:8080`.

---

## 4. Run the tests

Tests use an in-memory H2 database — no Docker required.

```bash
./mvnw test
```

---

## Quick start (all-in-one)

```bash
docker compose up -d && ./mvnw spring-boot:run
```

---

## First steps after startup

1. Register a user:
   ```
   POST /users
   { "username": "admin", "email": "admin@example.com", "fullName": "Admin User", "role": "ADMIN", "password": "secret" }
   ```

2. Log in:
   ```
   POST /auth/login
   { "username": "admin", "password": "secret" }
   ```

3. Use the returned `token` as `Authorization: Bearer <token>` on all subsequent requests.
