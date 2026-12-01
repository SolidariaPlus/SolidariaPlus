# Storage, outbox and consumers of member-management-service (KAN-70, KAN-71, KAN-73, KAN-74)

References: KAN-2 §5.1, ADR-001, ADR-002, ADR-007, ADR-049, ADR-081; KAN-15 D-01 §1.1, §1.2; KAN-11 §2.4, §2.5, §5.

## 1. Foundation (KAN-71)

| Layer       | Package          | Rule (`ArchitectureTest`)                                                                          |
| ----------- | ---------------- | -------------------------------------------------------------------------------------------------- |
| Domain      | `domain`         | No Spring, Jakarta, Kafka, Hibernate, AWS, Micrometer, Jackson 3 or JDBC; ports are interfaces     |
| Application | `application`    | Depends on the domain only                                                                         |
| GraphQL     | `api`            | Does not reach `infrastructure`                                                                    |
| Adapters    | `infrastructure` | Sub-packages (`cache`, `config`, `messaging`, `persistence`, `security`, `storage`) have no cycles |

Output ports (`domain/port/output`) cover the database, Kafka (`EventPublisherPort`), Valkey, S3, encryption and
the caller (`CurrentActorPort`). `PortReplacementIntegrationTest` replaces the event and actor ports with mocks.

Typed configuration, validated at startup (a missing value stops the service):

| Class                 | Prefix                                                                                                    |
| --------------------- | --------------------------------------------------------------------------------------------------------- |
| `AppProperties`       | `app.encryption`, `app.cache` (key prefix, TTL), `app.certificates`, `app.restricted-lists`, `app.outbox` |
| `ScreeningProperties` | `app.screening` (`name-threshold` between 0.5 and 1.0)                                                    |

Profiles: `local` (LocalStack, compose), `qa` and `prod` (group `aws`: Secrets Manager and Parameter Store).
Credentials are never in the repository; Hikari and pgjdbc are set so that server error details (which quote
row values) are not logged.

## 2. Persistence (KAN-70)

| Item                    | Where                                                                                                                                                     |
| ----------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Migrations              | `db/migration/V1` to `V6` (members, common bond, status and contact history, eligibility, settlements, certificates, screening, outbox, processed events) |
| Rollback                | `db/rollback/U1` to `U6`, one per migration; `MigrationRollbackIntegrationTest` applies, rolls back and applies again on PostgreSQL                       |
| Transactions            | One per use case (`@Transactional` on the application services); the aggregate, its history, the outbox row and the audit record commit together          |
| Concurrency             | `SELECT ... FOR UPDATE` on the member in every change plus the JPA `version` column; `PersistenceIntegrationTest` runs two changes at once                |
| Constraints and indexes | Unique member number, identity blind index and certificate number; V6 adds indexes for history, search, settlements, matches and retention                |
| Storage failure         | A database error reaches the caller as `DEPENDENCY_UNAVAILABLE` (never as success); only the error type is logged                                         |

Cache aside on Valkey (`<prefix>elig:{memberId}`): TTL `app.cache.eligibility-ttl` (60 s). The value holds rights,
version and restriction codes, never names, identity numbers or contact data. A write after commit replaces the
entry only if its version is newer. The Valkey user may only touch the `mm:` prefix.

`birthDate` and `bondEvidenceDescription` are validated by the API but have no column in data model D-01.

## 3. Publication (KAN-73)

- `MemberRegistered`, `MemberAdmitted`, `MemberSuspended`, `MembershipEnded`, `EligibilityChanged`, the heartbeat and
  `AuditRecord` are written to the `outbox` in the transaction of the change, as the CloudEvent that will be sent.
  Nothing is sent before the commit, and a failed insert rolls the change back (`ResilienceIntegrationTest`).
- Kafka key and `subject` are the `memberId` (`entityId` for audit); topic `member-management.events`,
  `audit.records` and the restricted `member-management.screening`.
- `correlationid`: the `X-Correlation-Id` header when it is a UUIDv7, otherwise a new one; events of one transaction
  share it. Events caused by a consumed event carry its `id` as `causationid`. `traceparent` is the current span.
- `AuditRecord` (`ACTION`) for `CANDIDATE_REGISTERED`, `MEMBER_ADMITTED`, `MEMBER_REJECTED`, `MEMBER_SUSPENDED`,
  `MEMBER_REINSTATED`, `MEMBER_EXCLUDED`, `MEMBER_WITHDREW` (with `amountCents`), `CONTACT_DETAILS_CHANGED` and
  `RESTRICTED_LIST_UPLOADED`; `ACCESS` for `CERTIFICATE_DOWNLOADED`. Actor is the token subject and role; a consumer
  acts as `member-management-service` / `SYSTEM`. Records hold identifiers and codes only.
- Relay: one replica at a time (advisory lock), in order, `acks=all`, idempotent producer. A broker failure stops the
  batch and is retried. A row that Kafka can never accept (too large, invalid topic or serialization) is parked with
  `failed_at`, logged and counted in `member_management_outbox_parked`; the other rows keep flowing.
- Delivery is at least once: consumers deduplicate by CloudEvents `id`.
- Retention (`OutboxRetention`, hourly): delivered rows older than `app.outbox.retention` (7 days, as the topics) and
  `processed_events` older than 14 days are deleted. Pending or parked rows and the newest delivered member event
  (used by the heartbeat) are kept.

## 4. Consumption (KAN-74)

| Event                                             | Topic                               | Effect                              |
| ------------------------------------------------- | ----------------------------------- | ----------------------------------- |
| `BondCertified` / `BondRejected` (MS-02)          | `smart-kyc-onboarding.events`       | Allows admission / rejects          |
| `MemberInArrears` / `ArrearsCleared` (MS-04)      | `interest-and-contributions.events` | Adds / lifts `CONTRIBUTION_ARREARS` |
| `MemberDelinquent` / `DelinquencyCleared` (MS-07) | `portfolio-recovery.events`         | Adds / lifts `CREDIT_DELINQUENCY`   |

1. The record is parsed and checked against the contract (`InboundEventContract`): `specversion`, `id`, producer
   `source`, major version and every required field of the data schema with its type. Unknown fields are ignored.
2. The id is recorded in `processed_events` in the same transaction as the change: a repeated event changes and
   publishes nothing, and a failed attempt rolls the id back so a retry applies it.
3. Eligibility is recalculated and `EligibilityChanged` and the audit record are written in that transaction.

| Record                                                                  | Policy                                                          |
| ----------------------------------------------------------------------- | --------------------------------------------------------------- |
| Other event types of the topic                                          | Ignored                                                         |
| Not JSON, breaks the schema, other producer or major version            | No retry: parked on `<topic>.member-management.dlt` at once     |
| Fails for another reason (member not found, wrong state, database down) | Four retries, one second apart, then the same dead-letter topic |

Logs and the exception messages name the faulty field and never quote the payload. Metrics:
`member_management_kafka_consumer_records_total{result}`, `member_management_kafka_consumer_lag_records`.
Tests: `InboundEventContractTest` (the six examples of the contract and every missing field),
`AsyncApiContractIntegrationTest` (six events, duplicate, effects), `ResilienceIntegrationTest` (retries then DLT),
`OutboxAndConsumerIntegrationTest` (audit, retention, invalid record parked).

Open: a parked record that is replayed after a later fact of the same member can restore an outdated restriction
(ELIGIBILITY.md §8). `UUIDv7` is not enforced on inbound ids (any UUID is accepted).
