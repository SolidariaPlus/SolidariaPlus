# MS-03 tests

| Level                                    | Where                                                                     | Command                                            |
| ---------------------------------------- | ------------------------------------------------------------------------- | -------------------------------------------------- |
| Unit (domain, application, ports mocked) | `src/test/java/.../domain`, `.../application`                             | `./gradlew :core-savings-service:test`             |
| Property (jqwik, RNF-03-06)              | `domain/SavingsAccountPropertyTest`                                       | same                                               |
| Architecture (ArchUnit, RNF-MNT-01)      | `ArchitectureTest`, `HexagonalArchitectureTest`                           | `./gradlew :core-savings-service:architectureTest` |
| Adapters on real PostgreSQL              | `adapter/output/jdbc/*IntegrationTest`                                    | `test` (needs Docker)                              |
| Outbox relay on PostgreSQL + Kafka       | `adapter/output/outbox/OutboxRelayIntegrationTest`                        | `test` (needs Docker)                              |
| Concurrency (20 threads, ADR-008)        | `application/command/ConcurrentDebitIntegrationTest`                      | `test` (needs Docker)                              |
| Backend end to end (use cases + schema)  | `e2e/SavingsLifecycleIntegrationTest`                                     | `test` (needs Docker)                              |
| Functional (Postman)                     | `postman/core-savings.postman_collection.json`                            | see below                                          |
| Load (k6)                                | `tests/load/core-savings-grpc.js`, `tests/load/core-savings-statement.js` | see below                                          |

Coverage gate: `./gradlew :core-savings-service:check` requires 85 % of lines and branches in `domain` and `application`.

## Full local run

`postman/run.sh` starts the stores and brokers of `compose.yaml`, MS-01, this service and a token issuer that stands
for MS-17. It runs the gRPC checks, the Postman collection and the event checks (MemberAdmitted, interest command,
LoanClosed, EligibilityChanged, SessionRevoked). CI runs the same script.

```
bash services/d02-savings/core-savings-service/postman/run.sh        # functional and integration
bash services/d02-savings/core-savings-service/postman/run.sh load   # k6, RATE and DURATION override
```

Event contract tests: `./gradlew :core-savings-service:contractTest`.

## Postman

```
docker compose -f e2e/docker-compose.yml up -d
# start the service (see the header of docker-compose.yml), then:
newman run postman/core-savings.postman_collection.json -e postman/core-savings.local.postman_environment.json \
  --folder Smoke
```

Fill `memberAccessToken`, `tellerAccessToken`, `accountantAccessToken`, `memberAccountId` and `otherAccountId`
in the environment to run the other folders. The GraphQL requests follow `contracts/graphql/core-savings.graphql`.

## k6

```
docker run --rm --network host -v "$PWD:/w" -w /w/tests/load grafana/k6 run \
  -e GRPC_ADDR=localhost:9090 -e ACCOUNT_ID=<uuid> -e TOKEN=<token> -e PROFILE=L1 core-savings-grpc.js
docker run --rm --network host -v "$PWD:/w" -w /w/tests/load grafana/k6 run \
  -e BASE_URL=http://localhost:8083 -e ACCOUNT_ID=<uuid> -e TOKEN=<token> -e PROFILE=L2 core-savings-statement.js
```

L1 is 150 req/s, L2 is 750 req/s. Thresholds: p95 <= 150 ms for gRPC writes, <= 300 ms for the statement,
and zero unexpected 5xx.
