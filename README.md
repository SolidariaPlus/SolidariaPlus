# SolidariaPlus

Solidaria is a project focused on the management of savings and credit cooperatives, assisting with tasks such as recording savings, granting credit, managing members, handling financial operations, and predicting fraud.

## Table of contents

- [Monorepo layout](#monorepo-layout)
- [Microservices](#microservices)
- [Microservice architecture patterns](#microservice-architecture-patterns)
- [Database architecture patterns](#database-architecture-patterns)
- [Toolchain](#toolchain)
- [Quick start](#quick-start)
- [Run the backend locally](#run-the-backend-locally)
- [Local environment](#local-environment)
- [Backend build conventions](#backend-build-conventions-build-logic)
- [Git conventions](#git-conventions)
- [CI](#ci)

## Monorepo layout

| Path                               | Contents                                                                                    | Build tool              |
| ---------------------------------- | ------------------------------------------------------------------------------------------- | ----------------------- |
| `apps/web`                         | Web client — React + Vite                                                                   | pnpm + Turborepo        |
| `apps/mobile`                      | Mobile client — Expo (React Native)                                                         | pnpm + Turborepo        |
| `apps/desktop`                     | Desktop client — Electron + electron-vite                                                   | pnpm + Turborepo        |
| `apps/auth-portal`                 | Sign-in, MFA and activation pages served by MS-17                                           | pnpm + Turborepo        |
| `packages/*`                       | Shared TS packages: `auth`, `identity-api`, `member-api`, `ui`, `tsconfig`, `eslint-config` | pnpm + Turborepo        |
| `services/dNN-<context>/<service>` | 17 Java 21 / Spring Boot 4 microservices (MS-01 … MS-17)                                    | Gradle                  |
| `libs/*`                           | Shared Java libraries (auto-included when they have a `build.gradle.kts`)                   | Gradle                  |
| `build-logic/`                     | Gradle convention plugins                                                                   | Gradle (included build) |
| `contracts/`                       | OpenAPI / AsyncAPI / GraphQL / Proto contracts                                              | —                       |
| `infra/`, `deploy/`                | Terraform, Helm, n8n                                                                        | —                       |
| `tests/`                           | e2e, functional, load and oracle tests                                                      | —                       |

## Microservices

Each service lives in `services/dNN-<context>/<service>` and belongs to one bounded context.
**Implemented** services contain business logic. **Skeleton** services only have the application
bootstrap, so their responsibility below is the planned scope.

| ID    | Context             | Service                              | Port | Responsibility                                    | Status      |
| ----- | ------------------- | ------------------------------------ | ---- | ------------------------------------------------- | ----------- |
| MS-01 | Membership          | `member-management-service`          | 8081 | Member register, lifecycle, eligibility (GraphQL) | Implemented |
| MS-02 | Membership          | `smart-kyc-onboarding-service`       | 8082 | KYC, onboarding and bond certification            | Skeleton    |
| MS-03 | Savings             | `core-savings-service`               | 8083 | Savings accounts                                  | Implemented |
| MS-04 | Savings             | `interest-and-contributions-service` | 8084 | Interest and member contributions                 | Implemented |
| MS-05 | Credit              | `credit-origination-service`         | 8085 | Credit applications and approval                  | Skeleton    |
| MS-06 | Credit              | `ml-credit-scoring-service`          | 8086 | Credit scoring                                    | Skeleton    |
| MS-07 | Credit              | `portfolio-recovery-service`         | 8087 | Arrears and collection                            | Skeleton    |
| MS-08 | Teller and treasury | `teller-transactions-service`        | 8088 | Counter transactions                              | Skeleton    |
| MS-09 | Teller and treasury | `vault-reconciliation-service`       | 8089 | Vault reconciliation                              | Skeleton    |
| MS-10 | Teller and treasury | `cash-liquidity-forecast-service`    | 8090 | Cash demand forecast                              | Skeleton    |
| MS-11 | Accounting          | `general-ledger-service`             | 8091 | General ledger                                    | Skeleton    |
| MS-12 | Accounting          | `smart-accounting-rules-service`     | 8092 | Accounting rules                                  | Skeleton    |
| MS-13 | Accounting          | `financial-reporting-service`        | 8093 | Financial reports                                 | Skeleton    |
| MS-14 | AML and audit       | `ml-fraud-aml-service`               | 8094 | Fraud and money laundering detection              | Skeleton    |
| MS-15 | AML and audit       | `immutable-audit-ledger-service`     | 8095 | Immutable audit trail                             | Skeleton    |
| MS-16 | AML and audit       | `regulatory-supervision-service`     | 8096 | Regulatory supervision                            | Skeleton    |
| MS-17 | Identity            | `identity-access-service`            | 8097 | OAuth 2.1 / OpenID Connect, MFA, sessions         | Implemented |

Details: [MS-01](./services/d01-membership/member-management-service/README.md),
[MS-03](./services/d02-savings/core-savings-service/README.md),
[MS-04](./services/d02-savings/interest-and-contributions-service/README.md) and
[MS-17](./services/d07-identity/identity-access-service/README.md).

The implemented services and their dependencies:

```mermaid
flowchart LR
    clients["Web and desktop clients"] --> edge["CloudFront and API Gateway"]
    edge --> ms17["MS-17 Identity"]
    edge --> ms01["MS-01 Membership"]
    ms01 -- "member-management.events" --> kafka[("Kafka")]
    kafka --> ms17
    ms17 --> db17[("identity_access")]
    ms01 --> db01[("member_management")]
    ms17 --> valkey[("Valkey")]
    ms01 --> valkey
```

## Microservice architecture patterns

**Applied** means the code is in this repository. **Defined** means the infrastructure is described in
Terraform or Helm; it does not say that it is deployed.

| Pattern                     | How it is used                                                 | Where                                     | Status          |
| --------------------------- | -------------------------------------------------------------- | ----------------------------------------- | --------------- |
| Decomposition by DDD        | Seven bounded contexts and 17 services                         | `services/`                               | Applied         |
| Hexagonal architecture      | Domain isolated behind ports and adapters, checked by ArchUnit | MS-01, MS-17                              | Applied         |
| API gateway                 | `/auth/*` and `/api/*` through CloudFront and an HTTP API      | `infra/terraform/modules/{edge,http-api}` | Defined         |
| Event-driven communication  | CloudEvents on `<producer>.events` Kafka topics                | MS-01, MS-17                              | Applied         |
| Transactional outbox        | Events stored with the business change and relayed afterwards  | MS-01, MS-17                              | Applied         |
| Idempotent consumer         | Processed event ids are recorded to skip duplicates            | MS-01, MS-17                              | Applied         |
| Retry and dead-letter topic | Five attempts with back-off, then a dead-letter topic          | MS-17                                     | Applied         |
| Token-based identity        | MS-17 issues short-lived ES256 JWTs                            | MS-17, `libs/security`                    | Applied         |
| Contract first              | OpenAPI, AsyncAPI and GraphQL contracts                        | `contracts/`                              | Applied         |
| Externalized configuration  | Secrets Manager and Parameter Store (LocalStack on localhost)  | Service profiles                          | Applied         |
| Observability               | Health checks, Prometheus metrics and OpenTelemetry tracing    | `build-logic/`, `deploy/observability/`   | Applied         |
| Shared deployment template  | One Helm chart for every service                               | `deploy/helm/solidaria-service`           | Defined         |
| Circuit breaker             | The Resilience4j BOM is available to the services              | `build-logic/`                            | Not applied yet |
| Saga                        | No distributed transaction is implemented                      |                                           | Not applied yet |

## Database architecture patterns

| Pattern                      | How it is used                                                  | Where                                  | Status   |
| ---------------------------- | --------------------------------------------------------------- | -------------------------------------- | -------- |
| Database per service         | One database and login role per service, no cross-access        | `infra/local/postgres/`, Aurora module | Applied  |
| Versioned schema migrations  | Flyway scripts owned by each service                            | `src/main/resources/db/migration`      | Applied  |
| Transactional outbox table   | `outbox` is written in the business transaction                 | MS-01, MS-17                           | Applied  |
| Inbox (processed events)     | `processed_events` makes consumption idempotent                 | MS-01, MS-17                           | Applied  |
| Idempotency keys             | `idempotency_keys` table and repository, not used by commands   | MS-01                                  | Prepared |
| Optimistic locking           | JPA `@Version` on the member entity                             | MS-01                                  | Applied  |
| Cache-aside                  | Eligibility cached in Valkey for 60 s, PostgreSQL on a miss     | MS-01                                  | Applied  |
| Command and query separation | Separate query services over the same database (not full CQRS)  | MS-01                                  | Partial  |
| Ephemeral key-value state    | Sign-in attempts, rate limits and revoked sessions in Valkey    | MS-17, `libs/security`                 | Applied  |
| Field-level encryption       | Personal data and TOTP secrets are encrypted before storage     | MS-01, MS-17                           | Applied  |
| Blind index                  | Hash column for unique lookup of encrypted identity numbers     | MS-01                                  | Applied  |
| Polyglot persistence         | PostgreSQL and Valkey in use; S3 and DynamoDB modules available | MS-01, `infra/terraform/modules`       | Partial  |

Services never read the database of another service; they exchange data through events and APIs.

## Toolchain

Versions are pinned in [`.tool-versions`](./.tool-versions) (compatible with [mise](https://mise.jdx.dev) and [asdf](https://asdf-vm.com)).

| Tool           | Version       | Pinned in                                                        |
| -------------- | ------------- | ---------------------------------------------------------------- |
| Java (Temurin) | 21.0.13       | `.tool-versions`, Gradle toolchain (`gradle/libs.versions.toml`) |
| Gradle         | 9.6.0         | `gradle/wrapper/gradle-wrapper.properties`                       |
| Node.js        | 24.22.3 (LTS) | `.tool-versions`, `package.json#engines`                         |
| pnpm           | 11.20.0       | `.tool-versions`, `package.json#packageManager` (Corepack)       |
| Docker         | 29.x          | manual install (Docker Desktop / Engine)                         |
| Terraform      | 1.17.2        | `.tool-versions`                                                 |
| Helm           | 4.3.2         | `.tool-versions`                                                 |
| kubectl        | 1.37.2        | `.tool-versions`                                                 |
| AWS CLI        | 2.42.1        | `.tool-versions`                                                 |

Main backend libraries (`gradle/libs.versions.toml`): Spring Boot 4.2, Spring Cloud AWS 4.2, Resilience4j 2.4,
Micrometer and Flyway (Spring Boot BOM), JUnit 6, Testcontainers 2.0, ArchUnit 1.5.

## Quick start

```bash
mise install                         # or: asdf install
corepack enable
pnpm install --frozen-lockfile       # also installs the lefthook Git hooks

./gradlew build                      # backend: compile, Spotless, Checkstyle, tests, JaCoCo
pnpm turbo run lint test             # frontend: ESLint + Vitest/Jest
```

> If Java 21 is not installed, Gradle downloads it automatically (foojay toolchain resolver).

### Common commands

| Goal                         | Command                                        |
| ---------------------------- | ---------------------------------------------- |
| Run one service              | `./gradlew :member-management-service:bootRun` |
| Format Java / Gradle         | `./gradlew spotlessApply`                      |
| Format TS / JSON / YAML / MD | `pnpm format`                                  |
| Web dev server               | `pnpm --filter @solidariaplus/web dev`         |
| Desktop dev                  | `pnpm --filter @solidariaplus/desktop dev`     |
| Mobile (Metro)               | `pnpm --filter @solidariaplus/mobile dev`      |
| Frontend full pipeline       | `pnpm turbo run lint typecheck build test`     |

## Run the backend locally

The implemented backend is MS-17 (identity), MS-01 (members), MS-03 (savings) and MS-04 (interest and
contributions). The other services are skeletons and are not needed.

### Prerequisites

- Docker with Compose, with at least 8 GB of memory assigned.
- Java 21, Node.js 24 and pnpm (see [Toolchain](#toolchain)); run `pnpm install --frozen-lockfile` once.
- On Windows, run the `.sh` scripts and the commands below in Git Bash.
- Free ports: 4566, 5432, 5671-5672, 6379, 8081, 8083, 8084, 8097, 9090, 9094, 9095 and 15672.

### Start everything

1. Stores and brokers. The first start takes about 5 minutes while the Kafka topics and ACLs are created.
   Name the services: the whole `identity` profile also starts Prometheus on port 9090, which is the gRPC
   port of MS-03.

   ```bash
   docker compose --profile identity up -d --wait postgres postgres-provisioner valkey kafka \
     kafka-provisioner rabbitmq rabbitmq-provisioner localstack
   ```

2. Sign-in pages served by MS-17:

   ```bash
   pnpm exec turbo run build --filter=@solidariaplus/auth-portal
   ```

3. One terminal per service, MS-17 first (the others validate its tokens):

   ```bash
   SPRING_PROFILES_ACTIVE=local ./gradlew :identity-access-service:bootRun          # http://localhost:8097/auth
   SPRING_PROFILES_ACTIVE=local ./gradlew :member-management-service:bootRun        # http://localhost:8081
   SPRING_PROFILES_ACTIVE=local ./gradlew :core-savings-service:bootRun             # http://localhost:8083, gRPC 9090
   SPRING_PROFILES_ACTIVE=local ./gradlew :interest-and-contributions-service:bootRun  # http://localhost:8084, gRPC 9095
   ```

   Each one is ready when `<url>/actuator/health/readiness` answers `UP` (MS-17:
   `http://localhost:8097/auth/actuator/health/readiness`). Wait for it before using a client. By default MS-01
   accepts the tokens of the web client (issuer `http://localhost:5173/auth`). To call MS-01 with tokens taken from
   MS-17 directly (step 4), start it with `IDENTITY_ISSUER=http://localhost:8097/auth`; the web client then stops
   working against it.

4. Get a staff token (synthetic users of the `local` profile, password `local-staff-password`). Staff need a
   second factor: sign in once at <http://localhost:8097/auth/login> and add the key shown there to an
   authenticator app. Then pass its current code:

   ```bash
   cd services/d02-savings/interest-and-contributions-service/postman
   TOTP_CODE=<6 digits> node sign-in.mjs staff ana.prue01   # teller; fernanda.prue19 board, isabel.ejem21 accountant
   ```

   A member signs in after MS-01 admits them and a teller issues an activation code (`sign-in.mjs activate`).

5. Stop: `Ctrl+C` in each terminal, then `docker compose --profile identity down` (`-v` also deletes the data).

### Local ports

| Service                       | HTTP | gRPC                   |
| ----------------------------- | ---- | ---------------------- |
| MS-17 identity                | 8097 |                        |
| MS-01 members                 | 8081 |                        |
| MS-03 savings                 | 8083 | 9090                   |
| MS-04 interest, contributions | 8084 | 9095 (`local` profile) |

- **Port 9090:** MS-03 and the Prometheus container of the `identity` profile both use it. If MS-03 fails with
  `Port 9090 was already in use`, run `docker compose --profile identity stop prometheus` and start MS-03 again.
  To keep Prometheus, start MS-03 with `GRPC_SERVER_PORT=9091` and MS-04 with `CORE_SAVINGS_GRPC_ADDRESS=localhost:9091`.
- **MS-04 without the `local` profile** takes gRPC 9090 too and clashes with MS-03.
- **A port still taken:** find the process with `netstat -ano | grep -E ':<port> .*LISTENING'` (last column is the
  PID). Usually it is an earlier `bootRun` that is still running.
- The `postman/run.sh` scripts use the same ports: stop the development services first.

### How the services talk to each other

| From  | To                  | Channel                                           |
| ----- | ------------------- | ------------------------------------------------- |
| MS-01 | MS-17, MS-03, MS-04 | `member-management.events` (Kafka)                |
| MS-17 | MS-03, MS-04        | `identity-access.events`: revoked sessions        |
| MS-04 | MS-03               | gRPC `ListClosingBalances` with an M2M token      |
| MS-04 | MS-03               | `InterestCreditCommand` (RabbitMQ)                |
| MS-04 | MS-01               | `MemberInArrears`, `ArrearsCleared` (Kafka)       |
| MS-08 | MS-04               | contribution payments (Kafka); MS-08 is simulated |

### Tests of the whole backend

Each script starts its own containers and services, so stop the ones above first.

```bash
MS04=services/d02-savings/interest-and-contributions-service
bash $MS04/postman/run.sh         # the four services: functional and communication checks
bash $MS04/postman/run.sh load    # k6 (p95 200 ms) and the accrual of 10,000 accounts (10 minutes)
./gradlew check                   # unit, integration (Testcontainers), architecture and coverage
```

`KEEP=true` leaves services and containers running after the script, to inspect them.

## Local environment

`compose.yaml` runs every infrastructure dependency on localhost, with no AWS account or credential
(KAN-11 §5.2). The profile `identity` starts the dependencies of MS-17: PostgreSQL, Valkey, Kafka
(KRaft, SCRAM and ACLs), RabbitMQ (OAuth 2.0 backend), LocalStack, Prometheus and Grafana.

```bash
cp .env.example .env                              # optional
docker compose --profile identity up -d --wait    # every container must turn healthy
```

Details and endpoints: [`infra/local/README.md`](./infra/local/README.md); shared broker definitions:
[`infra/messaging/README.md`](./infra/messaging/README.md).

## Backend build conventions (`build-logic/`)

- `solidaria.java-conventions` — Java toolchain 21, JUnit 6, JaCoCo (XML + HTML), Spotless
  (Palantir Java Format, ktlint for `*.gradle.kts`) and Checkstyle (`config/checkstyle/checkstyle.xml`).
  `spotlessCheck` and `checkstyle*` run as part of `check`/`build`.
- `solidaria.spring-boot-service` — Spring Boot web/validation, Actuator + Micrometer (Prometheus, OTel tracing),
  BOMs for Spring Cloud AWS, Resilience4j and Testcontainers; produces `build/libs/app.jar`.
- `solidaria.java-library` — shared libraries under `libs/`.

Services opt into extra modules without versions, e.g.
`implementation(libs.spring.cloud.aws.starter.sqs)`, `implementation(libs.bundles.resilience)`,
`implementation(libs.flyway.core)`.

## Git conventions

- **Commits**: Conventional Commits with a Jira key, e.g. `feat(credit): add scoring endpoint KAN-42`
  (`commitlint.config.js`, run by the `commit-msg` hook).
- **Pre-commit** (`lefthook.yml`): Prettier on staged TS/JS/JSON/YAML/MD files and `spotlessApply` on staged
  Java/Kotlin DSL files; fixed files are re-staged automatically.
- **Branches**: the name Jira creates, `feature/kan-<number>-<summary>` (`^feature/kan-[0-9]+-[a-z0-9-]{1,40}$`).
- **PR titles**: Conventional Commits with the Jira key at the start of the subject, e.g.
  `feat(credit): KAN-42 add scoring endpoint`.
- **Releases**: semantic versions from Conventional Commits, tagged `<component>-v<version>` by the
  deployment workflows (`.github/scripts/version.sh`). The desktop client adds `desktop-qa-v*` and
  `desktop-prod-v*`. See [`apps/desktop/README.md`](./apps/desktop/README.md) and
  [`apps/mobile/README.md`](./apps/mobile/README.md).

## First apply in a new AWS account

Learner Lab denies a call that Terraform makes to manage S3 buckets, so Terraform only configures them
by name. `.github/scripts/releases-bucket.sh` (run by `tf.sh` before every plan and apply of A1) creates
the missing ones: `solidaria-<env>-a1-{broker,certificates,restricted-lists,mobile-releases}-<account-id>`.
Production runs in `us-east-1`, where `create-bucket` takes no location constraint. The state bucket
comes from the bootstrap.

## CI

Every pull request into `dev`, `qa` and `main` runs two workflows on GitHub-hosted runners. Their checks are
required status checks in the rulesets of the three branches, so a PR that breaks any gate cannot be merged.

`.github/workflows/pull-request.yml`: `pr-title` and `branch-name` enforce the conventions above. Dependabot and
release-please PRs are exempt, and so are promotion PRs `dev` → `qa` and `qa` → `main` from the branch check.

`.github/workflows/ci.yml` runs each job only for the affected packages; skipped jobs count as passing:

| Job                     | Runs when                             | Checks                                                                   |
| ----------------------- | ------------------------------------- | ------------------------------------------------------------------------ |
| `changes`               | always                                | Detects affected areas and Gradle services                               |
| `format`                | always                                | `pnpm format:check` (Prettier)                                           |
| `frontend`              | `apps/`, `packages/`, root JS files   | `turbo run lint typecheck build --affected`, unit tests with coverage    |
| `static-analysis`       | affected services                     | Spotless and Checkstyle                                                  |
| `architecture`          | affected services                     | `architectureTest` (ArchUnit rules tagged `architecture`)                |
| `unit-tests`            | affected services                     | `unitTest`: tests without containers                                     |
| `integration-tests`     | affected services, after `unit-tests` | `integrationTest`: tests tagged `integration` (Testcontainers)           |
| `contracts`             | `contracts/`                          | OpenAPI, AsyncAPI, GraphQL and Microcks documents                        |
| `contract-tests`        | `contracts/` or MS-01                 | `contractTest`: producers and consumers against `contracts/`             |
| `coverage`              | affected services, after the tests    | JaCoCo 80 % gates over the data of the test jobs                         |
| `functional-tests`      | MS-17, into `qa` and `main`           | Postman collection with newman against the service and its stores        |
| `functional-tests-ms01` | MS-01, not on pull requests to `dev`  | Postman collections with newman against the service and its stores       |
| `load-ms01`             | MS-01, after the functional tests     | k6 of the eligibility query against the service and its stores           |
| `functional-tests-ms04` | MS-04, not on pull requests to `dev`  | MS-17, MS-01, MS-03 and MS-04 together: Postman, gRPC and events         |
| `load-ms04`             | MS-04, after the functional tests     | k6 of the outstanding dues and time of the daily accrual                 |
| `k6-scripts`            | `tests/load/`                         | `k6 inspect` of the load scripts (the load itself runs after deploying)  |
| `codeql`                | always                                | CodeQL for Actions, Java/Kotlin and JavaScript/TypeScript                |
| `trivy-config`          | Dockerfiles, compose, Helm, Terraform | `trivy config` (HIGH, CRITICAL)                                          |
| `trivy-image`           | affected services                     | Builds each service image and runs `trivy image` (HIGH, CRITICAL, fixed) |
| `compose`               | `compose.yaml`                        | `docker compose config`                                                  |
| `helm`                  | `deploy/helm/`, service `helm/`       | `helm lint --strict` and `kubeconform` on the rendered manifests         |
| `terraform`             | `infra/terraform/`                    | `terraform fmt -check`, `terraform validate`, `tflint`                   |
| `ci-passed`             | always                                | Fails when any job above failed or was cancelled                         |

Changes to `build-logic/`, `gradle/`, `libs/`, `settings.gradle.kts`, `.tool-versions` or `ci.yml` itself mark
every service as affected. Run the backend gates locally with `./gradlew check` (it includes `architectureTest`).

Dependabot (`.github/dependabot.yml`) opens weekly grouped updates against `dev`, and secret scanning with push
protection is enabled on the repository.
