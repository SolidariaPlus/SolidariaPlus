# interest-and-contributions-service (MS-04)

- Bounded context: `d02-savings` (AWS account A2)
- Stack: Java 21 · Spring Boot 4
- Base package: `com.solidariaplus.savings.interestandcontributions`
- Local ports: HTTP `8084`, gRPC `9095` with the `local` profile (MS-03 takes `9090`)

## Structure

`domain` (pure rules) ← `application` (use cases and ports) ← `adapter` (`in`, `output`, `config`).
ArchUnit verifies the dependency direction.

## Contracts

- gRPC: `contracts/proto/solidariaplus/deposits/contributions/v1/interest_and_contributions.proto`
- GraphQL: `contracts/graphql/interest-and-contributions.graphql`
- Events and commands: `contracts/asyncapi/interest-and-contributions.asyncapi.yaml`

## Prerequisites

| Needs                               | For                                      |
| ----------------------------------- | ---------------------------------------- |
| PostgreSQL, Kafka, LocalStack       | Starting: database, events and secrets   |
| MS-17 (`identity-access-service`)   | Validating tokens and the M2M token      |
| MS-03 (`core-savings-service`)      | Daily accrual (gRPC) and interest credit |
| RabbitMQ                            | Monthly credit                           |
| MS-01 (`member-management-service`) | Members that receive dues                |

[Run the backend locally](../../../README.md#run-the-backend-locally) starts all of them.

## Local development

From the repository root, in Git Bash. Start MS-17 first, then MS-01 and MS-03, each in its own terminal:

```bash
docker compose --profile identity up -d --wait postgres postgres-provisioner valkey kafka \
  kafka-provisioner rabbitmq rabbitmq-provisioner localstack
SPRING_PROFILES_ACTIVE=local ./gradlew :interest-and-contributions-service:bootRun
./gradlew :interest-and-contributions-service:check
```

Always use the `local` profile: without it this service takes gRPC `9090` and clashes with MS-03. Do not start
the whole `identity` profile, because its Prometheus takes `9090` from MS-03. See
[Local ports](../../../README.md#local-ports).

The web client reaches this service through the Vite proxy
`/api/savings/interest-and-contributions` (`INTEREST_AND_CONTRIBUTIONS_URL`, default `http://localhost:8084`).

Health: <http://localhost:8084/actuator/health> · Metrics: <http://localhost:8084/actuator/prometheus>

## Tests

| Command                    | Covers                                                                                  |
| -------------------------- | --------------------------------------------------------------------------------------- |
| `./gradlew ... check`      | Domain and use cases, financial oracle, adapters, Testcontainers, ArchUnit, 80 % JaCoCo |
| `bash postman/run.sh`      | MS-17, MS-01, MS-03 and MS-04 together: events, gRPC, RabbitMQ, roles, revoked sessions |
| `bash postman/run.sh load` | gRPC p95 200 ms; accrual of 10,000 accounts in 10 minutes (`RATE`, `ACCOUNTS`)          |

The scripts run from any directory. The collection is `postman/interest-and-contributions.postman_collection.json`.

## Jobs

`--spring.batch.job.enabled=true --spring.batch.job.name=<job>`: `daily-accrual` (optional `date=YYYY-MM-DD`),
`monthly-credit` (optional `month=YYYY-MM`) or `ordinary-dues-issue` (optional `period=YYYY-MM`). All are safe to repeat.

The `local` and `qa` profiles also load synthetic data (`db/seed`).

Run one by hand, with the services above started:

```bash
SPRING_PROFILES_ACTIVE=local GRPC_SERVER_PORT=0 ./gradlew :interest-and-contributions-service:bootRun \
  --args="--spring.main.web-application-type=none --spring.batch.job.enabled=true --spring.batch.job.name=daily-accrual"
```

## Deployment (QA and Production)

The chart is enabled and runs in slot A2. Before the first deployment, the secrets
`/solidaria/<env>/kafka/users/interest-and-contributions-service` and
`/solidaria/<env>/interest-and-contributions-service/m2m-client` of A2 need the values that A1 holds, and MS-03 must
be deployed with this version (it asks RabbitMQ for the scope `solidaria.internal`).
