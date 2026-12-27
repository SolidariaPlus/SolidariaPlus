# teller-transactions-service (MS-08)

Unified transactional interface for teller operations: deposits, withdrawals, collections, receipts, and reversals.

- Bounded context: `d04-teller-treasury` (cuenta A2)
- Stack: Java 21 · Spring Boot 4 · PostgreSQL · Valkey · Kafka
- Base package: `com.solidariaplus.tellertreasury.tellertransactions`
- Local port: `8088`
- Contracts: `contracts/graphql/teller-transactions.graphql`, `contracts/asyncapi/teller-transactions.asyncapi.yaml`
- Calls MS-03 (credit and debit) and MS-04 (outstanding installments) via gRPC; does not expose gRPC endpoints.

## Local Development

With `docker compose up -d` and MS-17 running:

```bash
./gradlew :teller-transactions-service:bootRun --args='--spring.profiles.active=local'
./gradlew :teller-transactions-service:test
./gradlew :teller-transactions-service:check
```

Health check: <http://localhost:8088/actuator/health>

## Tests

| What                                                      | How                                                      | Job CI                                       |
| --------------------------------------------------------- | -------------------------------------------------------- | -------------------------------------------- |
| Unit test and ArchUnit                                    | `./gradlew :teller-transactions-service:check`           | `Backend · unit tests`, `architecture tests` |
| Sagas, resolvers, and 50 concurrent transactions          | `./gradlew :teller-transactions-service:integrationTest` | `Backend · integration tests`                |
| Functional tests using Newman (teller, board, and member) | `bash postman/run.sh`                                    | `Functional tests · MS-08`                   |
| Load testing with k6: p95 ≤ 400 ms and p99 ≤ 800 ms       | `bash postman/run.sh load`                               | `Load test · k6 (MS-08, local stack)`        |

`postman/run.sh` aunches MS-17, MS-01, MS-03, MS-04, and MS-08 using `compose.yaml`
(can be executed from any directory; requires Docker, Java 21, Node, and available ports for the local stack).
