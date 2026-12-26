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
| `member`                                                                              | TELLER, BOARD                      |
| `members`                                                                             | TELLER, BOARD                      |
| `registerCandidate`                                                                   | TELLER                             |
| `admitMember`, `rejectCandidate`, `suspendMember`, `reinstateMember`, `excludeMember` | BOARD                              |
| `requestRestrictedListUpload`                                                         | BOARD with function COMPLIANCE     |
| `requestWithdrawal`, `authorizeWithdrawal`                                            | BOARD (two different people)       |

Errors carry `extensions.code`: `VALIDATION_FAILED`, `FORBIDDEN`, `MEMBER_NOT_FOUND`,
`MEMBER_NOT_ELIGIBLE`, `BOND_NOT_CERTIFIED`, `IDENTITY_NUMBER_INVALID`,
`IDENTITY_NUMBER_ALREADY_REGISTERED`, `ASSEMBLY_MINUTES_REQUIRED`, `CONCURRENT_MODIFICATION`,
`DEPENDENCY_UNAVAILABLE`. Messages never contain submitted values. A request without a valid token
gets HTTP 401.

`members` is ordered by member number with cursor pagination (1 to 100 per page; `last` or `before`
page backwards).

Not delivered yet: the AuditRecord of actions (KAN-73; only certificate access is recorded so far).
`birthDate` and `bondEvidenceDescription` are validated but data model D-01 has no column for them.

`registerCandidate` accepts only identity numbers with a valid Ecuadorian check digit (RN-01-02):
province 01 to 24 or 30, third digit below 6 and a modulo-10 check digit.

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

## Restricted-list screening (RF-01-18, ADR-081, KAN-69)

### Flow

```
Compliance delegate ── requestRestrictedListUpload ──> { listId, presignedUrl (5 minutes) }
Compliance delegate ── PUT list.csv ─────────────────> private bucket restricted-lists
MS-01 (every 5 s)   ── read, validate, screen ───────> screening_matches + outbox
outbox relay        ─────────────────────────────────> member-management.screening ──> MS-14
```

### File format

CSV, UTF-8, at most 5 MB and 10 000 rows, `Content-Type: text/csv`:

```csv
entry_ref,identity_number,full_name
UN-2026-001,1710034065,
UN-2026-002,,"Mora Vera, Ana"
```

- `entry_ref` is unique in the file, up to 64 characters of `A-Z a-z 0-9 . _ : / -`. It is published,
  so it may not contain ten digits in a row or a word of the name.
- Each row needs an identity number, a name or both.

```bash
curl -X PUT -H "Content-Type: text/csv" --data-binary @list.csv "<presignedUrl>"
```

### Matching

| Match type        | When                                                       | Score |
| ----------------- | ---------------------------------------------------------- | ----- |
| `IDENTITY_NUMBER` | The identity number is equal                               | 1.0   |
| `NAME_SIMILARITY` | Jaro-Winkler similarity of the names reaches the threshold | 0 - 1 |

Names are compared without accents, case, punctuation or word order. The threshold is
`app.screening.name-threshold` (`SCREENING_NAME_THRESHOLD`, default 0.92). **Compliance should confirm
it:** lower finds more variants and more false positives.

### When screening runs

- After each upload, against every candidate and member who has not left.
- When a member is admitted, against every list in force.
- Every screened list stays in force; there is no operation to retire or replace one.

| List status      | Meaning                                                             |
| ---------------- | ------------------------------------------------------------------- |
| `PENDING_UPLOAD` | The URL was issued                                                  |
| `SCREENING`      | In force, being screened; also while a member could not be screened |
| `SCREENED`       | Done                                                                |
| `REJECTED`       | Invalid file; `status_detail` holds a reason code                   |
| `EXPIRED`        | Nothing was uploaded in time                                        |

The status is in table `restricted_lists`; the contract has no query for it. A failed run is retried
until it succeeds, and a match is stored and published only once.

### Protection

- `ScreeningMatchFound` carries `memberId`, `screeningRunId`, `listId`, `listEntryRef`, `matchType`,
  `score` and `detectedAt`; never a name or identity number. Logs carry identifiers and reason codes.
- Topic `member-management.screening`: only MS-01 writes it and only MS-14 (`ml-fraud-aml-service`)
  reads it (`infra/messaging/kafka/acls.conf`).
- The bucket is private and encrypted with its own KMS key. AWS Academy gives every pod the same node
  role, so IAM cannot restrict the bucket to MS-01 alone there.
- Create the bucket once before the first `apply` (omit the last option in `us-east-1`):

```bash
aws s3api create-bucket --bucket solidaria-<env>-a1-restricted-lists-<account-id> --region <region> \
  --create-bucket-configuration LocationConstraint=<region>
```

## Voluntary withdrawal (RF-01-14, RF-01-15)

1. A director calls `requestWithdrawal` with `positionCents` and `obligationsCents`. Obligations above
   the position are refused. The member gets `SETTLEMENT_IN_PROGRESS` and may not transact.
2. A **different** director calls `authorizeWithdrawal`. The member becomes Withdrawn and
   `MembershipEnded` (`WITHDRAWN`) is published; MS-17 disables the account.

The amounts are entered by hand until the savings and credit services provide them. There is no
operation to cancel a pending request.

## Integration with MS-17 identity-access-service

1. A teller registers a candidate; the Board admits them after `BondCertified`. MS-02 does not exist yet:
   with `app.simulation.bond-certification.enabled` (profiles `local` and `qa` only) this service publishes
   that decision itself on the topic of MS-02. Production refuses to start with the property enabled, and
   only localhost and QA grant the ACL (`infra/messaging/kafka/acls.nonprod.conf`).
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

From the repository root, in Git Bash, each service in its own terminal:

```bash
docker compose --profile identity up -d --wait postgres postgres-provisioner valkey kafka \
  kafka-provisioner rabbitmq rabbitmq-provisioner localstack
./gradlew :identity-access-service:bootRun --args='--spring.profiles.active=local'
./gradlew :member-management-service:bootRun --args='--spring.profiles.active=local'
pnpm --filter @solidariaplus/web dev        # proxies /auth and /api/membership/member-management

# Only if the simulated certification is disabled
sh infra/local/scripts/publish-bond-certified.sh <memberId>
```

Port `8081`; see [Local ports](../../../README.md#local-ports) for the other services.

### A certificate link answers `NoSuchKey`

LocalStack (community edition) keeps no S3 object across a restart, but PostgreSQL keeps the rows of
`contribution_certificates`. MS-01 then signs links to files that no longer exist. After restarting LocalStack,
delete the local rows; the running service renders every certificate again within seconds (issue date: today).

```bash
docker compose --profile identity exec postgres \
  psql -U postgres -d member_management -c "DELETE FROM contribution_certificates"

# Check: one object per active member
docker compose --profile identity exec localstack \
  awslocal s3 ls s3://contribution-certificates --recursive
```

Then ask for the link again: each one expires after 5 minutes. This applies to localhost only.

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
bash services/d01-membership/member-management-service/postman/run.sh        # functional (Postman)
bash services/d01-membership/member-management-service/postman/run.sh load   # load (k6)
```

What each acceptance criterion is tested by, the quality gates and the evidence are in
[TESTING.md](TESTING.md).

Observability signals are described in [OBSERVABILITY.md](OBSERVABILITY.md).
