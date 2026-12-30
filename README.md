# mybudget — backend

[![Tests](https://github.com/josefo225/mybudget-be/actions/workflows/tests.yml/badge.svg?branch=main)](https://github.com/josefo225/mybudget-be/actions/workflows/tests.yml)

Personal finance REST API: accounts, categories, transactions, budgets and reports. Users and
login live in **gatekeeper**, a separate identity service.

Java 25, Spring Boot 4, Gradle, PostgreSQL.

- [FEATURES.md](FEATURES.md): what is done and what comes next, by phase.
- [FRONTEND.md](FRONTEND.md): the API's contract and rules for the frontend.
- [CLAUDE.md](CLAUDE.md): the project's decisions and working rules.
- [mybudget-ui](https://github.com/josefo225/mybudget-ui): the web app that uses this API.

## Highlights

- **Several currencies:** each account has its own currency, and totals are converted to the user's.
  Money uses exact decimals, never floating point.
- **Balances are never stored:** they are always calculated from the transactions.
- **Transfers in one step:** both sides are created, edited and deleted together, and never count as
  spending.
- **Safe retries and edits:** repeating a request never duplicates a transaction, and an old copy never
  overwrites a newer change.
- **Bank imports:** a preview first, then all the rows or none. Rows already imported are recognized.
- **Private by user:** login through [gatekeeper](https://github.com/josefo225/gatekeeper) (OAuth 2.1), and
  each user only reaches their own data.
- **Tested:** 350+ unit tests, run by GitHub on every pull request.

![The accounts in mybudget's web app, grouped by bank, with invented data](docs/web-app.png)

## Run locally

**Needs:** Java 25 and Docker.

**Working on mybudget** (the database in Docker, the app from Gradle):

```bash
docker compose up -d postgres   # PostgreSQL on 127.0.0.1:5432, created from sql/script.sql
./gradlew bootRun               # the API with the "local" profile
./gradlew test                  # unit tests (no database needed)
```

**Working on the frontend**, with only Docker (no JDK):

```bash
docker compose up -d --build    # PostgreSQL and mybudget (built from the Dockerfile)
docker compose logs -f mybudget # its logs
docker compose stop mybudget    # before ./gradlew bootRun: both use ports 8082 and 8092
```

Run the first command again after pulling changes: it rebuilds the image. The `Dockerfile` is for
local development only, not a production image.

| What | URL |
|---|---|
| API | http://localhost:8082/api/v1/... |
| Swagger UI (local only) | http://localhost:8082/swagger-ui.html |
| Monitoring (actuator) | http://localhost:8092/actuator/health, `/info`, `/prometheus` |

The `local` profile (`application-local.properties`, set by `bootRun` and `compose.yaml`) points to the Docker
database and to gatekeeper on `http://localhost:8081`, enables Swagger UI and health details,
and logs request bodies and SQL with their values. Never use it outside a developer's machine.

### Login (gatekeeper)

Every API call needs an access token from gatekeeper, so run it too (`docker compose up -d` in
its project). Register mybudget there **once**, as its admin (in its admin UI, or with its
Postman collection):

1. Create the application: code `mybudget`, name `My Budget`.
2. Register its clients, with scopes `openid`, `profile` and `email`:

   | Client id | For | Redirect URI | Post-logout redirect URI |
   |---|---|---|---|
   | `mybudget-web` | the frontend | `http://localhost:5173/callback` | `http://localhost:5173/` |
   | `mybudget-postman` | Postman | `https://oauth.pstmn.io/v1/callback` | — |

3. Grant each user access to `mybudget` with the role `USER`.

**Postman:** import `postman/mybudget.postman_collection.json`. In the collection's Authorization
tab, "Get New Access Token" logs in on gatekeeper's page. Tokens last 10 minutes. The same token
works in Swagger UI ("Authorize" button) and in [postman/curl.md](postman/curl.md).

**Database changes:** the whole schema is `sql/script.sql`, edited in place, and Docker only
runs it when the data volume is empty. Each PR that changes it lists a one-off SQL command
to apply to an existing database:
`docker compose exec postgres psql -U mybudget -d mybudget -c "..."`.
To start over instead: `docker compose down -v` (deletes all local data), then `up -d`.

## Deploy

Every step and setting a deployment needs. The deployment target (server, container, platform)
is not chosen yet: these steps apply to any.

gatekeeper must be deployed first (see its README), with mybudget registered in it as in
[Login](#login-gatekeeper) but with the production URLs.

### 1. Build and run

```bash
./gradlew bootJar                         # build/libs/mybudget-<version>.jar
java -jar build/libs/mybudget-<version>.jar   # Java 25
```

Never activate the `local` profile (`SPRING_PROFILES_ACTIVE` unset or another profile).

### 2. Database

1. An **own** PostgreSQL database and user (never shared with gatekeeper), e.g. `mybudget`.
2. Run `sql/script.sql` **once** on the empty database, as its owner: it creates the `mybudget`
   schema, the `unaccent` extension (needs the right to create extensions, or a superuser to
   create it first), the tables and the currencies.
3. Later schema changes: the one-off SQL commands listed in each PR, in order, before
   deploying the new version (startup validates the schema).

### 3. Settings

Settings are **environment variables** (Spring maps each property to one: upper case, `.` →
`_`, dashes removed). A missing required setting stops the application at startup.

| Setting | Environment variable | Required | Example |
|---|---|---|---|
| Database URL | `DB_URL` | yes | `jdbc:postgresql://db:5432/mybudget` |
| Database user | `DB_USERNAME` | yes | `mybudget` |
| Database password | `DB_PASSWORD` | yes | (secret) |
| gatekeeper's issuer URL, exactly as in its tokens (`iss`) | `SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_ISSUERURI` | yes | `https://gatekeeper.example.com` |
| Frontend origins (CORS), comma separated | `MYBUDGET_CORS_ALLOWEDORIGINS` | for web apps (default: the local and Capacitor origins) | `https://budget.example.com,capacitor://localhost,https://localhost` |
| Maximum levels of the category tree | `MYBUDGET_CATEGORY_MAXDEPTH` | no (4) | `4` |
| JSON logs (ECS) | `LOGGING_STRUCTURED_FORMAT_CONSOLE` | recommended | `ecs` |

### 4. Network

- The API listens on `8082` (HTTP), behind a reverse proxy that terminates **HTTPS**.
- The **management port `8092` is never public** (health, metrics): only the monitoring system
  reaches it.
- mybudget must reach gatekeeper at the issuer URL (it reads the token signing keys from it). If
  it can't, requests with a token answer `500`.
- The database is reachable only from mybudget.

### 5. Monitoring and backups

- Health: `http://<host>:8092/actuator/health` (and `/health/liveness`, `/health/readiness` for
  container probes). Metrics for Prometheus: `http://<host>:8092/actuator/prometheus`.
- Every response has an `X-Request-Id`, also in each error body: it finds the request in the logs.
- **Back up** the database: it holds all the users' financial data.
