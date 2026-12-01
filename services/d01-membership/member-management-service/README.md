# member-management-service (MS-01)

Member register, lifecycle and eligibility of bounded context D-01. Java 21, Spring Boot 4,
PostgreSQL (`member_management`), Kafka, Valkey. Port `8081`.

## Structure

| Package          | Content                                                                  |
| ---------------- | ------------------------------------------------------------------------ |
| `domain`         | `Member` aggregate, eligibility rules, events, error codes, output ports |
| `application`    | Use cases, queries, heartbeat, metrics                                   |
| `api`            | GraphQL controllers, inputs, views, error mapping                        |
| `infrastructure` | JPA and JDBC adapters, Kafka, Valkey, security, encryption, S3           |

ArchUnit rules (`ArchitectureTest`) keep the domain free of frameworks and the layers one-way.

## GraphQL API

Endpoint `/api/membership/member-management/graphql`. The schema served is
[`contracts/graphql/member-management.graphql`](../../../contracts/graphql/member-management.graphql),
copied into the jar by the build; there is no second copy.

Every request needs an access token of MS-17 (ES256, audience `solidaria-api`). Roles come from the
claim `roles`, board functions from `fn`, and the member of the token from `mid`.

| Operation                                                                             | Allowed                            |
| ------------------------------------------------------------------------------------- | ---------------------------------- |
| `me`, `updateMyContactDetails`                                                        | MEMBER                             |
| `eligibility`, `certificateDownload`                                                  | TELLER, BOARD, MEMBER (own record) |
| `member`                                                                              | TELLER, BOARD, ACCOUNTANT          |
| `members`                                                                             | TELLER, BOARD                      |
| `registerCandidate`                                                                   | TELLER                             |
| `admitMember`, `rejectCandidate`, `suspendMember`, `reinstateMember`, `excludeMember` | BOARD                              |
| `requestRestrictedListUpload`                                                         | BOARD with function COMPLIANCE     |

Errors carry `extensions.code`: `VALIDATION_FAILED`, `FORBIDDEN`, `MEMBER_NOT_FOUND`,
`MEMBER_NOT_ELIGIBLE`, `BOND_NOT_CERTIFIED`, `IDENTITY_NUMBER_INVALID`,
`IDENTITY_NUMBER_ALREADY_REGISTERED`, `ASSEMBLY_MINUTES_REQUIRED`, `CONCURRENT_MODIFICATION`,
`DEPENDENCY_UNAVAILABLE`. Messages never contain submitted values. A request without a valid token
gets HTTP 401.

`members` is ordered by member number with cursor pagination (1 to 100 per page; `last` or `before`
page backwards).

Not delivered yet: screening of restricted lists and their bucket (KAN-69), and the AuditRecord of
actions (KAN-73; only certificate access is recorded so far). `birthDate` and
`bondEvidenceDescription` are validated but data model D-01 has no column for them.

## Events

Published on `member-management.events` through the outbox, as CloudEvents 1.0 defined in
`contracts/asyncapi/member-management.asyncapi.yaml`: `MemberRegistered`, `MemberAdmitted`,
`MemberSuspended`, `MembershipEnded`, `EligibilityChanged`, `EligibilityHeartbeat`.

| Consumed                                 | Topic                               | Effect                                       |
| ---------------------------------------- | ----------------------------------- | -------------------------------------------- |
| `BondCertified`, `BondRejected`          | `smart-kyc-onboarding.events`       | Allows admission, or rejects the candidate   |
| `MemberInArrears`, `ArrearsCleared`      | `interest-and-contributions.events` | Adds or lifts `CONTRIBUTION_ARREARS`         |
| `MemberDelinquent`, `DelinquencyCleared` | `portfolio-recovery.events`         | Adds or lifts `CREDIT_DELINQUENCY`           |
| `SessionRevoked`                         | `identity-access.events`            | Rejects the revoked tokens until they expire |

A record that keeps failing is retried four times and parked on `<topic>.member-management.dlt`.

The eligibility rules, heartbeat, cache and consumer contract are in [ELIGIBILITY.md](ELIGIBILITY.md).

## Contribution certificates (RF-01-12, KAN-67)

The certificate is a PDF that states the certificate number, the holder, the member number and the
date of issue. It evidences accumulated contributions and never presents the holder as owner of share
capital (RN-01-11). It is written in Spanish, the language of the members, and states no amount:
balances belong to MS-04.

### Presigned URL with background processing

```
admitMember ──> members (ACTIVE, certificate number)
                    │  every 5 s, CertificateGenerationService
                    ▼
          render PDF ──> private S3 bucket ──> contribution_certificates

certificateDownload ──> permission ──> AuditRecord (outbox) ──> presigned GET, 5 minutes
client ───────────────────────────────────────────────────────> S3
```

- **Background:** every Active member without a current certificate gets one, including members
  admitted before this feature. A failure is retried on the next run and counted in
  `member_management_certificate_generation_total{result="failure"}`.
- **Request path:** the service renders and uploads nothing; it only signs a link. The file never
  passes through the service.

### Query

```graphql
query {
  certificateDownload(memberId: "<memberId>") {
    downloadUrl
    expiresAt
  }
}
```

| Caller                          | Result              |
| ------------------------------- | ------------------- |
| MEMBER, own `memberId`          | Link                |
| TELLER, BOARD                   | Link for any member |
| MEMBER, another `memberId`      | `FORBIDDEN`         |
| ACCOUNTANT, EXTERNAL_CONSULTANT | `FORBIDDEN`         |

| Error code               | Meaning                                                        |
| ------------------------ | -------------------------------------------------------------- |
| `MEMBER_NOT_FOUND`       | Unknown member                                                 |
| `MEMBER_NOT_ELIGIBLE`    | The member is not Active                                       |
| `DEPENDENCY_UNAVAILABLE` | Still being generated (retry in a few seconds) or S3 not ready |
| `ACCESS_RECORD_FAILED`   | The access could not be recorded, so no link is issued         |

### Security

- The response holds only `downloadUrl` and `expiresAt`. No credential, bucket name or object key is
  returned as a field. A presigned URL necessarily shows the object path and the access key id of the
  signer, never a secret; the path holds identifiers only, no personal data.
- The URL is valid for 5 minutes and downloads as `certificate-<number>.pdf`. Anyone who holds it can
  use it until it expires, so clients must not store or share it.
- The bucket is private (public access blocked, encrypted at rest, with a KMS key in AWS). An unsigned request gets 403.
- Every delivered link is recorded as `AuditRecord` (`ACCESS`, `CERTIFICATE_DOWNLOADED`) on
  `audit.records`, committed before the link is returned (ADR-006). Denied requests are not recorded.
- Logs hold the member id and the error type; never URLs or names.

### Storage

| Environment | Bucket                                                                                 |
| ----------- | -------------------------------------------------------------------------------------- |
| local       | `contribution-certificates` in LocalStack, created by `infra/local/localstack/init.sh` |
| qa, prod    | `solidaria-<env>-a1-certificates-<account>` (Terraform), name from Parameter Store     |

In QA and Production the bucket is encrypted with its own customer managed KMS key. AWS Academy
does not let Terraform manage the bucket itself, so create it once before the first `apply`
(omit the last option in `us-east-1`):

```bash
aws s3api create-bucket --bucket solidaria-<env>-a1-certificates-<account-id> --region <region> \
  --create-bucket-configuration LocationConstraint=<region>
```

LocalStack does not enforce bucket permissions, so an unsigned URL also answers on localhost. The
refusal of unsigned, tampered and expired requests is covered by `CertificateDownloadIntegrationTest`
against an S3 compatible server that does enforce them.

## Integration with MS-17 identity-access-service

1. A teller registers a candidate; the Board admits them after `BondCertified`.
2. MS-17 consumes `MemberAdmitted` and creates the member account.
3. A teller issues an activation code in MS-17 and the member sets a password.
4. The member signs in; the token's `mid` is the `memberId` of this service.
5. On sign-out MS-17 publishes `SessionRevoked` and this service rejects the token.

## Data protection

Names, identity number and contact data are encrypted with AES-256-GCM; the identity number is also
indexed with HMAC-SHA256 under a second key. Both keys are in the secret
`/solidaria/<env>/member-management-service/field-encryption-key` (`aesKey`, `blindIndexKey`).
Changing them makes the stored data unreadable. Events carry no personal data.

## Run locally

```bash
docker compose --profile identity up -d --wait
./gradlew :identity-access-service:bootRun --args='--spring.profiles.active=local'
./gradlew :member-management-service:bootRun --args='--spring.profiles.active=local'
pnpm --filter @solidariaplus/web dev        # proxies /auth and /api/membership/member-management

# MS-02 does not exist yet: certify the common bond of a registered candidate
sh infra/local/scripts/publish-bond-certified.sh <memberId>
```

GraphiQL is enabled in the `local` profile only. The issuer expected there is
`http://localhost:5173/auth`, so sign in through the web proxy.

## QA and Production

Profiles `qa` and `prod` read database, cache and broker credentials from Secrets Manager and
Parameter Store (`application-{aws,qa,prod}.yml`). Terraform (`infra/terraform/envs/<env>/a1` and
`a1-platform`) creates the ECR repository, database, cache user and secrets. The shared chart deploys
the service with `helm/values*.yaml`: a push to `qa` deploys it, and `promote-prod.yml` copies the
tested digest to Production. Before the first deployment, apply Terraform so that the broker gets the
topics and ACLs of `infra/messaging/kafka`.

| Variable (outside the profiles)      | Use                     |
| ------------------------------------ | ----------------------- |
| `DATABASE_URL`, `_USER`, `_PASSWORD` | PostgreSQL              |
| `KAFKA_BOOTSTRAP_SERVERS`            | Kafka                   |
| `REDIS_HOST`, `_PORT`, `_PASSWORD`   | Valkey                  |
| `IDENTITY_JWKS_URI`, `_ISSUER`       | Tokens of MS-17         |
| `ENCRYPTION_KEY`, `BLIND_INDEX_KEY`  | 32 bytes in Base64 each |

## Tests

```bash
./gradlew :member-management-service:check   # unit, integration (Docker), architecture, style
```

What each acceptance criterion is tested by, the quality gates and the evidence are in
[TESTING.md](TESTING.md).

Observability signals are described in [OBSERVABILITY.md](OBSERVABILITY.md).
