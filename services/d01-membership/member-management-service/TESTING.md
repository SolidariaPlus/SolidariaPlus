# Verification of member-management-service (KAN-68)

References: KAN-2 §5.1; KAN-11 §2.5 and §6.4; KAN-15 D-01.

## Commands

```bash
./gradlew :member-management-service:check                 # all tests, domain coverage, style, ArchUnit
./gradlew :member-management-service:test                  # unit, integration and contract tests
./gradlew :member-management-service:architectureTest      # layer rules
./gradlew :member-management-service:jacocoTestReport      # build/reports/jacoco/test/html
```

Docker must be running. The tests start PostgreSQL, Kafka, Valkey and an S3 compatible server; no
cloud account and no mock of MS-01 are involved. A local JWKS endpoint stands for MS-17.

## Traceability

| Acceptance criterion                               | Tests                                                                                                                                      |
| -------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------ |
| Domain and eligibility rules                       | `MemberTest`, `EligibilityCalculatorTest`                                                                                                  |
| Repository on PostgreSQL                           | `MemberRepositoryIntegrationTest`                                                                                                          |
| Registration, admission, suspension, exclusion     | `GraphQlApiIntegrationTest`                                                                                                                |
| Certified and rejected common bond                 | `AsyncApiContractIntegrationTest`, `IdentityIntegrationTest`                                                                               |
| Arrears and delinquency                            | `AsyncApiContractIntegrationTest`                                                                                                          |
| Duplicates (identity, certificate number, events)  | `GraphQlApiIntegrationTest`, `MemberRepositoryIntegrationTest`, `AsyncApiContractIntegrationTest`, `EligibilityPublicationIntegrationTest` |
| Authorization per operation                        | `GraphQlApiIntegrationTest`, `CertificateDownloadIntegrationTest`                                                                          |
| Heartbeat and ordering                             | `EligibilityPublicationIntegrationTest`                                                                                                    |
| Certificate URLs, expiry, no direct bucket access  | `CertificateDownloadIntegrationTest`                                                                                                       |
| Tokens and revoked sessions of MS-17               | `IdentityIntegrationTest`                                                                                                                  |
| Production and consumption against AsyncAPI        | `AsyncApiContractIntegrationTest`                                                                                                          |
| Operations and types against the GraphQL schema    | `GraphQlApiIntegrationTest`, `SchemaConformanceTest`                                                                                       |
| Transaction and outbox failures                    | `ResilienceIntegrationTest`                                                                                                                |
| Retries and dead letter                            | `ResilienceIntegrationTest`                                                                                                                |
| Broker, cache and object storage outages           | `ResilienceIntegrationTest`                                                                                                                |
| No personal data in events                         | `PrivacyAndPerformanceIntegrationTest`                                                                                                     |
| Eligibility read p95 of 100 ms or less (RNF-01-01) | `PrivacyAndPerformanceIntegrationTest`                                                                                                     |

## Quality gates (`ci.yml`)

| Gate                       | How it runs for MS-01                                                         |
| -------------------------- | ----------------------------------------------------------------------------- |
| Format and static analysis | Spotless and Checkstyle, part of `check`                                      |
| Tests                      | Job `backend`, also triggered by changes of `contracts/*/member-management.*` |
| Domain coverage of 80 %    | Task `domainCoverage`, part of `check`                                        |
| Architecture               | Job `architecture` (ArchUnit)                                                 |
| AsyncAPI contract          | JUnit tests of the job `backend`                                              |
| GraphQL breaking changes   | Job `contracts` (GraphQL Inspector against the base commit)                   |

## Evidence (workstation, 2026-11-30)

| Check                              | Result                     |
| ---------------------------------- | -------------------------- |
| `check` with `--rerun-tasks`       | 73 tests, no failure       |
| Line coverage, domain / total      | 100 % / 94.2 %             |
| p95 of `eligibility`, 400 requests | 21 ms (one client, cached) |

The latency test writes its result to `build/eligibility-p95.txt`.

Not yet shown: a run of these gates in GitHub Actions (it needs a push), and the job `contracts`,
which has never been executed.

## Defects found while verifying, and fixed

- Two examples of the AsyncAPI contract (`MemberDelinquent`, `DelinquencyCleared`) had a `loanId`
  that is not a UUID.
- All scheduled tasks shared one thread and the S3 upload had no overall timeout, so a hanging upload
  could stop the publication of events.
- A change that touched only `contracts/` did not run the tests of the service.

## Not covered

| Item                                                     | Why                                              |
| -------------------------------------------------------- | ------------------------------------------------ |
| Restricted-list screening and `ScreeningMatchFound`      | Not implemented (KAN-69)                         |
| Voluntary withdrawal and settlement (RF-01-14, RF-01-15) | Not implemented                                  |
| Identity number check digit (RN-01-02, RF-01-02)         | **Not implemented: any ten digits are accepted** |
| AuditRecord of actions                                   | KAN-73; only certificate access is recorded      |
| Load test with k6 in QA (ADR-103)                        | `load-test.yml` is a placeholder                 |
| API tests against the deployed service in QA             | The service is not deployed yet                  |
| Complexity, duplication and README gates of KAN-11 §6.4  | Not configured in the repository                 |
| 95 % branch coverage of financial rules                  | MS-01 has no financial rule yet                  |
