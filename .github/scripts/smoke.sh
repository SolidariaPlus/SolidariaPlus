#!/bin/bash
# Smoke tests after a deployment (KAN-11 section 6.7): health of the rollout inside the cluster and
# a request through the HTTP API (HTTP API > VPC link > ALB > pod), with the origin header that the
# edge adds in front of the ALB.
#
#   .github/scripts/smoke.sh <qa|prod> <service>
set -euo pipefail
ENVIRONMENT="$1"
SERVICE="$2"
EXPECTED_ENV="$([ "$ENVIRONMENT" = "prod" ] && echo production || echo qa)"

kubectl -n apps rollout status "deployment/${SERVICE}" --timeout=5m

# The web client is not in accounts.yml: it always runs in A1.
if [ "$SERVICE" = web ]; then
  slot_lower=a1
else
  slot_lower="$(python3 .github/scripts/accounts.py slot-of "$ENVIRONMENT" "$SERVICE" | tr '[:upper:]' '[:lower:]')"
fi
endpoint="$(aws ssm get-parameter --name "/solidaria/${ENVIRONMENT}/${slot_lower}/platform/http-api-endpoint" \
  --query Parameter.Value --output text)"
origin_verify="$(aws secretsmanager get-secret-value --secret-id "/solidaria/${ENVIRONMENT}/edge/origin-verify" \
  --query SecretString --output text 2>/dev/null || true)"

case "$SERVICE" in
  identity-access-service)
    url="${endpoint}/auth/.well-known/openid-configuration"
    check() { jq -e '.issuer | endswith("/auth")' >/dev/null; }
    ;;
  web)
    # The client reads its origin from runtime-config.json, which must name the public host of the entry.
    url="${endpoint}/runtime-config.json"
    check() { jq -e --arg host "${endpoint#https://}" '.issuer == ("https://" + $host + "/auth")' >/dev/null; }
    ;;
  core-savings-service | interest-and-contributions-service)
    # Through the public entry of A1, which forwards /api/savings to A2: without a token it answers 401.
    entry="$(aws ssm get-parameter --name "/solidaria/${ENVIRONMENT}/${SERVICE}/identity/origin" \
      --query Parameter.Value --output text)"
    url="${entry}/api/savings/${SERVICE%-service}/graphql"
    for attempt in $(seq 1 20); do
      status="$(curl -sS -o /dev/null -w '%{http_code}' --max-time 10 -X POST \
        -H 'Content-Type: application/json' -d '{}' "$url" || true)"
      if [ "$status" = "401" ]; then
        echo "Smoke test passed"
        exit 0
      fi
      echo "Attempt ${attempt}: HTTP ${status}"
      sleep 15
    done
    echo "::error::$url did not answer 401"
    exit 1
    ;;
  teller-transactions-service)
    # Through the public entry of A1, which forwards /api/cash to A2: without a token it answers 401.
    entry="$(aws ssm get-parameter --name "/solidaria/${ENVIRONMENT}/${SERVICE}/identity/origin" \
      --query Parameter.Value --output text)"
    url="${entry}/api/cash/teller-transactions/graphql"
    for attempt in $(seq 1 20); do
      status="$(curl -sS -o /dev/null -w '%{http_code}' --max-time 10 -X POST \
        -H 'Content-Type: application/json' -d '{}' "$url" || true)"
      if [ "$status" = "401" ]; then
        echo "Smoke test passed"
        exit 0
      fi
      echo "Attempt ${attempt}: HTTP ${status}"
      sleep 15
    done
    echo "::error::$url did not answer 401"
    exit 1
    ;;
  member-management-service)
    # The GraphQL endpoint is reachable through the entry and rejects a request without a token.
    url="${endpoint}/api/membership/member-management/graphql"
    for attempt in $(seq 1 20); do
      status="$(curl -sS -o /dev/null -w '%{http_code}' --max-time 10 -X POST \
        -H "X-Origin-Verify: ${origin_verify}" -H 'Content-Type: application/json' -d '{}' "$url" || true)"
      if [ "$status" = "401" ]; then
        echo "Smoke test passed"
        exit 0
      fi
      echo "Attempt ${attempt}: HTTP ${status}"
      sleep 15
    done
    echo "::error::$url did not answer 401"
    exit 1
    ;;
  *)
    echo "No external smoke test defined for ${SERVICE}; the rollout is healthy"
    exit 0
    ;;
esac

echo "GET $url"
for attempt in $(seq 1 20); do
  if body="$(curl -fsS --max-time 10 -H "X-Origin-Verify: ${origin_verify}" "$url")"; then
    echo "$body" | head -c 600
    echo
    echo "$body" | check
    echo "Smoke test passed"
    exit 0
  fi
  echo "Attempt ${attempt}: entry not ready yet"
  sleep 15
done
echo "::error::$url did not answer"
exit 1
