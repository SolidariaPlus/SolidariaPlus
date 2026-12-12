#!/bin/bash
# Runs the k6 scripts against a deployed environment (KAN-98). The URL and the origin header come
# from AWS; the member credentials come from the environment of the job.
#
#   tests/load/run.sh qa <identity-access|member-eligibility|both>
set -euo pipefail
ENVIRONMENT="$1"
WHICH="${2:-both}"
[ "$ENVIRONMENT" = qa ] || { echo "Load tests run in QA only"; exit 1; }

BASE_URL="$(aws ssm get-parameter --name "/solidaria/${ENVIRONMENT}/a1/platform/http-api-endpoint" \
  --query Parameter.Value --output text)"
ORIGIN_VERIFY="$(aws secretsmanager get-secret-value --secret-id "/solidaria/${ENVIRONMENT}/edge/origin-verify" \
  --query SecretString --output text 2>/dev/null || true)"
export BASE_URL ORIGIN_VERIFY

scripts=()
if [ "$WHICH" = both ]; then scripts=(identity-access member-eligibility); else scripts=("$WHICH"); fi
mkdir -p k6-report
status=0
for script in "${scripts[@]}"; do
  # Values are passed by name so that they never appear in the command line.
  docker run --rm -v "$PWD:/w" -w /w \
    -e BASE_URL -e ORIGIN_VERIFY -e RATE -e DURATION -e MEMBER_NUMBER -e MEMBER_PASSWORD -e MEMBER_ID \
    grafana/k6:1.0.0 run --include-system-env-vars --summary-export "k6-report/${script}.json" "tests/load/${script}.js" || status=1
done
exit "$status"
