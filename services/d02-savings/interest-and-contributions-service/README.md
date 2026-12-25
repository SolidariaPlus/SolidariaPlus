# interest-and-contributions-service (MS-04)

- Bounded context: `d02-savings` (AWS account A2)
- Stack: Java 21 · Spring Boot 4
- Base package: `com.solidariaplus.savings.interestandcontributions`
- Local ports: HTTP `8084`, gRPC `9095` with the `local` profile (MS-03 takes `9090`)

## Estructura

`domain` (pure rules) ← `application` (use cases and ports) ← `adapter` (`in`, `output`, `config`).
ArchUnit verifies the dependency direction.

## Contracts

- gRPC: `contracts/proto/solidariaplus/deposits/contributions/v1/interest_and_contributions.proto`
- GraphQL: `contracts/graphql/interest-and-contributions.graphql`
- Events and commands: `contracts/asyncapi/interest-and-contributions.asyncapi.yaml`

## Local development

```bash
./gradlew :interest-and-contributions-service:bootRun --args="--spring.profiles.active=local"
./gradlew :interest-and-contributions-service:check
```

Health: <http://localhost:8084/actuator/health> · Metrics: <http://localhost:8084/actuator/prometheus>

## Jobs

`--spring.batch.job.enabled=true --spring.batch.job.name=<job>`: `daily-accrual` (optional `date=YYYY-MM-DD`),
`monthly-credit` (optional `month=YYYY-MM`) or `ordinary-dues-issue` (optional `period=YYYY-MM`). All are safe to repeat.

The `local` and `qa` profiles also load synthetic data (`db/seed`).
