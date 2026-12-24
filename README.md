# SolidariaPlus

Solidaria is a project focused on the management of savings and credit cooperatives, assisting with tasks such as recording savings, granting credit, managing members, handling financial operations, and predicting fraud.

## Table of contents

- [Monorepo layout](#monorepo-layout)
- [Microservices](#microservices)
- [Microservice architecture patterns](#microservice-architecture-patterns)
- [Database architecture patterns](#database-architecture-patterns)
- [Toolchain](#toolchain)
- [Quick start](#quick-start)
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
| MS-03 | Savings             | `core-savings-service`               | 8083 | Savings accounts                                  | Skeleton    |
| MS-04 | Savings             | `interest-and-contributions-service` | 8084 | Interest and member contributions                 | Skeleton    |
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

Details: [MS-01](./services/d01-membership/member-management-service/README.md) and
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
