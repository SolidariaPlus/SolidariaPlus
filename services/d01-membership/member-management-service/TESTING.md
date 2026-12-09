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
| Identity number check digit (RF-01-02)             | `IdentityNumberRulesTest`                                                                                                                  |
| Restricted lists: invalid files, matches, retries  | `CsvRestrictedListParserTest`, `ScreeningPolicyTest`, `RestrictedListScreeningIntegrationTest`                                             |
| Screening topic ACLs and bucket definition         | `RestrictedScreeningInfrastructureTest`                                                                                                    |
| Voluntary withdrawal and dual control              | `SettlementTest`, `WithdrawalIntegrationTest`                                                                                              |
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

## Evidence (workstation, 2026-12-01)

| Check                                      | Result                                              |
| ------------------------------------------ | --------------------------------------------------- |
| `check` of the service                     | No failure                                          |
| End to end with MS-17 and the local broker | Passed, including screening and withdrawal          |
| Topic ACLs against the local broker        | MS-14 reads; others cannot read; MS-14 cannot write |
| k6 `member-eligibility.js`, 5 users, 30 s  | p95 85 ms, 4044 checks passed                       |
| p95 of `eligibility` in the test suite     | Written to `build/eligibility-p95.txt`              |

## Against a deployed environment

```bash
# Functional checks (skipped unless QA_BASE_URL is set)
QA_BASE_URL=https://<api-id>.execute-api.us-west-2.amazonaws.com QA_TELLER_TOKEN=<token> \
  ./gradlew :member-management-service:test --tests '*QaFunctionalTest'

# Load: baseline, then five times the baseline with VUS=25 DURATION=10m
k6 run -e BASE_URL=https://<api-id>.execute-api.us-west-2.amazonaws.com -e TOKEN=<token> -e MEMBER_ID=<id> \
  tests/load/member-eligibility.js
```

## Defects found while verifying, and fixed

- Two examples of the AsyncAPI contract had a `loanId` that is not a UUID.
- All scheduled tasks shared one thread and the S3 upload had no overall timeout.
- A change that touched only `contracts/` did not run the tests of the service.
- Any ten digits were accepted as an identity number.
- One member whose data could not be read held back the screening of a whole list.

## Not covered

| Item                                                    | Why                                                       |
| ------------------------------------------------------- | --------------------------------------------------------- |
| Run of the gates in GitHub Actions                      | Needs the push of this change                             |
| Load and functional tests against QA                    | The service is not deployed; `load-test.yml` is unchanged |
| Bucket and ACL checks in AWS                            | Only the definitions and the local broker were verified   |
| AuditRecord of actions                                  | KAN-73; only certificate access is recorded               |
| Complexity, duplication and README gates of KAN-11 §6.4 | Not configured in the repository                          |
| 95 % branch coverage of financial rules                 | Not measured for the settlement                           |

## Postman

`postman/member-management.postman_collection.json` is the GraphQL collection, run by hand in Postman. Import it
with an environment of `postman/environments` (`local`, `qa` or `prod`) and set `baseUrl` to the public URL of the
API (and `originVerify` when the entry needs the edge header). The environments hold no secrets. The `Smoke`
folder is read only and valid in every environment; the other folders need `tellerAccessToken` and
`memberAccessToken` (sign in with the identity-access collection). The pipeline does not run these collections.
