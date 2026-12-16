#!/bin/bash
# Runs the k6 script of identity-access-service against a deployed environment (KAN-98). The URL
# and the origin header come from AWS.
#
#   tests/load/run.sh <qa|prod> identity-access
set -euo pipefail
ENVIRONMENT="$1"
SCRIPT="${2:-identity-access}"
case "$ENVIRONMENT" in
  qa | prod) ;;
  *) echo "Unknown environment ${ENVIRONMENT}"; exit 1 ;;
esac
[ -f "tests/load/${SCRIPT}.js" ] || { echo "Unknown script ${SCRIPT}"; exit 1; }

BASE_URL="$(aws ssm get-parameter --name "/solidaria/${ENVIRONMENT}/a1/platform/http-api-endpoint" \
  --query Parameter.Value --output text)"
ORIGIN_VERIFY="$(aws secretsmanager get-secret-value --secret-id "/solidaria/${ENVIRONMENT}/edge/origin-verify" \
  --query SecretString --output text 2>/dev/null || true)"
export BASE_URL ORIGIN_VERIFY

mkdir -p k6-report
# Values are passed by name so that they never appear in the command line.
docker run --rm -v "$PWD:/w" -w /w -e BASE_URL -e ORIGIN_VERIFY -e RATE -e DURATION \
  grafana/k6:1.0.0 run --include-system-env-vars --summary-export "k6-report/${SCRIPT}.json" "tests/load/${SCRIPT}.js"
