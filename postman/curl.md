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

# Account groups for the home page (by: BANK or CURRENCY, required; active and includeProjected optional)
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8082/api/v1/accounts/groups?by=BANK&active=true&includeProjected=false"
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8082/api/v1/accounts/groups?by=CURRENCY"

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

## Transactions

```bash
# List (newest first). All filters are optional; categoryId includes its subcategories;
# description also looks in the bank description and reference
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8082/api/v1/transactions?accountId=1&categoryId=1&type=OUTFLOW&status=PENDING&dateFrom=2026-12-01&dateTo=2026-12-31&description=lunch&page=0&size=20&sort=date,desc"

# The initial balance is left out unless asked for, only in the account detail
# (includeInitial is ignored without accountId)
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8082/api/v1/transactions?accountId=1&includeInitial=true"

# Only those that still need a category
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8082/api/v1/transactions?uncategorized=true"

# Get one (exact amount and rate, for editing)
curl -H "Authorization: Bearer $TOKEN" http://localhost:8082/api/v1/transactions/1

# Create. A new Idempotency-Key (UUID) per action; the same one on a retry returns the first transaction.
# exchangeRate only when the account isn't in the base currency
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8082/api/v1/transactions \
  -H "Content-Type: application/json" -H "Idempotency-Key: 7f0c1a52-3b0e-4c0f-9d53-2f1f4f1f7a01" \
  -d '{"accountId": 1, "date": "2026-12-20", "description": "Lunch", "type": "OUTFLOW", "amount": "10.50", "categoryId": 1, "status": "PENDING"}'

# Initial balance (one per account, no category; a card's debt is an OUTFLOW)
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8082/api/v1/transactions \
  -H "Content-Type: application/json" -H "Idempotency-Key: 7f0c1a52-3b0e-4c0f-9d53-2f1f4f1f7a02" \
  -d '{"accountId": 1, "date": "2026-12-01", "description": "Initial balance", "type": "INFLOW", "amount": "1000", "status": "INITIAL"}'

# Update (all fields, with the version you loaded; the account can't change)
curl -H "Authorization: Bearer $TOKEN" -X PUT http://localhost:8082/api/v1/transactions/1 \
  -H "Content-Type: application/json" \
  -d '{"date": "2026-12-20", "description": "Dinner", "type": "OUTFLOW", "amount": "20.25", "categoryId": 1, "bankDate": "2026-12-21", "bankReference": "REF-1", "bankDescription": "RESTAURANT", "version": 0}'

# Change the status (a RECONCILED transaction must go back to PENDING before editing or deleting it)
curl -H "Authorization: Bearer $TOKEN" -X PATCH http://localhost:8082/api/v1/transactions/1/status \
  -H "Content-Type: application/json" \
  -d '{"status": "RECONCILED", "version": 1}'

# Change the status of several (1 to 100), all or none; safe to retry with the same body
curl -H "Authorization: Bearer $TOKEN" -X PATCH http://localhost:8082/api/v1/transactions/status \
  -H "Content-Type: application/json" \
  -d '{"status": "RECONCILED", "transactions": [{"id": 1, "version": 1}, {"id": 2, "version": 0}]}'

# Delete (permanent)
curl -H "Authorization: Bearer $TOKEN" -X DELETE http://localhost:8082/api/v1/transactions/1
```

## Transfers

The id is the one of either of the two transactions. Both appear in the transactions list.

```bash
# Get
curl -H "Authorization: Bearer $TOKEN" http://localhost:8082/api/v1/transfers/1

# Create (each amount in its account's currency; equal when the currency is the same).
# rate is optional and only checked against the amounts
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8082/api/v1/transfers \
  -H "Content-Type: application/json" -H "Idempotency-Key: 7f0c1a52-3b0e-4c0f-9d53-2f1f4f1f7a03" \
  -d '{"fromAccountId": 1, "toAccountId": 2, "date": "2026-12-20", "description": "Card payment", "fromAmount": "100", "toAmount": "51230", "rate": "512.30", "status": "PENDING"}'

# Change the date, description and amounts (all required, on both sides, with the versions of both transactions)
curl -H "Authorization: Bearer $TOKEN" -X PUT http://localhost:8082/api/v1/transfers/1 \
  -H "Content-Type: application/json" \
  -d '{"date": "2026-12-21", "description": "Card payment", "fromAmount": "200", "toAmount": "102460", "fromVersion": 1, "toVersion": 0}'

# Delete both transactions (permanent)
curl -H "Authorization: Bearer $TOKEN" -X DELETE http://localhost:8082/api/v1/transfers/1
```

## Budgets

Each category is planned in its own currency; the totals are in the base currency. A category covers
all its descendants, so a budget can't have a category together with one of its ancestors
(`422 budget.categoryOverlap`).

```bash
# List budgets (all optional: active, name, page, size, sort)
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8082/api/v1/budgets?active=true&name=home&page=0&size=20&sort=name,asc"

# Get budget
curl -H "Authorization: Bearer $TOKEN" http://localhost:8082/api/v1/budgets/1

# Progress: the week, month or year from startDate (required); includeProjected is false by default
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8082/api/v1/budgets/1/progress?startDate=2026-12-01&includeProjected=false"

# Create budget (period: WEEKLY, MONTHLY, YEARLY; at least one category;
# type: INFLOW = money to receive, OUTFLOW = money to spend;
# exchangeRate only for another currency than the base one)
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8082/api/v1/budgets \
  -H "Content-Type: application/json" \
  -d '{"name": "Home", "period": "MONTHLY", "categories": [{"categoryId": 1, "type": "OUTFLOW", "currencyCode": "USD", "amount": "40", "exchangeRate": "510"}, {"categoryId": 2, "type": "INFLOW", "currencyCode": "CRC", "amount": "900000"}]}'

# Update budget (categories replaces the whole list; send the version you loaded)
curl -H "Authorization: Bearer $TOKEN" -X PUT http://localhost:8082/api/v1/budgets/1 \
  -H "Content-Type: application/json" \
  -d '{"name": "Home", "period": "MONTHLY", "categories": [{"categoryId": 1, "type": "OUTFLOW", "currencyCode": "USD", "amount": "45", "exchangeRate": "510"}], "version": 0}'

# Close (false) or reopen (true)
curl -H "Authorization: Bearer $TOKEN" -X PATCH http://localhost:8082/api/v1/budgets/1/active \
  -H "Content-Type: application/json" \
  -d '{"active": false, "version": 1}'
```

## Reports

```bash
# Expenses by category (dateFrom and dateTo required; accountId optional: without it, all the open
# accounts in the base currency, and includeInactive=true adds the closed ones; includeProjected is
# false by default)
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8082/api/v1/reports/expenses-by-category?dateFrom=2026-12-01&dateTo=2026-12-31&accountId=1&includeProjected=false"
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8082/api/v1/reports/expenses-by-category?dateFrom=2026-12-01&dateTo=2026-12-31&includeInactive=true"
```

## Recurring transactions

Rules to create `PROJECTED` transactions. Nothing is created automatically: save or skip each one.

```bash
# List (all optional: active, accountId, description, dueUntil, page, size, sort)
curl -H "Authorization: Bearer $TOKEN" "http://localhost:8082/api/v1/recurring-transactions?active=true&dueUntil=2027-01-31&page=0&size=20&sort=nextDate,asc"

# Get
curl -H "Authorization: Bearer $TOKEN" http://localhost:8082/api/v1/recurring-transactions/1

# Create (frequency: DAILY, WEEKLY, MONTHLY, YEARLY; categoryId and endDate optional)
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8082/api/v1/recurring-transactions \
  -H "Content-Type: application/json" \
  -d '{"accountId": 1, "description": "Rent", "type": "OUTFLOW", "amount": "250000", "categoryId": 1, "frequency": "MONTHLY", "startDate": "2027-01-31"}'

# Update (send all fields and the version you loaded; another startDate restarts the rule)
curl -H "Authorization: Bearer $TOKEN" -X PUT http://localhost:8082/api/v1/recurring-transactions/1 \
  -H "Content-Type: application/json" \
  -d '{"description": "Rent", "type": "OUTFLOW", "amount": "260000", "categoryId": 1, "frequency": "MONTHLY", "startDate": "2027-01-31", "endDate": null, "version": 0}'

# Save the next transaction (amount only for this one; exchangeRate only for another currency)
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8082/api/v1/recurring-transactions/1/transactions \
  -H "Content-Type: application/json" -H "Idempotency-Key: 7f0c1a52-3b0e-4c0f-9d53-2f1f4f1f7a04" \
  -d '{"amount": "255000", "version": 1}'

# Skip the next date
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8082/api/v1/recurring-transactions/1/skip \
  -H "Content-Type: application/json" \
  -d '{"version": 2}'

# Close (false) or reopen (true)
curl -H "Authorization: Bearer $TOKEN" -X PATCH http://localhost:8082/api/v1/recurring-transactions/1/active \
  -H "Content-Type: application/json" \
  -d '{"active": false, "version": 3}'
```

## Import

```bash
# Preview a file: saves nothing (format: BAC = its .xls statement, CUSTOM = mybudget's CSV)
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8082/api/v1/accounts/1/imports/preview \
  -F "format=CUSTOM" -F "file=@transactions.csv"

# Save the confirmed rows (transactionId = the existing transaction it is; null = create it)
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8082/api/v1/accounts/1/imports \
  -H "Content-Type: application/json" \
  -d '{"exchangeRate": null, "rows": [{"date": "2026-12-02", "description": "Uber Eats", "type": "OUTFLOW", "amount": "15270.08", "categoryId": 1, "bankReference": "120100000", "bankDescription": "DLC*UBER EATS SAN JOSE", "transactionId": null}]}'
```

## Configuration

The user's settings. The base currency has no default: set it once (signup); it can't be
changed yet. `amountDecimals` (0-4) and `rateDecimals` (0-6) are the decimals shown in responses.

```bash
# List settings (not paged; [] = base currency not set yet)
curl -H "Authorization: Bearer $TOKEN" http://localhost:8082/api/v1/configuration

# Set the base currency (once; again returns 422 configuration.alreadySet; description optional)
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8082/api/v1/configuration \
  -H "Content-Type: application/json" \
  -d '{"name": "baseCurrency", "value": "USD", "description": "Main currency"}'

# Set the decimals shown in amounts and balances
curl -H "Authorization: Bearer $TOKEN" -X POST http://localhost:8082/api/v1/configuration \
  -H "Content-Type: application/json" \
  -d '{"name": "amountDecimals", "value": "2"}'

# Change them (with the version you loaded; not for baseCurrency)
curl -H "Authorization: Bearer $TOKEN" -X PUT http://localhost:8082/api/v1/configuration/amountDecimals \
  -H "Content-Type: application/json" \
  -d '{"value": "3", "version": 0}'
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
