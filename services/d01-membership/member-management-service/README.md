# member-management-service (MS-01)

**Bounded Context:** `d01-membership`  
**Stack:** Java 21 · Spring Boot 4 · PostgreSQL · Kafka · Valkey/Redis · S3  
**Base Package:** `com.solidariaplus.membership.membermanagement`  
**Local Port:** `8081`  
**GraphQL Endpoint:** `/api/membership/member-management/graphql`

---

## 📐 Hexagonal Architecture

```
src/main/java/com/solidariaplus/membership/membermanagement/
├── domain/                    # 🎯 Domain Layer (Pure Java, no Spring)
│   ├── model/                 # Value Objects, Entities, Enums, Aggregate Root
│   ├── event/                 # Domain Events (CloudEvents)
│   ├── error/                 # Domain Exceptions (mapped to KAN-15 error codes)
│   ├── port/
│   │   ├── in/                # Input Ports (Use Cases)
│   │   └── out/               # Output Ports (Repositories, Publishers, Cache, Storage)
│   └── service/               # Domain Services (State Machine, Eligibility Calculator)
│
├── application/               # 🔄 Application Layer (Spring Components)
│   ├── service/               # Use Case Implementations
│   ├── event/handler/         # Event Handlers for consumed events (MS-02, MS-04, MS-07)
│   └── query/                 # Query Services
│
├── infrastructure/            # 🔧 Infrastructure Layer
│   ├── persistence/
│   │   ├── jpa/               # JPA Entities + Spring Data Repositories
│   │   └── adapter/           # Adapters implementing output ports
│   ├── messaging/
│   │   ├── config/            # Kafka Configuration
│   │   ├── publisher/         # Kafka Publisher with CloudEvents
│   │   └── consumer/          # Kafka Consumer with idempotency
│   ├── cache/                 # Valkey/Redis Adapter for eligibility
│   ├── storage/               # S3 Adapter for restricted lists
│   └── security/              # BouncyCastle AES-GCM Encryption
│
└── api/                       # 🌐 Interface Layer
    ├── graphql/               # GraphQL Controllers + Mutations
    └── dto/                   # Input/Output DTOs

src/test/java/.../domain/      # Pure Unit Tests (80+ tests)
```

---

## 🎯 Domain Model - Member Aggregate

### Member Lifecycle States (`MemberStatus`)

```
PENDING  →  ACTIVE  →  SUSPENDED  →  ACTIVE
   ↓           ↓           ↓
WITHDRAWN  EXCLUDED    EXCLUDED
   ↓           ↓           ↓
          WITHDRAWN    WITHDRAWN
```

### Valid Transitions

| Current State | Allowed Transitions | Trigger                      | Events Published                                  |
| ------------- | ------------------- | ---------------------------- | ------------------------------------------------- |
| `PENDING`     | → `ACTIVE`          | Board admits (BondCertified) | `MemberAdmitted`, `EligibilityChanged`            |
| `PENDING`     | → `WITHDRAWN`       | Board rejects (BondRejected) | `MembershipEnded`                                 |
| `ACTIVE`      | → `SUSPENDED`       | Board suspends               | `MemberSuspended`, `EligibilityChanged`           |
| `SUSPENDED`   | → `ACTIVE`          | Board reinstates             | `MemberAdmitted`, `EligibilityChanged`            |
| `ACTIVE`      | → `EXCLUDED`        | Assembly excludes            | `MembershipEnded(EXCLUDED)`, `EligibilityChanged` |
| `ACTIVE`      | → `WITHDRAWN`       | Member withdraws             | `MembershipEnded(WITHDRAWN)`                      |
| `SUSPENDED`   | → `EXCLUDED`        | Assembly excludes            | `MembershipEnded(EXCLUDED)`                       |
| `SUSPENDED`   | → `WITHDRAWN`       | Member withdraws             | `MembershipEnded(WITHDRAWN)`                      |

### Eligibility Restrictions (`Restriction`)

| Restriction              | canTransact | canApplyForCredit | canVote |
| ------------------------ | ----------- | ----------------- | ------- |
| `PENDING`                | ❌          | ❌                | ❌      |
| `SUSPENDED`              | ❌          | ❌                | ❌      |
| `EXCLUDED`               | ❌          | ❌                | ❌      |
| `WITHDRAWN`              | ❌          | ❌                | ❌      |
| `CONTRIBUTION_ARREARS`   | ❌          | ❌                | ✅      |
| `CREDIT_DELINQUENCY`     | ✅          | ❌                | ✅      |
| `SETTLEMENT_IN_PROGRESS` | ❌          | ❌                | ✅      |

### Common Bond Types (`BondType`)

- `SAME_GUILD_OR_INSTITUTION`
- `COMMON_EMPLOYER`
- `FAMILY_GROUP`
- `NEIGHBOURHOOD`
- `OTHER_COOPERATIVE_MEMBERSHIP`

---

## 📨 Events (Kafka + CloudEvents)

### Published on `member-management.events`

| Event                  | CloudEvents Type                                      | Key       | Consumers    |
| ---------------------- | ----------------------------------------------------- | --------- | ------------ |
| `MemberRegistered`     | `ec.solidariaplus.membership.MemberRegistered.v1`     | memberId  | —            |
| `MemberAdmitted`       | `ec.solidariaplus.membership.MemberAdmitted.v1`       | memberId  | MS-03, MS-17 |
| `MemberSuspended`      | `ec.solidariaplus.membership.MemberSuspended.v1`      | memberId  | —            |
| `MembershipEnded`      | `ec.solidariaplus.membership.MembershipEnded.v1`      | memberId  | MS-17        |
| `EligibilityChanged`   | `ec.solidariaplus.membership.EligibilityChanged.v1`   | memberId  | MS-03, MS-05 |
| `EligibilityHeartbeat` | `ec.solidariaplus.membership.EligibilityHeartbeat.v1` | heartbeat | MS-03, MS-05 |
| `ScreeningMatchFound`  | `ec.solidariaplus.membership.ScreeningMatchFound.v1`  | memberId  | MS-14        |

### Consumed

| Event                | Topic                               | Producer | Action                        |
| -------------------- | ----------------------------------- | -------- | ----------------------------- |
| `BondCertified`      | `smart-kyc-onboarding.events`       | MS-02    | Prepare admission             |
| `BondRejected`       | `smart-kyc-onboarding.events`       | MS-02    | Reject candidate              |
| `MemberInArrears`    | `interest-and-contributions.events` | MS-04    | Add `CONTRIBUTION_ARREARS`    |
| `ArrearsCleared`     | `interest-and-contributions.events` | MS-04    | Remove `CONTRIBUTION_ARREARS` |
| `MemberDelinquent`   | `portfolio-recovery.events`         | MS-07    | Add `CREDIT_DELINQUENCY`      |
| `DelinquencyCleared` | `portfolio-recovery.events`         | MS-07    | Remove `CREDIT_DELINQUENCY`   |

---

## 🗄️ Database (PostgreSQL)

### Main Tables (Data Model D-01)

| Table                      | Purpose                                         | Keys                                                          |
| -------------------------- | ----------------------------------------------- | ------------------------------------------------------------- |
| `counters`                 | Gap-free numbering (ADR-007)                    | PK `name`                                                     |
| `members`                  | Member register & lifecycle                     | PK `member_id`, UQ `member_number`, UQ `identity_number_bidx` |
| `member_status_changes`    | Status change history                           | PK `change_number`, FK `member_id`                            |
| `eligibility`              | Current eligibility (EligibilityChanged source) | PK `member_id`                                                |
| `eligibility_restrictions` | Active restrictions                             | PK (`member_id`, `restriction`)                               |
| `settlements`              | Withdrawal settlement with dual control         | PK `settlement_id`, FK `member_id`                            |
| `contact_changes`          | Contact change history                          | PK `change_id`, FK `member_id`                                |
| `restricted_lists`         | Restricted list metadata (content in S3)        | PK `list_id`                                                  |
| `screening_matches`        | Matches reported to MS-14                       | PK `match_id`, UQ (`list_id`, `member_id`, `list_entry_ref`)  |

### Technical Tables

- `outbox` — Transactional outbox for events (ADR-001)
- `processed_events` — Consumer idempotency (ADR-049)
- `idempotency_keys` — Command idempotency keys (KAN-2 §7.3)

### Encrypted Data

Personal data encrypted with AES-GCM (BouncyCastle):

- `full_name_enc`, `identity_number_enc`, `phone_enc`, `email_enc`, `address_enc`
- `identity_number_bidx` — SHA-256 blind index for unique lookups

---

## 🔐 Security & Encryption

- **Algorithm:** AES-256-GCM (BouncyCastle)
- **Key:** Environment variable `ENCRYPTION_KEY` (Base64, 32 bytes)
- **Blind Index:** SHA-256 truncated to 32 chars for `identity_number`
- **Personal Data:** Never travels in events (KAN-2 P-05)

---

## 📡 GraphQL API

**Endpoint:** `http://localhost:8081/api/membership/member-management/graphql`

### Queries

```graphql
# Current member profile
me { memberId memberNumber bondType status admissionDate certificateNumber registeredAt eligibility { version canTransact canApplyForCredit canVote restrictions effectiveAt } }

# Eligibility by memberId
eligibility(memberId: UUID!) { version canTransact canApplyForCredit canVote restrictions effectiveAt }

# Member by ID (TELLER, BOARD, ACCOUNTANT)
member(memberId: UUID!) { ... }

# Paginated listing with filters
members(filter: MemberFilter, pagination: PaginationInput) { edges { node { ... } } pageInfo { hasNextPage hasPreviousPage } totalCount }

# Certificate download
certificateDownload(memberId: UUID!) { downloadUrl expiresAt }
```

### Mutations

```graphql
# Register candidate (TELLER)
registerCandidate(input: RegisterCandidateInput!) { memberId memberNumber bondType registeredAt }

# Admit candidate (BOARD)
admitMember(input: AdmitMemberInput!) { memberId memberNumber certificateNumber admissionDate admittedAt }

# Reject candidate (BOARD)
rejectCandidate(memberId: UUID!, reason: String!) : Boolean

# Suspend member (BOARD)
suspendMember(memberId: UUID!) { memberId suspendedAt }

# Reinstate member (BOARD)
reinstateMember(memberId: UUID!) { memberId memberNumber ... }

# Exclude member (BOARD)
excludeMember(input: ExcludeMemberInput!) { memberId endType assemblyMinutes { number date } endedAt }

# Update own contacts (MEMBER)
updateMyContactDetails(input: ContactDetailsInput!) { ... }

# Upload restricted list (BOARD:COMPLIANCE)
requestRestrictedListUpload(filename: String!, contentType: String!) { presignedUrl listId expiresAt }
```

### Roles & Functions

| Role                  | Description          |
| --------------------- | -------------------- |
| `MEMBER`              | Authenticated member |
| `TELLER`              | Teller window        |
| `BOARD`               | Board of directors   |
| `ACCOUNTANT`          | Accounting           |
| `EXTERNAL_CONSULTANT` | External audit       |
| `BOARD:PRESIDENT`     | President            |
| `BOARD:COMPLIANCE`    | Compliance delegate  |

### Error Codes (extensions.code)

**Common:** `UNAUTHENTICATED`, `FORBIDDEN`, `NOT_FOUND`, `VALIDATION_FAILED`, `IDEMPOTENCY_KEY_REUSED`, `CONCURRENT_MODIFICATION`, `DEPENDENCY_UNAVAILABLE`, `DEADLINE_EXCEEDED`, `RATE_LIMITED`, `ACCESS_RECORD_FAILED`, `SECOND_AUTHORIZER_REQUIRED`, `SAME_PERSON_NOT_ALLOWED`

**D-01:** `MEMBER_NOT_FOUND`, `MEMBER_NOT_ELIGIBLE`, `ELIGIBILITY_REPLICA_STALE`, `IDENTITY_NUMBER_INVALID`, `IDENTITY_NUMBER_ALREADY_REGISTERED`, `BOND_TYPE_NOT_ACCEPTED`, `BOND_NOT_CERTIFIED`, `ASSEMBLY_MINUTES_REQUIRED`, `SETTLEMENT_OBLIGATIONS_EXCEED_POSITION`, `KYC_FILE_NOT_READY`

---

## 🚀 Deployment

### Required Environment Variables

| Variable                  | Description             | Example                                                                                           |
| ------------------------- | ----------------------- | ------------------------------------------------------------------------------------------------- |
| `DATABASE_URL`            | JDBC PostgreSQL         | `jdbc:postgresql://host:5432/member_management`                                                   |
| `DATABASE_USER`           | DB User                 | `postgres`                                                                                        |
| `DATABASE_PASSWORD`       | DB Password             | `secret`                                                                                          |
| `KAFKA_BOOTSTRAP_SERVERS` | Kafka Brokers           | `broker1:9092,broker2:9092`                                                                       |
| `KAFKA_SECURITY_PROTOCOL` | SASL_SSL / PLAINTEXT    | `SASL_SSL`                                                                                        |
| `KAFKA_SASL_MECHANISM`    | SCRAM-SHA-512           | `SCRAM-SHA-512`                                                                                   |
| `KAFKA_SASL_JAAS_CONFIG`  | JAAS Config             | `org.apache.kafka.common.security.scram.ScramLoginModule required username="..." password="...";` |
| `REDIS_HOST`              | Valkey/Redis Host       | `redis-host`                                                                                      |
| `REDIS_PORT`              | Port                    | `6379`                                                                                            |
| `REDIS_PASSWORD`          | Password (optional)     | `secret`                                                                                          |
| `AWS_REGION`              | AWS Region              | `us-east-1`                                                                                       |
| `AWS_ACCESS_KEY_ID`       | Access Key              | `AKI...`                                                                                          |
| `AWS_SECRET_ACCESS_KEY`   | Secret Key              | `...`                                                                                             |
| `AWS_S3_BUCKET`           | Restricted Lists Bucket | `restricted-lists`                                                                                |
| `ENCRYPTION_KEY`          | AES-256 Base64 Key      | `base64(...)`                                                                                     |
| `SERVER_PORT`             | HTTP Port               | `8081`                                                                                            |

---

### 🏠 Local (Docker Compose)

```bash
# From monorepo root
docker compose up -d postgres kafka redis localstack

# Start service
./gradlew :member-management-service:bootRun

# Or build and run JAR
./gradlew :member-management-service:bootJar
java -jar services/d01-membership/member-management-service/build/libs/app.jar
```

**Health Check:** `http://localhost:8081/actuator/health`  
**GraphQL Playground:** `http://localhost:8081/api/membership/member-management/graphql`

---

### 🧪 QA (Kubernetes + Helm)

```bash
# Namespace
kubectl create namespace solidariaplus-qa

# Secrets
kubectl create secret generic member-management-secrets \
  --from-literal=database-url=jdbc:postgresql://postgres-qa:5432/member_management \
  --from-literal=database-user=postgres \
  --from-literal=database-password=$DB_PASSWORD \
  --from-literal=kafka-bootstrap-servers=kafka-qa:9092 \
  --from-literal=kafka-sasl-jaas-config=$JAAS_CONFIG \
  --from-literal=redis-host=redis-qa \
  --from-literal=redis-password=$REDIS_PASSWORD \
  --from-literal=aws-access-key-id=$AWS_ACCESS_KEY \
  --from-literal=aws-secret-access-key=$AWS_SECRET_KEY \
  --from-literal=encryption-key=$ENCRYPTION_KEY \
  -n solidariaplus-qa

# Deploy with Helm
helm upgrade --install member-management ./helm \
  -f helm/values-qa.yaml \
  -n solidariaplus-qa
```

**Helm Values QA** (`helm/values-qa.yaml`):

```yaml
replicaCount: 2
image:
  repository: solidariaplus/member-management-service
  tag: qa-latest
resources:
  limits:
    cpu: 1000m
    memory: 1Gi
  requests:
    cpu: 500m
    memory: 512Mi
autoscaling:
  enabled: true
  minReplicas: 2
  maxReplicas: 5
  targetCPUUtilizationPercentage: 70
ingress:
  enabled: true
  className: nginx
  hosts:
    - host: member-management.qa.solidariaplus.ec
      paths:
        - path: /
          pathType: Prefix
```

---

### 🏭 Production (AWS EKS + Helm)

```bash
# Namespace
kubectl create namespace solidariaplus-prod

# Secrets (use SealedSecrets or ExternalSecrets in production)
kubectl create secret generic member-management-secrets \
  --from-literal=database-url=jdbc:postgresql://aurora-prod.cluster-xyz.us-east-1.rds.amazonaws.com:5432/member_management \
  --from-literal=database-user=postgres \
  --from-literal=database-password=$DB_PASSWORD \
  --from-literal=kafka-bootstrap-servers=b-1.kafka-prod.xyz.us-east-1.amazonaws.com:9092,b-2.kafka-prod.xyz.us-east-1.amazonaws.com:9092 \
  --from-literal=kafka-sasl-jaas-config=$JAAS_CONFIG \
  --from-literal=redis-host=redis-prod.xyz.use1.cache.amazonaws.com \
  --from-literal=redis-password=$REDIS_PASSWORD \
  --from-literal=aws-access-key-id=$AWS_ACCESS_KEY \
  --from-literal=aws-secret-access-key=$AWS_SECRET_KEY \
  --from-literal=encryption-key=$ENCRYPTION_KEY \
  -n solidariaplus-prod

# Deploy
helm upgrade --install member-management ./helm \
  -f helm/values-prod.yaml \
  -n solidariaplus-prod
```

**Helm Values Prod** (`helm/values-prod.yaml`):

```yaml
replicaCount: 3
image:
  repository: solidariaplus/member-management-service
  tag: prod-v1.0.0
resources:
  limits:
    cpu: 2000m
    memory: 2Gi
  requests:
    cpu: 1000m
    memory: 1Gi
autoscaling:
  enabled: true
  minReplicas: 3
  maxReplicas: 10
  targetCPUUtilizationPercentage: 60
podDisruptionBudget:
  minAvailable: 2
ingress:
  enabled: true
  className: alb
  annotations:
    alb.ingress.kubernetes.io/scheme: internal
    alb.ingress.kubernetes.io/target-type: ip
  hosts:
    - host: member-management.prod.solidariaplus.ec
      paths:
        - path: /
          pathType: Prefix
monitoring:
  prometheus:
    enabled: true
    serviceMonitor:
      enabled: true
  grafana:
    dashboards:
      enabled: true
```

---

## ✅ Tests

```bash
# Domain unit tests (no DB required)
./gradlew :member-management-service:test --tests "com.solidariaplus.membership.membermanagement.domain.*"

# Architecture tests (ArchUnit)
./gradlew :member-management-service:architectureTest

# Integration tests (require Testcontainers)
./gradlew :member-management-service:test

# JaCoCo Coverage Report
./gradlew :member-management-service:jacocoTestReport
# Open: build/reports/jacoco/test/html/index.html
```

---

## 📋 Pre-Deploy Checklist

- [ ] Flyway migration `V1__init.sql` applied
- [ ] Counters initialized (`MEMBER_NUMBER`, `CERTIFICATE_NUMBER`, `STATUS_CHANGE_NUMBER`)
- [ ] Kafka topics created with 3 partitions, RF=3, min.insync.replicas=2
- [ ] Valkey/Redis cluster available
- [ ] S3 bucket `restricted-lists` with versioning OFF, Object Lock OFF
- [ ] Encryption key rotated and stored in secret manager
- [ ] TLS certificates for Kafka (SASL_SSL)
- [ ] Health checks `/actuator/health` and `/actuator/health/liveness` responding
- [ ] Prometheus metrics exposed at `/actuator/prometheus`

---

## 📚 References

- **KAN-2** — Software Architecture Document (§5.1, §7.3, §7.4, ADR-001, ADR-002, ADR-007, ADR-049, ADR-081)
- **KAN-15 D-01** — Membership, Common Bond and KYC contracts (§1.1, §1.2, §1.3)
- **Data Model D-01** — Aurora `member_management` tables (page 2)
- **Contracts:** `contracts/graphql/member-management.graphql`, `contracts/asyncapi/member-management.asyncapi.yaml`
