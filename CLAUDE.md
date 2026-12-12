# mybudget — backend

Personal finance REST API (Java 25, Spring Boot 4, Gradle with version catalog, PostgreSQL).

## Main principles (always apply)

1. **Keep it simple.** Before proposing any solution, check it against this principle first.
   Pick the simplest option that works: no extra layers, no interfaces with a single
   implementation, no abstractions or tooling "for later". If a more complex option seems
   necessary, explain why the simple one is not enough.
2. **Work by features.** All work is organized as features listed in [FEATURES.md](FEATURES.md).
   - Work on **one feature at a time**.
   - If a new feature is discovered during a session, add it to `FEATURES.md` (backlog)
     and to the session's todo list. Do not start it until the current one is finished.

## Working rules

- **Approval before any file change.** Before creating or modifying any file, describe what
  will be done. For several changes, give a numbered task list. Implement only after the user
  approves it. Unrelated or additional changes found along the way need a new approval.

- **Temporary fixes are hardcoded** with a `TEMPORARY:` comment that explains what replaces
  them and when. Configuration properties and environment variables are only for settings
  that will stay.

## Project decisions

- **App name:** `mybudget`. Base package `com.shk.mybudget`, organized by layer:
  `config/`, `controller/`, `service/`, `repository/`, `entity/`, `dto/`, `exception/`.
- **Language:** everything in code is English (names, comments, SQL, messages).
- **API:** versioned under `/api/v1/...`, thin controllers, business logic in services,
  errors as RFC 9457 Problem Details, pagination with `Pageable`.
- **Money:** `BigDecimal` / `NUMERIC(19,4)` with a currency code. Never `float` or `double`.
- **Database:** PostgreSQL, schema `mybudget`. No Flyway or Liquibase: the whole schema
  lives in one script, `sql/script.sql`, edited in place. Hibernate runs with
  `ddl-auto=validate`.
- **Ownership:** `user_id UUID` is on `account`, `category`, `budget` and `configuration`. Each
  user has their own accounts, categories, budgets and settings (configuration name is unique
  per user). Transactions and transfers belong to the user through
  their account and have no `user_id` column.
- **Security:** none for now. The API is called directly. The current user comes from a
  single `CurrentUser` component that returns a hardcoded temporary UUID. When security is
  added, only that component changes. Do not expose the API publicly in this state.
- **Auth (future feature):** a separate `auth-server` subproject, not created yet. Simple
  login, no social login. Its tables will be in their own `auth` schema in the same
  database, with their own script. Do not add foreign keys from `mybudget` tables to `auth` tables.
- **Testing:** all generated code must have **unit tests** (JUnit 5 + Mockito). A unit test
  is simple and checks only the class under test; every dependency is mocked. Classes with no
  logic (records, DTOs, exception classes that only hold a message) don't need their own test.
  Integration tests (whole system, Testcontainers + PostgreSQL) are a future feature and are
  not written for now.
- **Frontend:** separate project (React + TypeScript + Capacitor). Not part of this repo.
