# teller-transactions-service (MS-08)

Unified transactional interface for teller operations: deposits, withdrawals, collections, receipts, and reversals.

- Bounded context: `d04-teller-treasury` (account A2)
- Stack: Java 21 · Spring Boot 4 · PostgreSQL · Valkey · Kafka
- Base package: `com.solidariaplus.tellertreasury.tellertransactions`
- Local port: `8088`
- Contracts: `contracts/graphql/teller-transactions.graphql`, `contracts/asyncapi/teller-transactions.asyncapi.yaml`
- Calls MS-03 (credit and debit) and MS-04 (outstanding installments) via gRPC; does not expose gRPC endpoints.

## Unresolved operations

An operation that MS-03 does not answer stays `UNRESOLVED` and no cash changes hands. The resolver asks
MS-03 and closes it when the movement exists. A movement that never arrived needs the token of the
teller: `myUnresolvedOperations` lists the caller's own ones, from any session, and
`resendOperation(transactionId)` sends one again with the same idempotency key, without a new
withdrawal code.

## Run locally

Run every command from the repository root, in Git Bash on Windows.

### Prerequisites

- Docker with Compose, with at least 8 GB of memory assigned.
- Java 21, Node.js 24 and pnpm; run `pnpm install --frozen-lockfile` once.
- Free ports: 4566, 5432, 5671-5672, 6379, 8081, 8083, 8084, 8088, 8097, 9090, 9094, 9095 and 15672.

### 1. Stores and brokers

Name the services: a plain `docker compose up` starts nothing, and the whole `identity` profile also starts
Prometheus on port 9090, the gRPC port of MS-03. The first start takes about 5 minutes.

```bash
docker compose --profile identity up -d --wait postgres postgres-provisioner valkey kafka \
  kafka-provisioner rabbitmq rabbitmq-provisioner localstack
pnpm exec turbo run build --filter=@solidariaplus/auth-portal   # sign-in pages served by MS-17
```

The `local` profile reads the database, cache, Kafka and HMAC secrets from LocalStack, and loads the synthetic
seed (`db/seed`). No variable needs to be set.

### 2. Services

One terminal each, MS-17 first because the others validate its tokens:

```bash
SPRING_PROFILES_ACTIVE=local ./gradlew :identity-access-service:bootRun
SPRING_PROFILES_ACTIVE=local ./gradlew :member-management-service:bootRun
SPRING_PROFILES_ACTIVE=local ./gradlew :core-savings-service:bootRun
SPRING_PROFILES_ACTIVE=local ./gradlew :interest-and-contributions-service:bootRun
SPRING_PROFILES_ACTIVE=local ./gradlew :teller-transactions-service:bootRun
```

| Service      | Needed for                        | Health (`UP` when ready)                               |
| ------------ | --------------------------------- | ------------------------------------------------------ |
| MS-17        | Tokens                            | <http://localhost:8097/auth/actuator/health/readiness> |
| MS-01        | Admitting members                 | <http://localhost:8081/actuator/health/readiness>      |
| MS-03        | Deposits, withdrawals (gRPC 9090) | <http://localhost:8083/actuator/health/readiness>      |
| MS-04        | Dues (gRPC 9095)                  | <http://localhost:8084/actuator/health/readiness>      |
| MS-08 (this) | GraphQL API                       | <http://localhost:8088/actuator/health/readiness>      |

By default MS-01 accepts only the tokens of the web client. Step 5 explains the change needed to call it from the
terminal.

### 3. Staff tokens

Sign in once per user at <http://localhost:8097/auth/login> (password `local-staff-password`) and add the key
shown there to an authenticator app. Then pass its current code:

```bash
SIGN_IN=services/d02-savings/interest-and-contributions-service/postman/sign-in.mjs
TELLER=$(TOTP_CODE=<6 digits> node $SIGN_IN staff ana.prue01)
BOARD=$(TOTP_CODE=<6 digits> node $SIGN_IN staff fernanda.prue19)
```

### 4. Open a till session

Teller operations need an open session. MS-09, which opens them, does not exist yet, so insert one for
`ana.prue01` with 2,000.00 of opening cash:

```bash
docker compose --profile identity exec postgres psql -U postgres -d teller_transactions -c \
  "INSERT INTO session_replica (session_id, teller_sub, station_id, opening_cash_cents, business_date, status, opened_at)
   VALUES (gen_random_uuid(), '01930000-0000-7000-8000-000000000001', 'ST-01', 200000,
           (now() AT TIME ZONE 'America/Guayaquil')::date, 'OPEN', now())"
```

### 5. Admit a member

The MS-01 collection admits one; MS-03 then opens the savings account from the event. The collection
uses the tokens of step 3, so restart MS-01 with `IDENTITY_ISSUER=http://localhost:8097/auth` first. The web client
does not work against MS-01 while it is set: restart it without the variable afterwards.

```bash
MEMBERS=services/d01-membership/member-management-service/postman
npx --yes newman@6 run $MEMBERS/member-management-lifecycle.postman_collection.json \
  -e $MEMBERS/environments/local.postman_environment.json \
  --env-var "tellerToken=$TELLER" --env-var "tellerAccessToken=$TELLER" --env-var "boardToken=$BOARD" \
  --env-var "secondBoardToken=$BOARD" --env-var "complianceToken=$BOARD" \
  --folder Registration --folder Admission --export-globals build/member.json
MEMBER=$(node -p 'const g=require("./build/member.json").values; (g.find(v=>v.key==="loadMemberId") ?? g.find(v=>v.key==="memberId")).value')
```

### 6. Call the API

GraphQL is served at `http://localhost:8088/graphql`
(schema: [`teller-transactions.graphql`](../../../contracts/graphql/teller-transactions.graphql)). Amounts are
integer cents. A deposit of 50.00:

```bash
curl -s http://localhost:8088/graphql -H "Authorization: Bearer $TELLER" -H 'Content-Type: application/json' -d '{
  "query": "mutation($input: CashOperationInput!) { recordDeposit(input: $input) { folio status total } }",
  "variables": {"input": {"idempotencyKey": "'"$(node -p 'crypto.randomUUID()')"'", "memberId": "'"$MEMBER"'",
    "cashReceived": 5000, "items": [{"purpose": "SAVINGS_DEPOSIT", "amount": 5000}]}}}'
```

The other operations are in `postman/teller-transactions.postman_collection.json`.

### Web client

With the services running and a till open (§4), start the web client and sign in at `http://localhost:5173`:

```bash
pnpm --filter @solidariaplus/web dev
```

- Run MS-01 without `IDENTITY_ISSUER`: the browser gets its tokens through the dev server.
- The dev server sends `/api/cash/teller-transactions` to `TELLER_TRANSACTIONS_URL`, by default `http://localhost:8088`.
- Staff enrol their authenticator on the first sign-in: tellers `ana.prue01`, board `daniela.prue13`.
- The till of §4 must belong to the teller who signs in.

The screens are listed in [`packages/teller-features`](../../../packages/teller-features/README.md).

### Stop

`Ctrl+C` in each terminal, then `docker compose --profile identity down` (`-v` also deletes the data).

If a port is already taken, see [Local ports](../../../README.md#local-ports).

## Tests

```bash
./gradlew :teller-transactions-service:check   # unit, integration (Testcontainers), ArchUnit and coverage
```

| What                                                      | How                                                      | Job CI                                       |
| --------------------------------------------------------- | -------------------------------------------------------- | -------------------------------------------- |
| Unit test and ArchUnit                                    | `./gradlew :teller-transactions-service:check`           | `Backend · unit tests`, `architecture tests` |
| Sagas, resolvers, and 50 concurrent transactions          | `./gradlew :teller-transactions-service:integrationTest` | `Backend · integration tests`                |
| Functional tests using Newman (teller, board, and member) | `bash postman/run.sh`                                    | `Functional tests · MS-08`                   |
| Load testing with k6: p95 ≤ 400 ms and p99 ≤ 800 ms       | `bash postman/run.sh load`                               | `Load test · k6 (MS-08, local stack)`        |

The paths of `postman/` are relative to this service. `run.sh` launches MS-17, MS-01, MS-03, MS-04, and MS-08 using `compose.yaml`
(can be executed from any directory; requires Docker, Java 21, Node, and available ports for the local stack). Stop the development services first.
