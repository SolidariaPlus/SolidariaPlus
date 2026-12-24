# deploy/observability

## Overview

Dashboards, alert rules and the monitoring stack values shared by every environment (KAN-11 §5.2
parity table, KAN-33). Localhost loads the dashboards and rules directly (`compose.yaml`). QA and
Production load the same files into the kube-prometheus-stack of the A1 cluster.

| Path          | Contents                                                     |
| ------------- | ------------------------------------------------------------ |
| `dashboards/` | Grafana dashboards (JSON), datasource uid `prometheus`       |
| `alerts/`     | Prometheus alert rules in plain rule-file format (`groups:`) |

`dashboards/service-statistics.json` shows the request statistics of a service and route: counts, error
rate, histogram, heat map, summary table (p50, p90, p95, p99, mean, max) and the normal curve over the
real histogram. The curve uses the Business Charts plugin (`volkovlabs-echarts-panel`), installed by
`GF_INSTALL_PLUGINS` in `compose.yaml` and by `grafana.plugins` in the kube-prometheus-stack values.
It needs `percentiles-histogram` for `http.server.requests` in the service.

## Interface

- A dashboard is a Grafana JSON model with a stable `uid` and datasource uid `prometheus`.
- Service metrics come from `/actuator/prometheus` and carry the label `service` (the Compose label on
  localhost, the Kubernetes Service name in the cloud).
- An alert rule file is a Prometheus rule file. Every alert has `severity` and a `summary`; the
  environment comes from the external label `environment`.

## Invariants

- One copy of each dashboard and rule, used by every environment; no environment-specific copy.
- No secret, account identifier or endpoint in these files.

## Side Effects

- None. These are static files.

## Verification

- Localhost: `docker compose --profile observability up -d --wait`, then open Grafana on
  `localhost:3000` (folder _Solidaria+_) and the rules on `localhost:9090/rules`.
- `promtool check rules deploy/observability/alerts/*.yaml`, for example with
  `docker run --rm -v "$PWD/deploy/observability/alerts:/r" --entrypoint promtool prom/prometheus:v3.6.0 check rules /r/service-alerts.yaml`.
- Alert behavior: `docker run --rm -v "$PWD/deploy/observability:/rules:ro" --entrypoint promtool prom/prometheus:v3.6.0 test rules /rules/tests/service-alerts.test.yaml`.

The member-management service's SLO and operational signals are described in
`services/d01-membership/member-management-service/OBSERVABILITY.md`. The Helm values point at the
shared OTLP collector; override `OTEL_EXPORTER_OTLP_ENDPOINT` if the collector's release name or
namespace differs in an environment.
