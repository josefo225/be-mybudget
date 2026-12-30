# mybudget — backend

Personal finance REST API (Java 25, Spring Boot 4, Gradle with version catalog, PostgreSQL).

## Main principles (always apply)

1. **Keep it simple.** Before proposing any solution, check it against this principle first.
   Pick the simplest option that works: no extra layers, no interfaces with a single
   implementation, no abstractions or tooling "for later". If a more complex option seems
   necessary, explain why the simple one is not enough.
2. **Work by features.** All work is organized as features listed in [FEATURES.md](FEATURES.md).
   - Work on **one feature at a time**.
   - If a new feature is discovered during a session, add it to `FEATURES.md` (in the
     phase it fits: 1 foundation, 2 business logic, 3 the rest) and to the session's todo list.
     Do not start it until the current one is finished.

## Working rules

- **Exceptions to the rules.** When Claude considers it necessary, it can propose an exception to
  any rule in this file, but it always asks the user first, explains why, and waits for the
  answer. No rule can be skipped with only a warning.
- **Only this repository.** Never work in another repository or project than the one the session
  has open: no file changes, no branches, no git. Reading the others and running them locally is
  fine. The only place outside to write in is the workspace guide (next rule).
- **Important decisions are stored in the workspace guide.** When a decision matters for the
  future, add one line to `../../claude/decisions.md` (date, project, decision, why), and keep
  the detail here.
- **Approval before any file change.** Before creating or modifying any file, describe what
  will be done. For several changes, give a numbered task list. Implement only after the user
  approves it. Unrelated or additional changes found along the way need a new approval.

- **Libraries and tools go in the plan.** While planning a feature, look for libraries, packages
  or tools that can help, and propose the useful ones in the plan (what for, and why it is better
  than doing without it). Never propose or add one during the execution: if one turns out to be
  needed, stop and go back to the plan with the user.

- **One branch per feature.** Never work on `main`. Before starting a new feature, check
  whether `main` has changes to pull from `origin`; if it does, ask the user before pulling.
  Then suggest a branch name (`feature/NNN-short-name`, numbered in sequence) and ask the
  user to confirm it. Once confirmed, create the branch from `main` and do all the feature's
  work there.

- **Git responsibilities.** Never commit: commits are the user's responsibility. Pushing and
  creating pull requests are Claude's, only when the user asks:
  - Push only what the user has committed; if there are uncommitted changes, warn before pushing.
  - Never force-push and never push to `main`; only feature branches.
  - Create PRs against `main` with a summary and test plan. Never merge them.
  - When the work of the plan is complete, suggest a short commit message.

- **Frontend notes.** When a decision or hint affects the frontend (API contract, headers,
  errors, domain rules the UI must follow), add it to [FRONTEND.md](FRONTEND.md) in the same
  change.

- **Deployment notes.** When a feature adds something a deployment needs (a property, a file, a
  secret, a database step, a network rule), add it to the *Deploy* section of
  [README.md](README.md) in the same change (a new setting goes in its settings table, with its
  environment variable), so no setting is forgotten when deploying.

- **Never delete database rows Claude didn't create.** Only test rows Claude added itself may be
  deleted, selected by their own ids or test user, never by a broader condition. Before deleting,
  tell the user which rows (tables, counts and whose they are).

- **Temporary fixes are hardcoded** with a `TEMPORARY:` comment that explains what replaces
  them and when. Configuration properties and environment variables are only for settings
  that will stay.

## Project decisions

- **App name:** `mybudget`. Base package `com.shk.mybudget`, organized by layer:
  `config/`, `controller/`, `service/`, `repository/`, `entity/`, `dto/request/`,
  `dto/response/`, `mapper/`, `exception/`.
- **Ports (local):** the mybudget API runs on `8082`; `8081` is the `gatekeeper` identity
  service (separate project). Each service's actuator (monitoring) port is its API port + 10:
  `8092` for mybudget, `8091` for gatekeeper. Management ports are never public.
- **Settings:** production settings are environment variables (documented in the README's
  settings table). Required settings (the database, gatekeeper's issuer) have **no defaults** in
  `application.properties`, so a deployment that forgets one fails at startup; the local values
  live in `application-local.properties` (profile `local`, set by `bootRun`).
- **Language:** everything in code is English (names, comments, SQL, messages).
- **API:** versioned under `/api/v1/...`, thin controllers, business logic in services,
  errors as RFC 9457 Problem Details, pagination with `Pageable`.
- **Errors:** `ResourceNotFoundException` → 404 (also when the resource belongs to another
  user), `BusinessRuleException` → 422, optimistic lock conflict → 409 (with the resource's `id` in `args`). Reuse these; don't
  create new exception types unless a new status is needed. `GlobalExceptionHandler` also
  maps: invalid body → 400 with `errors`, unknown `sort` property → 400, database constraint
  violation → 409 (a safety net: services check unique names first and return 422), any
  other exception → 500 (logged).
- **Error codes (multi-language):** the backend writes English only (fixed locale). Every
  error response carries a stable `code` (e.g. `currency.unknown`) and `args` for the
  variable parts; field errors carry the constraint code (`NotBlank`, `Size`) and its limits.
  The frontend translates by code. Every new code goes into the table in
  [FRONTEND.md](FRONTEND.md#error-codes-and-translation).
- **Mapping and docs:** DTOs are mapped to/from entities with MapStruct. OpenAPI/Swagger UI
  comes from springdoc, enabled **only in the `local` profile** (production doesn't publish the
  API's description).
- **Money:** `BigDecimal` / `NUMERIC(19,4)` with a currency code. Never `float` or `double`.
  Exchange rates are `NUMERIC(19,6)`. Each transaction amount is in its account's currency,
  plus the exchange rate to the user's base currency. In JSON, `BigDecimal` is always a
  string in plain notation (global Jackson setting in `JacksonConfig`).
- **Configuration and base currency:** a user's settings are name/value rows in
  `configuration`; `ConfigurationService` holds the known names and their checks. A setting
  is set with `POST /configuration` and changed with `PUT /configuration/{name}` (not the base
  currency); `GET /configuration` lists them,
  **not paged and without a `name` filter** (approved exception: a few fixed names). The base
  currency (`baseCurrency`, an existing currency code) is set **once, at signup**: the user
  signs up in gatekeeper, and on the first login with access to mybudget the app asks for it
  and sets it here (linked only by the user id). There is **no default**: a user without it
  hasn't finished signup. Changing it is
  **forbidden** until the "Change base currency" feature (it must recalculate stored exchange
  rates). Services get it with `ConfigurationService.baseCurrency()` (missing → 422
  `configuration.baseCurrencyMissing`).
- **Decimals shown:** the settings `amountDecimals` (0–4, default 4) and `rateDecimals` (0–6,
  default 6, independent of the other) are **only for display**. Services round with
  `ConfigurationService.decimals()` (half up) as the last step, when building the response;
  never round a stored value or one still used in a calculation, and never reject input
  because of them. Lists, balances and computed amounts are rounded; a **single** editable
  resource returns its own numbers exactly as stored, so an edit form never loses decimals.
- **Transactions:** `amount` is always positive; `type` is `INFLOW` (money into the account) or
  `OUTFLOW` (money out). Never use signed amounts or CREDIT/DEBIT names. The UI decides how to
  display them. Rules (`TransactionService`): the account is fixed after creation, and a closed
  account is read-only (its transactions too); the category is optional, and a new one must
  be open; `exchangeRate` is 1 when the account is in the base currency (a sent value is
  ignored), otherwise required. Delete is permanent (approved exception to the soft delete).
  The list has a `description` filter instead of `name` (it also looks in the bank description
  and reference), `categoryId` includes its descendants, and `uncategorized=true` leaves out
  `INITIAL` ones and transfers, which never have a category. The list leaves out `INITIAL`
  transactions unless `includeInitial=true` together with `accountId` (the account detail);
  without `accountId` the flag is ignored. `PATCH /transactions/status` gives one status to several
  (at most 100), all or none, with the rules of the single change for each; one already in that status
  is left as it is, without checking its version or its account, so a retry is safe without an
  `Idempotency-Key`.
- **Transfers** (`TransferService`): two linked transactions (`OUTFLOW` and `INFLOW`, each with
  the other's id in `transfer_transaction_id`), created, edited and deleted together through
  `/transfers`; `PUT` and `DELETE /transactions/{id}` refuse them (`transaction.partOfTransfer`).
  Each side changes status on its own. The client sends both amounts (equal in the same
  currency). `rate` (`toAmount / fromAmount`) is optional and never stored: when sent,
  `fromAmount × rate` must be within 1 unit of `toAmount`. Each side's `exchangeRate` comes from
  the amounts; when neither account is in the base currency, both store `0` ("no rate"; the
  client is never asked for a base rate: transfers don't count as money in or out). `PUT` edits
  the date, the description and the amounts (always both), on both sides; never the accounts or
  the status. No category, never `INITIAL`. The idempotency key is stored in the source
  transaction.
- **Categories:** hierarchical (parent/child) and with no income/expense kind: any category
  can be used for both `INFLOW` and `OUTFLOW` transactions. The tree is at most
  `mybudget.category.max-depth` levels deep (4; a root is level 1; a moved category takes its
  subtree with it). A user's categories are few, so the service loads them all in one query
  and checks the tree rules in memory: the parent (when given) must be open, no cycles when
  moving, depth limit, names unique among siblings (closed ones included). Closing a category
  closes its descendants; reopening reopens only that category and requires an open parent.
  `GET /categories` returns the whole tree, **not paged** (approved exception to the
  pagination rule); its filters (`active`, `name`) choose matches, and each match comes with
  all its ancestors.
- **Statuses:** `INITIAL` (the account's initial balance), `PROJECTED` (planned, not happened
  yet), `PENDING` (happened, not yet in the bank), `RECONCILED` (confirmed against the bank
  statement). `INITIAL`: one per account, without a category, and no transaction changes to or
  from it. `RECONCILED` transactions can't be edited or deleted: change the status back first.
- **Balances:** never stored; always derived as inflows − outflows, the same formula for every
  account type. There is a single `balance`: by default it includes every status;
  with `includeProjected=false` it leaves out `PROJECTED` transactions.
- **Account groups** (home page, `GET /accounts/groups?by=BANK|CURRENCY`): every account in
  groups, **not paged** (approved exception: a user's accounts are few). Balances stay in each
  account's currency; only the base amounts convert, approximately: `balance × the newest
  exchangeRate the user recorded for that currency` (`AccountRepository.findLatestRates`:
  latest by date then id, leaving out `PROJECTED` and rate `0`; the base currency is 1). A
  currency with no rate gives `baseBalance: null` and `baseTotalIncomplete`; never count it as 0.
  By bank there is no plain `total` (mixed currencies); accounts without a bank are the last
  group (`bank: null`, the UI shows "No bank").
- **Budgets** (`BudgetService`): each category is planned in its own currency, with an `exchangeRate` to
  the base currency that the user writes (1 in the base currency, where a sent value is ignored;
  required otherwise); it never comes from the transactions. `currencyCode` is always required, so an
  old client can't turn dollars into colones. Everything is compared and added in the base currency
  (`amount × exchangeRate`). The categories come sorted by `fullName` (`Food > Restaurants`), level by
  level, in the budget and in its progress.
  Each category has a `type`: `INFLOW` (money to receive, e.g. the salary) or `OUTFLOW` (money to
  spend), and is in a budget only once, whatever the type.
  A budgeted category covers all its descendants, so within one budget a category can't be
  together with one of its ancestors (`budget.categoryOverlap`). Moving a category is never
  blocked by a budget: if it leaves an overlap, spending counts once, in the nearest budgeted
  category, and the budget's next `PUT` must fix it. A new category must be open; one closed later
  stays and counts. `PUT` replaces the whole category list and calls `Budget.touch()`, so the
  version changes even when only the categories do. Progress
  (`GET /budgets/{id}/progress?startDate=`): from the start date for one week, month or year;
  `actual` = `(outflows − inflows) × each transaction's exchangeRate`, with the opposite sign for an
  `INFLOW`. Each type has its own total (`null` without categories of it), and `balance` is in − out.
  `includeProjected` defaults to **`false`** here (unlike balances): actual means it already
  happened. `UNDER`/`AT`/`OVER` the plan means the same for both types (the UI picks the color), and
  compares with 4 decimals, not with the rounded values shown.
- **Reports** (`ReportService`): `GET /reports/expenses-by-category?dateFrom=&dateTo=`, **not paged**
  (a tree of the user's categories). Every category at every level has its own `spent` = outflows −
  inflows, its descendants included; the ones without any outflow (e.g. a salary) are left out, and
  expenses without a category go in `uncategorized`. With `accountId`, amounts are in the account's
  currency (no rate); without it, all the open accounts in the base currency, with each transaction's
  `exchangeRate`. `includeInactive=true` adds the closed accounts; one asked for with `accountId`
  always counts. Budgets always count closed accounts. Transfers and `INITIAL` never count; `includeProjected` defaults to `false`, as in
  budgets. Totals only: the transactions come from `GET /transactions`.
- **Recurring transactions** (`RecurringTransactionService`): a rule for one account (fixed), never a
  transfer. No scheduler: the user saves each transaction
  (`POST /recurring-transactions/{id}/transactions`, always `PROJECTED`, through
  `TransactionService.create`, with an `Idempotency-Key`) or skips it (`/skip`), and the rule moves
  to its following date. Dates are always the start date plus whole periods, never the previous
  date plus one (Jan 31, Feb 28, Mar 31). `end_date` is optional and included; when `next_date`
  passes it the rule is finished (never stored: the response has `nextDate: null`), and a later
  end date continues it. A new start date restarts the rule; a new frequency alone continues from
  the current next date. Editing a rule never changes transactions already created, and they
  don't point to it. The list has a `description` filter instead of `name`.
- **Import** (`ImportService`): two steps, `POST /accounts/{id}/imports/preview` (multipart; saves
  nothing) and `POST /accounts/{id}/imports` (the rows the user confirmed, all or none). One reader
  per format (`BacStatementReader`, `CustomStatementReader`), all giving `StatementRow`s. Every
  imported transaction is `RECONCILED`. **A bank reference isn't unique** (BAC repeats it for all the
  card purchases of a day, and in a SINPE and its fee): a row was already imported only when a
  `RECONCILED` transaction has the same bank date, reference, description, type and amount, and
  equal rows are counted. A match needs the same type and amount, plus the same reference or
  description (30 days) or a near date (5 days), and a transaction tied to another movement is never
  a match. Matching only fills in the bank fields and the status, also on transactions already
  `RECONCILED` by hand (approved exception) and on one side of a transfer. No `Idempotency-Key`:
  rows already imported are skipped, and the account is locked while saving. Never commit a real
  bank file (`.gitignore`); tests use invented data.
- **Credit card accounts:** same formula, so their balance goes negative = debt owed (UI shows
  it as "owed"). A card purchase is an `OUTFLOW` and counts as an expense. Paying the card
  is a **transfer** (bank `OUTFLOW` → card `INFLOW`), never an expense, so spending isn't
  counted twice.
- **Optimistic locking:** `version` column (`@Version`) on `account`, `category`, `budget`,
  `budget_category`, `transaction`, `recurring_transaction` and `configuration`.
- **Idempotency:** creating transactions (also from a recurring one) and transfers requires an
  `Idempotency-Key` header (a UUID generated by the client per action), so client retries never
  create duplicates: the same key in the same account returns the transaction already created. Two requests at the
  same time: the unique constraint stops the second (409), and its retry gets the first one.
- **Dates and time:** timestamps are `TIMESTAMPTZ` stored in UTC. A transaction's date is a
  `DATE` (no time).
- **Database:** PostgreSQL, schema `mybudget`. No Flyway or Liquibase: the whole schema
  lives in one script, `sql/script.sql`, edited in place. Hibernate runs with
  `ddl-auto=validate`. Only mybudget's data lives here: gatekeeper has its own database.
  Locally, PostgreSQL runs in Docker via `compose.yaml`, which can also run mybudget itself
  (`Dockerfile`, `local` profile; for working on the frontend). Stop that container before
  `bootRun`: same ports.
  `compose.yaml` runs the script **only when the data volume is empty**, so a change to
  `script.sql` never reaches an existing database: give the same change as a one-off SQL
  command (`docker compose exec postgres psql -U mybudget -d mybudget -c "..."`) and put it
  in the PR description, or recreate the volume with `docker compose down -v` (deletes all
  local data). Otherwise `bootRun` fails on `ddl-auto=validate`.
- **No logic in the database.** All business rules live in the backend. The database only
  stores data: tables, primary keys, foreign keys, `NOT NULL`, unique constraints, indexes and
  enum types for fixed value sets. No triggers, functions or business `CHECK`s. If logic in the
  database seems necessary, ask the user first. The only extension is PostgreSQL's
  `unaccent` (in `public`), used only by name searches.
- **Ownership:** `user_id UUID` is on `account`, `category`, `budget` and `configuration`. Each
  user has their own accounts, categories, budgets and settings (configuration name is unique
  per user). Tables without `user_id` belong to the user through their parent: transactions
  (including the two linked transactions of a transfer) and recurring transactions through
  their account, budget categories through their budget.
- **Security:** mybudget is an OAuth2 resource server (`SecurityConfig`): every request needs
  `Authorization: Bearer <gatekeeper access token>` with `aud = mybudget` and the `USER` role
  (the `roles` claim, as `ROLE_*`). **Closed by default:** a new path needs the role unless it
  is opened in `SecurityConfig` (only the actuator port, `/error` and the local Swagger are).
  No sessions, no CSRF tokens. Missing or invalid token → 401 `auth.unauthenticated` (the
  reason is never exposed), missing role → 403 `auth.forbidden`, gatekeeper unreachable → 500.
  CORS is the `CorsConfigurationSource` bean in `CorsConfig`, applied before the token check so
  a browser can read a 401 (never `WebMvcConfigurer.addCorsMappings`, which runs after it).
  Services get the user id only from `CurrentUser.id()`.
- **Identity (gatekeeper):** users, login and access live in **gatekeeper**, a separate
  identity service (own repo, own database, Spring Authorization Server, OAuth 2.1 / OIDC)
  shared by the owner's apps. Simple email + password login, no social login. Users sign up
  there with no access; an admin grants access per application (here `mybudget`) with role
  names (mybudget only uses `USER`). Users are soft deleted there, so their `user_id` here
  stays valid. mybudget validates gatekeeper's JWT (`issuer-uri`) and `CurrentUser` reads the user id from `sub`.
  gatekeeper's `INTEGRATION.md` is the guide. mybudget never stores
  passwords or user profiles, and never adds foreign keys to gatekeeper's data.
- **Logging:** `RequestLoggingFilter` gives each request an id (`X-Request-Id`, the client's
  if valid, otherwise a UUID) in the MDC, the response header and every Problem Details
  (`requestId`), and writes one INFO access line per request: method, path (never the query
  string), status, error code, duration. Levels: ERROR for 500 (with stack trace), WARN for
  409, INFO for writes in services with **ids or setting names only, never values**
  (`Account created: id=5`, `Configuration created: name=baseCurrency`), DEBUG for details. At INFO and above, never log private data (names, amounts, descriptions, request
  bodies, database messages with values). DEBUG and TRACE are only enabled by the `local`
  profile (`application-local.properties`, set by `bootRun`), which also logs request bodies
  and SQL with values: never use it in production. **Never log** tokens, the `Authorization`
  header or cookies, at any level, not even DEBUG. JSON logs (ECS): environment variable
  `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs`.
- **Monitoring:** Spring Boot Actuator on port `8092` exposes `health`, `info` (build info
  from `springBoot { buildInfo() }`) and `prometheus` (Micrometer). Request counts and
  durations come from the built-in `http_server_requests_seconds` metric (per method, `uri`
  template, status; with histogram buckets for p95/p99); no custom metrics for now. Health
  details only with the `local` profile. The management port has its own server, so
  `RequestLoggingFilter` doesn't log scrapes. No Prometheus/Grafana containers yet (backlog).
- **Testing:** all generated code must have **unit tests** (JUnit 5 + Mockito). A unit test
  is simple and checks only the class under test; every dependency is mocked. Classes with no
  logic (records, DTOs, exception classes that only hold a message) don't need their own test.
  Integration tests (whole system, Testcontainers + PostgreSQL) are a future feature and are
  not written for now.
- **Frontend:** separate project (React + TypeScript + Capacitor). Not part of this repo.
  The frontend doesn't calculate: every computed value (balances, totals, budget progress,
  conversions) comes from the backend, unless the user approves an exception.

## CRUD implementation

Every CRUD follows the pattern of the Accounts feature (`Account*` classes are the reference).
For a resource `Foo`:

### Entity (`entity/Foo.java`)

- `@Entity`, `@Table(name = "foo")`, `@EntityListeners(AuditingEntityListener.class)`.
- Id: `Long`, `@GeneratedValue(strategy = GenerationType.IDENTITY)` (identity columns).
- Plain getters and setters, no Lombok. No `equals`/`hashCode`/`toString` overrides.
- Column names come from the default naming strategy (`userId` → `user_id`); use `@Column`
  only for `updatable = false` or a `columnDefinition`.
- `userId` (`UUID`, `@Column(updatable = false)`) on user-owned tables.
- `@Version private long version;` on editable tables.
- Audit fields: `@CreatedDate @Column(updatable = false) Instant createdAt`,
  `@LastModifiedDate Instant updatedAt`, `@LastModifiedBy String updatedBy`. Getters only;
  `JpaAuditingConfig` fills them (`updatedBy` = current user id).
- Relations: `@ManyToOne(fetch = FetchType.LAZY, optional = ...)` with `@JoinColumn`; add
  `updatable = false` when the value is fixed after creation.
- Enums: Java enum in `entity/`, mapped to the PostgreSQL enum with
  `@Enumerated(EnumType.STRING)`, `@JdbcType(PostgreSQLEnumJdbcType.class)` and
  `@Column(columnDefinition = "<pg_enum_name>")`.
- Soft delete: `boolean active = true`. No hard delete unless the feature asks for it.
- Map only the columns the feature uses (`ddl-auto=validate` ignores unmapped columns).

### Repository (`repository/FooRepository.java`)

- `extends JpaRepository<Foo, Long>`, derived query methods.
- User-owned data is **always** queried with the user: `findByIdAndUserId`, and the list as
  one `default Page<Foo> search(UUID userId, <filters>..., Pageable)` method that builds a
  Specification (`extends JpaSpecificationExecutor<Foo>`) with the user plus each non-null
  filter (see `AccountRepository.search`). Every list has an optional `name` filter: part of
  the name, ignoring case and accents
  (`TextSearch.contains("name", name)`, which also escapes `%`, `_` and `\` so they match
  literally; never build the `LIKE` pattern by hand). A Specification keeps unknown `sort`
  properties a 400; a JPQL `@Query` would turn them into a 500.
- Relations included in every response are loaded in the same query with
  `@EntityGraph(attributePaths = "...")` (no N+1); for the list, on an overridden
  `findAll(Specification<Foo>, Pageable)`.
- Collections in a paged list (e.g. a budget's categories) load lazily in batches
  (`hibernate.default_batch_fetch_size=100`), never with a fetch join or `@EntityGraph`: a
  fetch join on a collection can't be paged in the database.
- Computed values (sums, balances) use a native query (schema-qualified, `mybudget.table`)
  for **all rows of the page at once**, returning an interface projection
  (`repository/FooSomething.java`). Never one query per row.

### DTOs (`dto/request/`, `dto/response/`) and mapper (`mapper/`)

- Records: `FooCreateRequest`, `FooUpdateRequest` and one small request per single-field
  action (e.g. `FooActiveRequest`) in `dto/request/`; `FooResponse` in `dto/response/`.
- Bean Validation on requests (`@NotBlank`, `@NotNull`, `@Size` matching the column length).
- Update and action requests carry `@NotNull Long version`.
- Fields fixed after creation (e.g. currency) are only in the create request.
- Optional text fields: blank becomes `null` in the request record's compact constructor
  (`bank = bank == null || bank.isBlank() ? null : bank;`), tested in `FooRequestsTest`.
- References in requests use a natural key when there is one (`currencyCode`); responses
  embed the related object (`CurrencyResponse currency`), not only its id or code.
- Mapper: MapStruct interface `FooMapper` in `mapper/`, `toResponse`, `toEntity(CreateRequest)`
  and `update(UpdateRequest, @MappingTarget Foo)`. Explicitly `ignore` id, userId, relations,
  `active` and `version` on `toEntity`/`update`; the request's version is never copied.
  Reuse other mappers with `uses = ...` and `injectionStrategy = InjectionStrategy.CONSTRUCTOR`.
  Extra values (e.g. a computed balance) are additional `toResponse` parameters.

### Service (`service/FooService.java`)

- `@Service`, `@Transactional(readOnly = true)` on the class, `@Transactional` on writes.
  Constructor injection.
- User from `CurrentUser`; a missing or other user's resource →
  `ResourceNotFoundException("Foo", id)` (404).
- Invalid references or broken business rules →
  `new BusinessRuleException("<resource>.<problem>", "<English message>", Map.of(<args>))`
  (422), e.g. `currency.unknown` with `currencyCode`. Unique values
  (e.g. names) are checked with an `exists...` query before saving, so the user gets a clear
  422; the database constraint stays as the safety net (409).
- `create`: map, set `userId`, relations and `active = true`, `save`.
- `update` and actions: load with the user, **check the version explicitly**
  (`if (entity.getVersion() != request.version()) throw new
  ObjectOptimisticLockingFailureException(Foo.class, id)` → 409), apply changes, then
  `saveAndFlush` so the response carries the new version.
- `list(filters..., Pageable)` returns `Page<FooResponse>`; a blank `name` means no name
  filter (strip it, pass `null`). Computed values are fetched once
  for the page and merged (default when missing, with the column's scale, e.g.
  `BigDecimal.ZERO.setScale(4)` for money).

### Controller (`controller/FooController.java`)

- `@RestController`, `@RequestMapping("/api/v1/foos")`, thin: only calls the service.
- Endpoints:
  - `GET /foos` → `PagedModel<FooResponse>` (`new PagedModel<>(page)`), `@SortDefault`
    for the default sort (not `@PageableDefault`, which overrides the page size). Optional
    filters as `@RequestParam(required = false)`, always including `name`.
  - `GET /foos/{id}`
  - `POST /foos` → `@ResponseStatus(HttpStatus.CREATED)`
  - `PUT /foos/{id}` → full update of the editable fields, with version.
  - `PATCH /foos/{id}/<field>` → single-field actions (e.g. `/active` to close/reopen).
  - No `DELETE` when the resource is soft deleted.
- `@Valid @RequestBody` on bodies. Errors come out as Problem Details through
  `GlobalExceptionHandler`.

### Tests (`src/test/...`, same package as the class)

- `FooServiceTest`: `@ExtendWith(MockitoExtension.class)`, `@Mock` dependencies,
  `@InjectMocks` service; `lenient()` for the shared `CurrentUser` stub. Cover list (with and
  without filters, empty page), get (found / not found), create (ok / invalid reference),
  update and actions (ok / stale version → conflict, nothing saved). When the service also
  takes `MybudgetProperties` (a record: a mock can't give real values), drop `@InjectMocks`
  and build it in `@BeforeEach` with a real instance (see `CategoryServiceTest`).
- `FooControllerTest`: `ControllerTestSupport.mockMvc(new FooController(service))` with a
  mocked service (standalone MockMvc with the real `JacksonConfig`, `GlobalExceptionHandler`
  and `Pageable` support); check status codes, JSON fields (money as strings), defaults of
  the query params, `400` with `errors` on invalid bodies, and one mapped exception (e.g. 404).
- `FooMapperTest`: `new FooMapperImpl(mockedOtherMapper)` (or `Mappers.getMapper` when it
  uses no other mapper); check mapped fields and that ignored fields are never copied.

### Finishing the feature

1. `./gradlew test` passes.
2. Run the app against the Docker database (`./gradlew bootRun`): it must start
   (`ddl-auto=validate` checks the mapping). Call every endpoint (with an access token, see
   the README), including the error cases (401, 404, 409, 422, 400), and check that another
   user can't reach the data. Delete any test data afterwards. On Windows (Git Bash), curl sends
   non-ASCII text (e.g. `Habitación`) in the Windows code page and the API answers
   `400 request.invalid`: send such bodies as UTF-8 from a file
   (`--data-binary @body.json`).
3. Update [FRONTEND.md](FRONTEND.md): endpoints, request/response shapes, UI rules, and
   every new error code (and any new field rule code) in the error codes tables.
4. Add the new endpoints to the Postman collection
   (`postman/mybudget.postman_collection.json`, one folder per resource, URLs with
   `{{baseUrl}}`) and to `postman/curl.md`.
