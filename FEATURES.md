# Features

Work on one feature at a time. New features discovered during a session go into the backlog.

Status: `[ ]` todo · `[~]` in progress · `[x]` done

## Backlog

- [x] **Project setup:** clean the Gradle build (remove the `auth-server` include, Flyway and
      security dependencies), base packages, Problem Details handler, CORS, `CurrentUser`,
      unit tests.
- [x] **Database script:** translate `sql/script.sql` to English and make it the full schema
      for all features: `mybudget` schema, `user_id` (account, category, budget, configuration)
      and `version` columns, budget and recurring transaction tables, no triggers.
      Add `compose.yaml` to run PostgreSQL locally in Docker.
- [x] **Accounts:** CRUD, with the balance derived from transactions.
- [~] **Review fixes:** error handling (error `code`s for multi-language messages, 400 with field
      `errors`, unknown sort → 400, unexpected error → 500 logged,
      constraint violation → 409, English messages), controller tests with the real JSON and
      exception handler, consistent zero balance, blank `bank` → `null`, PostgreSQL bound to
      localhost, doc fixes.
- [ ] **Categories:** CRUD, hierarchy (parent/child).
- [ ] **Configuration:** let each user see and set their settings, starting with the base
      currency (needed by transactions and budgets). To decide: keep `configuration` as
      name/value pairs or switch to a typed `user_settings` table.
- [ ] **Transactions:** income/expense, statuses, filters and pagination, idempotency key.
      Initial balance of an account as an `INITIAL` transaction. When the account's currency
      is the base currency, the backend sets `exchangeRate` to 1 (the client doesn't send it).
- [ ] **Transfers:** atomic transfer between accounts (two linked transactions), idempotency key.
- [ ] **Budgets:** a user can have several budgets, each with a unique name, a period
      (weekly, monthly, yearly) and a planned amount per category. To check a budget, the user
      chooses a start date (not stored); the backend sums the transactions in that period by
      category and shows each budget category as under, at or over budget (no alerts).
      To decide: does a child category count toward its parent, which statuses count as
      spent, and conversion to the budget's currency with each transaction's exchange rate.
- [ ] **Recurring transactions:** rules that create `PROJECTED` transactions. The rule has no
      exchange rate: it is an input parameter when a transaction from the rule is saved.
      To decide: whether a rule can create transfers (e.g. a monthly card payment); today the
      rule has a single account.
- [ ] **Reports:** summaries by period, category and account.
- [ ] **Import:** load transactions from bank files (CSV/OFX).
- [ ] **Auth server:** simple login, JWT + rotating refresh token, own `auth` schema and script.
- [ ] **Integration tests:** test the whole system against a real PostgreSQL with
      Testcontainers (needs Docker), loading `sql/script.sql`. Implemented later.
