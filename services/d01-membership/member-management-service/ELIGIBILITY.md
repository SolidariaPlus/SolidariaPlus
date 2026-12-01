# Eligibility: decision, events and freshness (KAN-66)

References: KAN-2 §5.1, ADR-001, ADR-002, ADR-009; KAN-15 D-01 §1.1; KAN-7 RF-01-08 to RF-01-10,
RN-01-06 to RN-01-08, RNF-01-01.

## 1. Decision

One place decides it: `domain/service/EligibilityCalculator`.

| Fact                     | Source                                            | `canTransact` | `canApplyForCredit` | `canVote` |
| ------------------------ | ------------------------------------------------- | ------------- | ------------------- | --------- |
| Status not Active        | MS-01 lifecycle                                   | no            | no                  | no        |
| `CONTRIBUTION_ARREARS`   | `MemberInArrears` / `ArrearsCleared` (MS-04)      | yes           | no                  | no        |
| `CREDIT_DELINQUENCY`     | `MemberDelinquent` / `DelinquencyCleared` (MS-07) | yes           | no                  | yes       |
| `SETTLEMENT_IN_PROGRESS` | MS-01 withdrawal (KAN-67, no producer yet)        | no            | no                  | yes       |

- `restrictions` lists the status (`PENDING`, `SUSPENDED`, `EXCLUDED`, `WITHDRAWN`, none when Active)
  and every reported fact. Reported facts survive status changes.
- Restrictions combine: a right is granted only if no restriction removes it.
- The certified common bond is a precondition of admission (`BOND_NOT_CERTIFIED`), not a restriction:
  `BondCertified` alone does not change the decision. `BondRejected` withdraws the candidate.
- Arrears do not stop transactions, so the member can still pay the contributions owed.

## 2. EligibilityChanged

- Written to the outbox in the same transaction that updates the `eligibility` row.
- Published only when the decision (rights or restrictions) changes. A repeated notice, a repeated
  event id or lifting an absent restriction publishes nothing. Contact updates publish nothing.
- `version` starts at 1 at registration and grows by one per change. The member row is locked while it
  changes, so versions have no gaps and no duplicates.
- Registration publishes `MemberRegistered` only: the first `EligibilityChanged` of a member has
  version 2. A consumer that does not know a member must treat them as not eligible.
- Order: the Kafka key is `memberId` and only one replica relays the outbox at a time (PostgreSQL
  advisory lock). A failed send stops the batch, so nothing overtakes it.

## 3. EligibilityHeartbeat

Every minute, key and subject `heartbeat`, topic `member-management.events`.

| Field         | Meaning                                                                           |
| ------------- | --------------------------------------------------------------------------------- |
| `watermark`   | Instant of the last member event delivered to Kafka; `emittedAt` if there is none |
| `lastEventId` | CloudEvents `id` of that event; omitted if there is none                          |
| `emittedAt`   | Instant the heartbeat was created                                                 |

The heartbeat goes through the same outbox, behind any pending event. With several MS-01 replicas
each one emits its own, so consumers receive at least one per minute.

## 4. Query and cache

- GraphQL `eligibility(memberId)`: TELLER, BOARD, or the member for their own record.
- Cache aside on Valkey key `mm:elig:{memberId}`, TTL 60 s. A cache hit takes no database connection.
- After a commit that changes eligibility the new value replaces the cached one. Every write compares
  versions atomically, so a slow reader cannot put an older value back.
- If Valkey is down, Aurora answers. If the write after a commit fails, the old value lives at most
  the TTL.

## 5. Observability

| Signal                                                | Alert                                                |
| ----------------------------------------------------- | ---------------------------------------------------- |
| `member_management_eligibility_heartbeat_age_seconds` | `MemberEligibilityHeartbeatStale` (> 120 s)          |
| `member_management_eligibility_event_delay_seconds`   | `MemberEligibilityEventsDelayed` (> 60 s)            |
| `member_management_kafka_consumer_lag_records`        | `MemberKafkaConsumerLagHigh` (facts not yet applied) |
| `http_server_requests_seconds` of the GraphQL path    | `MemberEligibilityGraphqlLatencySlo` (p95 > 100 ms)  |

Heartbeat age and event delay are read from the outbox, so every replica reports the same value.
The latency alert covers all GraphQL operations of the service, not only `eligibility`.

## 6. Contract for consumers with a replica (ADR-002) — not implemented in MS-01

For MS-03 and MS-05:

1. Apply `EligibilityChanged` only if its `version` is greater than the stored one; ignore repeats.
2. Keep the time of the last heartbeat. Older than the freshness bound (default **5 minutes**) means
   the replica is **unknown**: withdrawals and credit approvals **fail closed**
   (`ELIGIBILITY_REPLICA_STALE`), deposits continue (RNF-DISP-03).
3. A heartbeat travels on one partition only. It does not prove that the other partitions were read:
   the consumer must also be up to date with its own lag on all partitions.
4. Do not re-implement the arrears or delinquency rules; use the decision as published.
5. Measure the replica age as a metric and alert on it.

## 7. Verification

| Requirement                               | Test                                                  |
| ----------------------------------------- | ----------------------------------------------------- |
| Status and fact combinations              | `EligibilityCalculatorTest`, `MemberTest`             |
| No redundant events, versioning, ordering | `EligibilityPublicationIntegrationTest`               |
| Heartbeat format and frequency            | `EligibilityPublicationIntegrationTest`               |
| Cache keeps the newest version            | `EligibilityPublicationIntegrationTest`               |
| Alerts                                    | `deploy/observability/tests/service-alerts.test.yaml` |

Latency measured on a workstation on 2026-11-30 (2000 sequential requests, one client, cached):
p50 10 ms, p95 20 ms, p99 26 ms. This is **not** the load test of RNF-01-01.

## 8. Open points

- No k6 script for the eligibility query yet (ADR-103), so p95 under load is unverified.
- Facts are applied in arrival order. Replaying a parked record from `*.member-management.dlt` after a
  later fact of the same member was applied can restore an outdated restriction.
- The data model says the cache entry is deleted after commit; the service replaces it instead
  (section 4). The document should be updated.
- No Grafana panel for the event delay yet.
