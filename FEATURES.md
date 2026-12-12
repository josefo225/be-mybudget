# Features

Work on one feature at a time. New features discovered during a session go into the backlog.

Status: `[ ]` todo · `[~]` in progress · `[x]` done

## Backlog

- [x] **Project setup:** clean the Gradle build (remove the `auth-server` include, Flyway and
      security dependencies), base packages, Problem Details handler, CORS, `CurrentUser`,
      unit tests.
- [ ] **Database script:** translate `sql/script.sql` to English, create the `mybudget` schema,
      add `user_id` (account, category, budget, configuration) and `version` columns.
      Add `compose.yaml` to run PostgreSQL locally in Docker.
- [ ] **Accounts:** CRUD, with the balance derived from transactions.
- [ ] **Categories:** CRUD, hierarchy (parent/child), income/expense kind.
- [ ] **Transactions:** income/expense, statuses, filters and pagination, idempotency key.
- [ ] **Transfers:** atomic transfer between accounts (two linked transactions), idempotency key.
- [ ] **Budgets:** per category and period, planned vs spent (no alerts).
- [ ] **Recurring transactions:** rules that create `PROJECTED` transactions.
- [ ] **Reports:** summaries by period, category and account.
- [ ] **Import:** load transactions from bank files (CSV/OFX).
- [ ] **Auth server:** simple login, JWT + rotating refresh token, own `auth` schema and script.
- [ ] **Integration tests:** test the whole system against a real PostgreSQL with
      Testcontainers (needs Docker), loading `sql/script.sql`. Implemented later.
