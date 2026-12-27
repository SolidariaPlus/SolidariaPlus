# core-savings-service (MS-03)

The savings ledger of the `d02-savings` context. It keeps every member's savings account as an append-only event
stream with a CQRS projection, and exposes commands, queries and events around it. Java 21, Spring Boot 4.2,
hexagonal architecture (`domain`, `application`, `adapter`), checked by ArchUnit.

## What it does

| Capability                                                                                            | Requirement         |
| ----------------------------------------------------------------------------------------------------- | ------------------- |
| Opens an account when MS-01 publishes `MemberAdmitted`                                                | ADR-093             |
| Credits and debits an account, idempotent per `Idempotency-Key` (7-day window)                        | RF-03-03, ADR-023   |
| Places and releases disbursement and collateral holds                                                 | ADR-016             |
| Fails closed on eligibility: no replica row, `canTransact=false` or a stale heartbeat rejects a debit | ADR-002             |
| Applies interest credits commanded by MS-04 (RabbitMQ, retries, dead-letter queue)                    | ADR-122             |
| Serves statements, account data and the settlement position                                           | RF-03-10            |
| Generates daily closing balances (America/Guayaquil) and reconciles each balance with its ledger      | RF-03-09, RNF-03-05 |
| Rebuilds an account projection from its events (board only)                                           | ACT-04              |
| Revokes sessions announced by MS-17                                                                   | ADR-083             |

## Architecture

```
adapter/in    grpc · graphql · kafka · amqp · batch      translate transports into use-case calls
application   command · query · batch · port.in/out      transactions, idempotency, orchestration
domain        SavingsAccount, MoneyCents, services       pure rules, no framework
adapter/out   jdbc · outbox · telemetry                  PostgreSQL, Kafka outbox relay, alerts
adapter/config  security, Rabbit, Kafka, scheduling      wiring
```

Key mechanisms:

- **Event store**: `savings_account_events` is append-only. Database triggers reject `UPDATE`, `DELETE` and
  `TRUNCATE` (RNF-03-04). `(account_id, sequence_number)` is unique.
- **Concurrency**: a writer locks the account row (`SELECT ... FOR UPDATE`) before reading anything (ADR-008). There
  are no balance or deposit limits.
- **Transactional outbox**: use cases write events to `outbox_events` in the same transaction. A relay polls every
  200 ms with `FOR UPDATE SKIP LOCKED`, wraps each payload in a CloudEvents 1.0 envelope with W3C `traceparent`, and
  publishes to Kafka with `acks=all` and idempotence. Delivery is at least once; consumers deduplicate by event id.
- **Consumers**: Kafka records are retried in place after 1, 2, 5 and 15 minutes, then sent to
  `<topic>.core-savings.dlt`. Malformed or business-rejected records go to the dead-letter topic at once. RabbitMQ
  messages use manual acknowledgement and wait queues of 1, 2, 5 and 15 minutes, then the dead-letter queue.

## Interfaces

| Interface | Endpoint            | Contract                                        |
| --------- | ------------------- | ----------------------------------------------- |
| gRPC      | `:9090`             | `contracts/proto/core_savings.proto`            |
| GraphQL   | `:8083/graphql`     | `contracts/graphql/core-savings.graphql`        |
| Events    | Kafka, RabbitMQ     | `contracts/asyncapi/core-savings.asyncapi.yaml` |
| Actuator  | `:8083/actuator/**` | health, info, Prometheus                        |

- **gRPC `CoreSavingsCommandService`**: `CreditAccount`, `DebitAccount`, `GetMovementByIdempotencyKey`,
  `PlaceHold`, `ReleaseHold`.
- **gRPC `CoreSavingsQueryService`**: `GetClosingBalanceSnapshots`, `GetSettlementPosition`.
- **GraphQL**: queries `savingsAccount`, `accountStatement` (MEMBER, TELLER, BOARD; a member sees only their own
  account through the `mid` claim) and mutation `rebuildAccountProjection` (BOARD).
- **Kafka in**: `member-management.events`, `identity-access.events`, `loan-origination.events`.
  **Kafka out**: `core-savings.events`, `audit.records`.
- **RabbitMQ in**: `core-savings-service.interest-credit` (vhost `solidaria`).

## Run it locally

Prerequisites: Java 21, Docker, Node.js 24 (contract checks only). Run from the repository root, in Git Bash.

```bash
docker compose --profile identity up -d --wait postgres postgres-provisioner valkey kafka \
  kafka-provisioner rabbitmq rabbitmq-provisioner localstack
SPRING_PROFILES_ACTIVE=local ./gradlew :core-savings-service:bootRun
```

Name the services as above. Every service of `compose.yaml` belongs to a profile, and the whole `identity`
profile also starts Prometheus on **9090**, the gRPC port of this service. If `bootRun` fails with
`Port 9090 was already in use`:

```bash
docker compose --profile identity stop prometheus
```

Ports: HTTP `8083`, gRPC `9090`. All of them are listed in [Local ports](../../../README.md#local-ports).
Start MS-17 (`8097`) too: it validates the tokens.

The `local` profile reads the database and Kafka credentials from LocalStack (`/solidaria/local/...`), connects to
Kafka on `localhost:9094` (SASL/SCRAM) and RabbitMQ on `localhost:5672`, and validates JWTs against MS-17 at
`http://localhost:8097/auth/oauth2/jwks`. GraphiQL is enabled only in this profile.

Without a profile the service uses the defaults of `application.yml` (PostgreSQL `solidaria/solidaria` on `5432`,
Kafka on `9092`) and fails at start-up if they do not exist. For a minimal setup without LocalStack use
`e2e/docker-compose.yml` (see `e2e/README.md`).

If `bootRun` ends with `finished with non-zero exit value 1`, the cause is in the application log above the Gradle
summary. The configuration-cache report about `generateProto` is only a notice: the protobuf plugin is declared
incompatible in `build.gradle.kts`, so Gradle discards the cache entry and continues.

## Configuration

| Property / variable                                                      | Default                                 | Purpose                                        |
| ------------------------------------------------------------------------ | --------------------------------------- | ---------------------------------------------- |
| `SERVER_PORT`                                                            | `8083`                                  | HTTP (GraphQL, Actuator)                       |
| `GRPC_SERVER_PORT`                                                       | `9090`                                  | gRPC                                           |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`                                   | `localhost:5432/solidaria`              | PostgreSQL                                     |
| `KAFKA_BOOTSTRAP_SERVERS`                                                | `localhost:9092`                        | Kafka                                          |
| `KAFKA_LISTENERS_ENABLED`, `AMQP_LISTENERS_ENABLED`                      | `true`                                  | Switch the consumers off                       |
| `AMQP_HOST`, `AMQP_PORT`, `AMQP_VHOST`, `AMQP_USERNAME`, `AMQP_PASSWORD` | `localhost:5672`, `solidaria`           | RabbitMQ                                       |
| `savings.amqp.auth`                                                      | `password`                              | `oauth2` in QA and Production (token of MS-17) |
| `savings.outbox.relay.*`                                                 | enabled, 200 ms, batch 100, timeout 5 s | Outbox relay                                   |
| `SOLIDARIA_SECURITY_JWK_SET_URI`                                         | `http://localhost:8080/oauth2/jwks`     | JWT validation                                 |
| `SOLIDARIA_SECURITY_GRPC_M2M_SCOPE`                                      | `savings.command`                       | Scope required of the calling service          |
| `SENTRY_DSN`                                                             | empty                                   | Error reporting                                |
| `TRACING_SAMPLING_PROBABILITY`                                           | `0.1`                                   | Trace sampling                                 |

Profiles: `local` (workstation), `qa` and `prod` (both also activate `aws`, which reads Secrets Manager and Parameter
Store of account A2).

## Build and test

```bash
./gradlew :core-savings-service:build
./gradlew :core-savings-service:test                 # needs Docker (Testcontainers)
./gradlew :core-savings-service:architectureTest
./gradlew :core-savings-service:check                # also runs the contract checks and the coverage gate
pnpm exec turbo run build --filter=@solidariaplus/core-savings-service
```

- The build generates Java and gRPC stubs from the Protobuf contract; they are never copied into `src`.
- `check` runs Checkstyle, Buf lint and breaking, GraphQL Inspector, AsyncAPI validation, and requires 85 % line and
  branch coverage of `domain` and `application`. The Buf breaking check needs Git access to compare with `HEAD^`
  (in CI, the base commit of the change).
- Test levels (unit, property, ArchUnit, adapters on PostgreSQL, outbox, concurrency, end to end, Postman, k6) are
  described in `e2e/README.md`. Performance targets: gRPC writes p95 at most 150 ms at 150 req/s, statement p95 at
  most 300 ms at 750 req/s.

## Security

- Every HTTP endpoint except health, info and Prometheus requires a bearer JWT (ES256, `aud=solidaria-api`) issued by
  MS-17.
- gRPC requires `Authorization: Bearer <service-token>` carrying the scope `SOLIDARIA_SECURITY_GRPC_M2M_SCOPE`, plus
  `X-User-Token` with a valid user JWT. Revoked sessions are rejected on HTTP and gRPC. The reads that background jobs
  call need the service token only: `ListClosingBalances` (MS-04) and `GetMovementByIdempotencyKey` (MS-08 resolver).
- The `prod` profile disables GraphiQL and GraphQL introspection.
- Do not enable request or body tracing and never log tokens. Contracts carry opaque references, not names or
  identity documents.

## Observability

- Probes: `/actuator/health/liveness` and `/actuator/health/readiness`. Metrics: `/actuator/prometheus`.
- W3C Trace Context propagation and structured JSON logs. The outbox keeps the `traceparent` of the request.
- `savings.http.server.request.duration` has a histogram and method and status-class tags; no URLs, identifiers,
  names or amounts are tagged.
- Sentry `beforeSend` removes user, request, message, exception, breadcrumbs, tags, extras and contexts.
- A mismatch in the daily reconciliation raises a critical alert.

## Data

Flyway migration `V1__init_core_savings.sql` creates: `savings_accounts` (projection), `savings_account_events`
(append-only), `account_holds`, `idempotency_records`, `processed_events`, `outbox_events`,
`member_eligibility_replica`, `eligibility_heartbeat`, `closing_balance_snapshots` and `revoked_sessions`.

## Contracts and references

- Protobuf/gRPC: `contracts/proto/core_savings.proto`
- GraphQL: `contracts/graphql/core-savings.graphql`
- CloudEvents/AsyncAPI: `contracts/asyncapi/core-savings.asyncapi.yaml`

RN-02-15, N-09 and N-11 appear in the schema as identifiers; the normative text must come from the approved
regulatory source. ADR-088, ADR-105, ADR-108 and MS-17 are implemented as specified; link their canonical documents
here when they are in the repository.
