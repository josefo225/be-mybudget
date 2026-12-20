# mybudget — backend

Personal finance REST API: accounts, categories, transactions, budgets and reports. Users and
login live in **gatekeeper**, a separate identity service.

Java 25, Spring Boot 4, Gradle, PostgreSQL.

- [FEATURES.md](FEATURES.md): what is done and what comes next, by phase.
- [FRONTEND.md](FRONTEND.md): the API's contract and rules for the frontend.
- [CLAUDE.md](CLAUDE.md): the project's decisions and working rules.

## Run locally

**Needs:** Java 25 and Docker.

```bash
docker compose up -d   # PostgreSQL on 127.0.0.1:5432, created from sql/script.sql
./gradlew bootRun      # the API with the "local" profile
./gradlew test         # unit tests (no database needed)
```

| What | URL |
|---|---|
| API | http://localhost:8082/api/v1/... |
| Swagger UI (local only) | http://localhost:8082/swagger-ui.html |
| Monitoring (actuator) | http://localhost:8092/actuator/health, `/info`, `/prometheus` |

The `local` profile (`application-local.properties`, set by `bootRun`) points to the Docker
database, enables Swagger UI and health details, and logs request bodies and SQL with their
values. Never use it outside a developer's machine.

**Postman:** import `postman/mybudget.postman_collection.json`; the same calls are in
[postman/curl.md](postman/curl.md).

**Database changes:** the whole schema is `sql/script.sql`, edited in place, and Docker only
runs it when the data volume is empty. Each PR that changes it lists a one-off SQL command
to apply to an existing database:
`docker compose exec postgres psql -U mybudget -d mybudget -c "..."`.
To start over instead: `docker compose down -v` (deletes all local data), then `up -d`.

## Deploy

Every step and setting a deployment needs. The deployment target (server, container, platform)
is not chosen yet: these steps apply to any.

**Don't expose the API publicly before the "Connect to gatekeeper" feature in
[FEATURES.md](FEATURES.md) is done:** until then it has no login and every request acts as the
same user.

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
| Frontend origins (CORS), comma separated | `MYBUDGET_CORS_ALLOWEDORIGINS` | for web apps (default: the local and Capacitor origins) | `https://budget.example.com,capacitor://localhost,https://localhost` |
| Maximum levels of the category tree | `MYBUDGET_CATEGORY_MAXDEPTH` | no (4) | `4` |
| JSON logs (ECS) | `LOGGING_STRUCTURED_FORMAT_CONSOLE` | recommended | `ecs` |

### 4. Network

- The API listens on `8082` (HTTP), behind a reverse proxy that terminates **HTTPS**.
- The **management port `8092` is never public** (health, metrics): only the monitoring system
  reaches it.
- The database is reachable only from mybudget.

### 5. Monitoring and backups

- Health: `http://<host>:8092/actuator/health` (and `/health/liveness`, `/health/readiness` for
  container probes). Metrics for Prometheus: `http://<host>:8092/actuator/prometheus`.
- Every response has an `X-Request-Id`, also in each error body: it finds the request in the logs.
- **Back up** the database: it holds all the users' financial data.
