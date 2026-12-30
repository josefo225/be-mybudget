# Features

Work on one feature at a time, in the order listed. New features discovered during a session go
into the phase they fit.

Status: `[ ]` todo · `[~]` in progress · `[x]` done

## Phase 1 — foundation, login and transactions

The goal: users log in through gatekeeper and record their transactions and transfers.

- [x] **Project setup:** clean the Gradle build (remove the `auth-server` include, Flyway and
      security dependencies), base packages, Problem Details handler, CORS, `CurrentUser`,
      unit tests.
- [x] **Database script:** translate `sql/script.sql` to English and make it the full schema
      for all features: `mybudget` schema, `user_id` (account, category, budget, configuration)
      and `version` columns, budget and recurring transaction tables, no triggers.
      Add `compose.yaml` to run PostgreSQL locally in Docker.
- [x] **Accounts:** CRUD, with the balance derived from transactions.
- [x] **Review fixes:** error handling (error `code`s for multi-language messages, 400 with field
      `errors`, unknown sort → 400, unexpected error → 500 logged,
      constraint violation → 409, English messages), controller tests with the real JSON and
      exception handler, consistent zero balance, blank `bank` → `null`, PostgreSQL bound to
      localhost, doc fixes.
- [x] **Categories:** CRUD, hierarchy (parent/child) up to a configurable depth (4), tree
      endpoint with `active` and `name` filters (matches with their ancestors). Also adds the
      `name` filter (case- and accent-insensitive, `unaccent`) to every CRUD list, starting
      with accounts.
- [x] **Logging:** request id filter (`X-Request-Id` in, generated if missing, in the MDC and
      in the response header), one access log line per request (method, path, status,
      duration), `requestId` in Problem Details, JSON structured logs (Spring Boot ECS) enabled
      by an environment variable, level rules (ERROR 500, WARN 409, INFO writes with ids only),
      at INFO and above never log amounts, descriptions or request bodies.
      Error code in the access line. A `local` profile (set by `bootRun`) adds DEBUG logs,
      request bodies and SQL with values, for local debugging only.
- [x] **Monitoring:** `micrometer-registry-prometheus` with `/actuator/prometheus`, actuator on
      a separate management port (8092 = API port + 10; the API runs on 8082), health details
      locally only, build info in `/actuator/info`, histogram buckets for request durations.
      No Prometheus/Grafana containers, custom metrics or tracing for now.
- [x] **Configuration:** let each user see and set their settings (name/value pairs with an
      optional description in `configuration`), starting with the base currency (needed by
      transactions and budgets): set once at signup, no default (the `default-base-currency`
      property is removed), can't be changed yet.
- [x] **Review fixes 2:** project audit. Docs: auth becomes the external **gatekeeper**
      identity service (own repo and database); `name` filter only on paged lists and the
      category tree; exchange rate asked only for foreign-currency accounts; logging rule
      wording; category depth as a server setting; transfers in the ownership rule. Code:
      remove `spring.mvc.problemdetails.enabled` (no effect with `GlobalExceptionHandler`) and
      `server.shutdown=graceful` (the default), and the unused
      `BusinessRuleException(code, message)` constructor.
- [x] **Gatekeeper standards:** what gatekeeper does better, brought here: name search with
      `%`, `_` and `\` matched literally (`TextSearch`), no database defaults outside the
      `local` profile, Swagger only in the `local` profile, `README.md` with a *Deploy* section
      (and the "Deployment notes" rule), pinned project name and health check in
      `compose.yaml`, lazy relations loaded in batches, rule to never log tokens. Features
      organized in phases.
- [x] **Connect to gatekeeper:** gatekeeper is a separate identity service (own repo and
      database, port 8081) shared by the owner's apps; its backend is ready. Follow its
      `INTEGRATION.md`. In mybudget: OAuth2 resource server validating gatekeeper's JWT
      (`issuer-uri`), `aud = mybudget` required, `CurrentUser` reads the user id from `sub`
      (drop the hardcoded user), every API endpoint closed by default, 401 and 403 as Problem
      Details (codes `auth.unauthenticated` and `auth.forbidden`, as in gatekeeper), with
      tests for the access rules. Register `mybudget` and its `mybudget-web` client in
      gatekeeper. Signup happens in gatekeeper with no access until an admin grants
      `mybudget`; on the first login with access the app sets the base currency
      (`POST /configuration`).
      Users are soft deleted in gatekeeper; their mybudget data stays, so no cross-service
      delete is needed.
      Decided: the whole API needs the role `USER`; CORS is applied before the token check so
      the browser can read a 401; a `mybudget-postman` client for Postman.
- [x] **Transactions:** income/expense, statuses, filters and pagination, idempotency key.
      Initial balance of an account as an `INITIAL` transaction. When the account's currency
      is the base currency, the backend sets `exchangeRate` to 1 (the client doesn't send it).
      Also the display settings `amountDecimals` and `rateDecimals`, which can be changed
      (`PUT /configuration/{name}`).
- [x] **Transfers:** atomic transfer between accounts (two linked transactions), idempotency key.
      Both amounts are given; an optional rate is only checked against them (tolerance: 1 unit of
      the destination currency). Only the amounts can be edited, always both.
- [x] **Local Docker image:** a `Dockerfile` and a `mybudget` service in `compose.yaml` (as
      in gatekeeper), so the frontend can be developed with only Docker, without a JDK or
      `bootRun`. `FRONTEND.md` reviewed before starting the frontend.
- [x] **Hide initial transactions:** the transaction list leaves out `INITIAL` transactions
      (initial balances) unless the client asks for them with `includeInitial=true` together
      with `accountId` (the account detail); without `accountId` the flag is ignored.
      `GET /transactions/{id}` and balances are unchanged.

## Phase 2 — business logic

The goal: plan and analyze money on top of the recorded transactions.

- [x] **Transfers without a base rate:** a transfer never asks for a rate to the base currency
      (`baseRate` removed from the requests). When one account is in the base currency, the
      sides' `exchangeRate` still comes from the amounts; when neither is, both sides store `0`
      ("no rate"). Transfers don't count as money in or out, and a per-account report shows
      amounts in the account's own currency, so the base amount isn't needed.
- [x] **Account groups:** for the home page, `GET /accounts/groups?by=BANK|CURRENCY` returns
      every account (not paged) in groups, each with its accounts and totals. By currency: the
      plain total in that currency and the total in the base currency. By bank: only the total
      in the base currency (mixed currencies). Accounts without a bank come last (`bank: null`,
      the UI shows "No bank"). Balances stay in each account's currency; base amounts are
      approximate: `balance × the newest rate the user recorded for that currency` (leaving out
      `PROJECTED` transactions and rate `0`), with the rates used in each group. A currency with
      no rate leaves its accounts out of the base total, marked incomplete. Also:
      `PUT /transfers/{id}` changes the date and description too (required, as when creating),
      on both sides.
- [x] **Budgets:** a user can have several budgets, each with a unique name, a period
      (weekly, monthly, yearly) and a planned amount per category, in the base currency
      (`budget.currency_id` is removed). To check a budget, the user chooses a start date (not
      stored); `GET /budgets/{id}/progress` sums that period's transactions and shows each
      budget category as under, at or over budget (no alerts).
      Decided: a category covers all its descendants, so a budget can't have a category together
      with one of its ancestors; spent = outflows − inflows of `PENDING` and `RECONCILED`
      transactions (`includeProjected=true` adds `PROJECTED`), each converted with its own
      exchange rate.
- [x] **Recurring transactions:** rules (daily, weekly, monthly, yearly; optional end date) to
      create `PROJECTED` transactions. Nothing is created automatically: the user saves or skips
      each one and the rule moves to its next date. The rule has no exchange rate: it is given
      when a transaction is saved, with an optional amount for that one time.
      Decided: a rule never creates transfers (not needed).
- [x] **Import:** load an account's transactions from a file: BAC's statement (`.xls`) or
      mybudget's own CSV, for any other bank. A preview reads the file (saving nothing) and marks
      each row as already imported, probably recorded by the user (same amount, and the same bank
      reference or description or a near date) or new; then the user saves the rows they
      confirmed, which end `RECONCILED`. More banks get their own reader when there is a sample file.
- [x] **Expenses by category:** a report of what was spent in each category between two dates:
      `GET /reports/expenses-by-category?dateFrom=&dateTo=&accountId=&includeProjected=false`.
      Decided: totals only (the transactions of a category come from `GET /transactions`); the
      category tree, where every category at every level has its own total, which includes its
      descendants, plus the overall total and a last "No category" row. `accountId` is optional:
      with it, amounts are in the account's currency; without it, all accounts in the base
      currency (each transaction's exchange rate). Spent = outflows − inflows, so refunds lower
      it; categories with only inflows in those dates are left out. Transfers and `INITIAL`
      transactions never count; `includeProjected=true` adds `PROJECTED`. Closed accounts are left out
      unless `includeInactive=true` or asked for with `accountId` (added with "Budget money in").
- [x] **Budget money in:** a budget can also plan inflows (e.g. the salary), not only expenses, and
      its progress compares them with what was received.
      Decided: each budget category has a `type` (`INFLOW` or `OUTFLOW`, required) and is in the
      budget only once; received = inflows − outflows; `UNDER`, `AT` and `OVER` mean the same for
      both types (the UI picks the color); money in and out have separate totals, plus the balance
      (in − out), planned and actual; a budget can have only money in.
- [x] **Budget in several currencies:** each category of a budget is planned in its own currency
      (e.g. the gym in dollars, the food in colones); the children of a category can have different
      ones.
      Decided: the user writes the exchange rate in the budget (never taken from the transactions, so
      past periods don't change); it is required for another currency and 1 in the base currency.
      Everything is compared and added in the base currency.
- [x] **Bulk status change:** `PATCH /transactions/status` gives the same status to several
      transactions (1 to 100), all or none, each with its version.
      Decided: one already in that status is left as it is, whatever its version, so a retry is safe
      without an `Idempotency-Key`; the answer has every transaction sent; a repeated id is a 422;
      `conflict.version` says which resource changed (`args.id`), for every resource.
- [ ] **Automatic tests on GitHub and repository page** (started, then paused by the owner on
      2026-12-29): GitHub runs the tests on every pull request and on every change in `main`,
      and the repository's page says what the project is, because it is part of the owner's
      portfolio.
      - **Done so far:** `.github/workflows/tests.yml` was written on 2026-12-29. It has never
        run on GitHub. It runs `bash gradlew test`, not `./gradlew`: `gradlew` is not marked as
        executable in git, so `./gradlew` fails on Linux.
      - **Result:** All 384 tests passed in a clean Linux container.
      - **To continue:** use a new branch from an updated `main`, check the latest versions of
        the `actions/…` in the file, open the PR and check that the tests pass there. Then mark
        this feature `[x]`.
      - **GitHub page:** the repository `be-mybudget` has no description or topics. Proposed
        ones, not approved or published yet. Description: "Personal finance REST API: accounts
        in several currencies, transactions, budgets, reports and bank imports. Java and Spring
        Boot." Topics: java, spring-boot, rest-api, postgresql, personal-finance, budgeting,
        oauth2, openapi, docker.
      - **Costs:** free while the repository is public and uses the standard machine
        (`ubuntu-latest`). The larger machines are always paid. Don't save files from the tests,
        because the storage can cost money.


## Phase 3 — the rest

Testing, monitoring and tooling.

- [ ] **Integration tests:** test the whole system against a real PostgreSQL with
      Testcontainers (needs Docker), loading `sql/script.sql`. Implemented later.

- [ ] **Monitoring dashboards:** Prometheus and Grafana containers in `compose.yaml`
      (Prometheus scrapes `http://host:8092/actuator/prometheus`), with graphs of requests per
source (e.g. one conversion rate given by the user at
  the change, or historical rates).

- [ ] **Remembered texts:** the user saves that a text in the bank's description means a
  transaction (e.g. `UBER EATS` = "Uber Eats", category `Comida > Express`). The import uses it
  to fill in new rows and to match transactions, also `PROJECTED` ones with another amount
  (which take the bank's). New table `import_rule`, with its CRUD.

