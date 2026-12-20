# mybudget — curl requests

The same requests as `mybudget.postman_collection.json`. Run them from a terminal, or paste
one into Postman (Import > Raw text). Base URL: `http://localhost:8082/api/v1`.

Every API call needs a gatekeeper access token (10 minutes). Get one with Postman (the collection's
Authorization tab, "Get New Access Token"; setup in the [README](../README.md#login-gatekeeper)),
copy it and set it in the terminal:

```bash
TOKEN=eyJ...
```

Money is always sent and received as strings (e.g. `"150.25"`).

Every response has an `X-Request-Id` header (and errors a `requestId`) to find the request
in the server logs. To choose it yourself, add e.g. `-H 'X-Request-Id: my-test-1'` (up to 64
characters of `A-Z a-z 0-9 . _ -`). Add `-i` to curl to see the response headers.

On Windows (Git Bash), `-d '...'` sends accented text (e.g. `Habitación`) in the Windows code
page, not UTF-8, and the API answers `400`. Put such bodies in a UTF-8 file and send it with
`--data-binary @body.json`.

## Currencies

```bash
# List currencies
curl -H "Authorization: Bearer $TOKEN" http://localhost:8082/api/v1/currencies
```

## Accounts

```bash
# List accounts (all optional: active, name, includeProjected, page, size, sort)
# name: part of the name, ignoring case and accents
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8082/api/v1/accounts?active=true&name=sav&includeProjected=true&page=0&size=20&sort=name,asc"

# Get account
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8082/api/v1/accounts/1?includeProjected=true"

# Create account (accountType: BANK, CREDIT_CARD, CASH; bank optional)
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8082/api/v1/accounts \
  -H "Content-Type: application/json" \
  -d '{"name": "Savings", "currencyCode": "CRC", "accountType": "BANK", "bank": "Bank A"}'

# Update account (send all editable fields and the version you loaded)
curl -H "Authorization: Bearer $TOKEN" -X PUT http://localhost:8082/api/v1/accounts/1 \
  -H "Content-Type: application/json" \
  -d '{"name": "Main savings", "accountType": "BANK", "bank": "Bank B", "version": 0}'

# Close account
curl -H "Authorization: Bearer $TOKEN" -X PATCH http://localhost:8082/api/v1/accounts/1/active \
  -H "Content-Type: application/json" \
  -d '{"active": false, "version": 0}'

# Reopen account
curl -H "Authorization: Bearer $TOKEN" -X PATCH http://localhost:8082/api/v1/accounts/1/active \
  -H "Content-Type: application/json" \
  -d '{"active": true, "version": 1}'
```

## Categories

```bash
# Category tree (optional: active=true/false, name; not paged)
# name: part of the name, ignoring case and accents; each match comes with its ancestors
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8082/api/v1/categories?active=true&name=room"

# Get category
curl -H "Authorization: Bearer $TOKEN" http://localhost:8082/api/v1/categories/1

# Create root category (description optional)
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8082/api/v1/categories \
  -H "Content-Type: application/json" \
  -d '{"name": "Food", "description": "Meals and groceries"}'

# Create child category
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8082/api/v1/categories \
  -H "Content-Type: application/json" \
  -d '{"name": "Groceries", "parentId": 1}'

# Update / move category (send all fields; no parentId = root)
curl -H "Authorization: Bearer $TOKEN" -X PUT http://localhost:8082/api/v1/categories/2 \
  -H "Content-Type: application/json" \
  -d '{"name": "Supermarket", "description": null, "parentId": 1, "version": 0}'

# Close category (closes its descendants too)
curl -H "Authorization: Bearer $TOKEN" -X PATCH http://localhost:8082/api/v1/categories/1/active \
  -H "Content-Type: application/json" \
  -d '{"active": false, "version": 0}'

# Reopen category (only this one; its parent must be open)
curl -H "Authorization: Bearer $TOKEN" -X PATCH http://localhost:8082/api/v1/categories/1/active \
  -H "Content-Type: application/json" \
  -d '{"active": true, "version": 1}'
```

## Configuration

The user's settings. The base currency has no default: set it once (signup); it can't be
changed yet.

```bash
# List settings (not paged; [] = base currency not set yet)
curl -H "Authorization: Bearer $TOKEN" http://localhost:8082/api/v1/configuration

# Set the base currency (once; again returns 422 configuration.alreadySet; description optional)
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8082/api/v1/configuration \
  -H "Content-Type: application/json" \
  -d '{"name": "baseCurrency", "value": "USD", "description": "Main currency"}'
```

## Monitoring

The actuator runs on its own port, `8092` (never public).

```bash
# Health: UP/DOWN (details such as database and disk only with the local profile)
curl http://localhost:8092/actuator/health

# Build info: name, version, build time
curl http://localhost:8092/actuator/info

# Prometheus metrics. Requests per endpoint and their duration:
#   http_server_requests_seconds_count  number of requests (per method, uri, status)
#   http_server_requests_seconds_sum    total time in seconds  -> average = sum / count
#   http_server_requests_seconds_max    slowest request of the last few minutes
curl -s http://localhost:8092/actuator/prometheus | grep "^http_server_requests_seconds_count"
```
