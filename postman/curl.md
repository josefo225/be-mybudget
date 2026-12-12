# mybudget — curl requests

The same requests as `mybudget.postman_collection.json`. Run them from a terminal, or paste
one into Postman (Import > Raw text). Base URL: `http://localhost:8082/api/v1`.

Money is always sent and received as strings (e.g. `"150.25"`).

## Currencies

```bash
# List currencies
curl http://localhost:8082/api/v1/currencies
```

## Accounts

```bash
# List accounts (all optional: active, name, includeProjected, page, size, sort)
# name: part of the name, ignoring case and accents
curl "http://localhost:8082/api/v1/accounts?active=true&name=sav&includeProjected=true&page=0&size=20&sort=name,asc"

# Get account
curl "http://localhost:8082/api/v1/accounts/1?includeProjected=true"

# Create account (accountType: BANK, CREDIT_CARD, CASH; bank optional)
curl -X POST http://localhost:8082/api/v1/accounts \
  -H "Content-Type: application/json" \
  -d '{"name": "Savings", "currencyCode": "CRC", "accountType": "BANK", "bank": "Bank A"}'

# Update account (send all editable fields and the version you loaded)
curl -X PUT http://localhost:8082/api/v1/accounts/1 \
  -H "Content-Type: application/json" \
  -d '{"name": "Main savings", "accountType": "BANK", "bank": "Bank B", "version": 0}'

# Close account
curl -X PATCH http://localhost:8082/api/v1/accounts/1/active \
  -H "Content-Type: application/json" \
  -d '{"active": false, "version": 0}'

# Reopen account
curl -X PATCH http://localhost:8082/api/v1/accounts/1/active \
  -H "Content-Type: application/json" \
  -d '{"active": true, "version": 1}'
```
