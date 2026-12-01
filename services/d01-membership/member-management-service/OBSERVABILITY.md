# Member-management observability and resilience

## Signals

Actuator exposes `/actuator/health/liveness`, `/actuator/health/readiness`, and
`/actuator/prometheus`. Health responses do not disclose component details. Readiness requires
Aurora; Valkey is an optional cache and a cache connection failure falls back to the authoritative
database with a bounded metric and sanitized warning. Kafka listener/template observations retain
trace context, and OTLP export is configured through `OTEL_EXPORTER_OTLP_ENDPOINT`.

The shared Grafana dashboard and Prometheus rules are in `deploy/observability/`. Service-specific
metrics include:

| Metric                                                | Meaning                                                          |
| ----------------------------------------------------- | ---------------------------------------------------------------- |
| `member_management_eligibility_heartbeat_age_seconds` | Seconds since heartbeat was acknowledged by Kafka                |
| `member_management_eligibility_event_delay_seconds`   | Age of the oldest member event still waiting in the outbox       |
| `member_management_kafka_consumer_lag_records`        | Sum of latest partition offsets minus committed consumer offsets |
| `member_management_outbox_pending`                    | Unpublished transactional outbox events                          |
| `member_management_dependency_failures_total`         | Failed Valkey/S3/outbox dependency operations                    |
| `member_management_screening_failures_total`          | Failed publication of a restricted-list match event              |
| `member_management_certificate_generation_total`      | Certificates generated, by result (success, failure)             |
| `member_management_kafka_consumer_records_total`      | Consumer success/failure counts by fixed topic and result        |

Spring GraphQL/HTTP/Kafka observations plus the adapter observation aspect provide correlated
GraphQL, persistence, cache, consumer, and producer spans. Histogram buckets are enabled for HTTP
and GraphQL latency. Logs are structured JSON and contain technical topic/partition/offset or event
UUIDs, never event payloads, member names, identity numbers, or documents.

## Resource and failure behavior

Hikari connection acquisition is limited to 3 seconds, SQL statements to 5 seconds, Valkey calls to
1 second, and Kafka producer delivery to 15 seconds (including retries); consumer and Kafka Admin
operations are bounded as well. The Kubernetes deployment requests 250m CPU/512 MiB and limits
resources to 1 CPU/1 GiB. Aurora failures remain errors and make readiness fail; Valkey outages
degrade to database reads; S3 presign failures are surfaced and counted; Kafka delivery failures
leave outbox rows pending and are retried. No dependency failure returns a successful placeholder.

Certificates are generated in the background and retried until they succeed; each result is counted
in `member_management_certificate_generation_total`. The restricted-list scanning worker is not
implemented in the current service; a failed screening-match event publication is counted separately
rather than represented as a successful scan.

Certificate uploads are limited to 10 seconds, and the scheduled tasks run on four threads so that a
slow dependency does not hold back the outbox or the heartbeat.

## Local verification

Start the local PostgreSQL, Valkey, Kafka, Prometheus, and Grafana stack, then run the service:

```sh
docker compose --profile identity --profile observability up -d --wait
./gradlew :member-management-service:bootRun
curl -fsS http://localhost:8081/actuator/prometheus
```

The Prometheus target is configured in `infra/local/prometheus/prometheus.yml`. Generate requests
against the GraphQL endpoint while dependencies are available; observe the GraphQL p95, heartbeat
age, lag, and pending outbox panels in Grafana. Alerts are evaluated from the same
`deploy/observability/alerts/service-alerts.yaml` in local, QA, and production.
For a cache-degradation drill, stop Valkey with `docker compose stop valkey`, issue an eligibility
query for a seeded member, and confirm the authoritative database response plus an increase in
`member_management_dependency_failures_total{dependency="valkey"}`. Restore Valkey with
`docker compose start valkey`.

Validate the alert thresholds with Prometheus' rule unit-test runner:

```sh
docker run --rm -v "$PWD/deploy/observability:/rules:ro" --entrypoint promtool prom/prometheus:v3.6.0 test rules /rules/tests/service-alerts.test.yaml
```

The fixture exercises the 100 ms GraphQL p95 threshold, stale heartbeat, consumer lag, and
dependency-failure alerts without requiring production credentials or personal data.
