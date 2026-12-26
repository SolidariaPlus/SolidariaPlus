#!/bin/bash
# Runs the k6 scripts against a deployed environment (KAN-98). The URL and the origin header come
# from AWS; the member credentials come from the environment of the job.
#
#   tests/load/run.sh qa <identity-access|member-eligibility|both>
#   tests/load/run.sh prod identity-access
#
# Production takes only identity-access: it reads public endpoints and signs nobody in.
#   tests/load/run.sh qa <identity-access|member-eligibility|both>          on the runner of A1
#   tests/load/run.sh qa <core-savings-statement|core-savings-grpc|savings> on the runner of A2
#   tests/load/run.sh qa interest-and-contributions-dues                     on the runner of A2
#
# Slot A2 reads its own API and secrets. The private address of the gRPC port (GRPC_ADDR) comes from
# the environment of the job.
set -euo pipefail
ENVIRONMENT="$1"
WHICH="${2:-both}"
case "$ENVIRONMENT:$WHICH" in
  qa:* | prod:identity-access) ;;
  *) echo "Load tests run in QA; Production takes only identity-access"; exit 1 ;;
esac

case "$WHICH" in
  core-savings-* | savings | interest-and-contributions-*) SLOT=a2 ;;
  *) SLOT=a1 ;;
esac

# Each account reads its own API and secrets.
BASE_URL="$(aws ssm get-parameter --name "/solidaria/${ENVIRONMENT}/${SLOT}/platform/http-api-endpoint" \
  --query Parameter.Value --output text)"
ORIGIN_VERIFY="$(aws secretsmanager get-secret-value --secret-id "/solidaria/${ENVIRONMENT}/edge/origin-verify" \
  --query SecretString --output text 2>/dev/null || true)"
export BASE_URL ORIGIN_VERIFY

# MS-04 only needs the sign-in of MS-17, which lives in A1
if [[ "$WHICH" == interest-and-contributions-* ]]; then
  AUTH_ORIGIN="${AUTH_ORIGIN:-$(aws ssm get-parameter --name "/solidaria/${ENVIRONMENT}/interest-and-contributions-service/identity/origin" \
    --query Parameter.Value --output text)}"
  export AUTH_ORIGIN
elif [ "$SLOT" = a2 ]; then
  : "${ACCOUNT_ID:?ACCOUNT_ID (savings account with funds) is required}"
  # MS-17 lives in A1; Terraform of A2 publishes its public origin.
  AUTH_ORIGIN="${AUTH_ORIGIN:-$(aws ssm get-parameter --name "/solidaria/${ENVIRONMENT}/core-savings-service/identity/origin" \
    --query Parameter.Value --output text)}"
  PERIOD_START="${PERIOD_START:-$(date -u +%Y-%m-01)}"
  PERIOD_END="${PERIOD_END:-$(date -u +%Y-%m-%d)}"
  export PERIOD_START PERIOD_END
  # Credentials of the M2M client, copied by hand into the secret of the service (see envs/<env>/a2).
  m2m="$(aws secretsmanager get-secret-value --secret-id "/solidaria/${ENVIRONMENT}/core-savings-service/m2m-client" \
    --query SecretString --output text)"
  M2M_CLIENT_ID="$(printf '%s' "$m2m" | python3 -c 'import json,sys; print(json.load(sys.stdin)["clientId"])')"
  M2M_CLIENT_SECRET="$(printf '%s' "$m2m" | python3 -c 'import json,sys; print(json.load(sys.stdin)["clientSecret"])')"
  export AUTH_ORIGIN M2M_CLIENT_ID M2M_CLIENT_SECRET
fi

scripts=()
case "$WHICH" in
  both) scripts=(identity-access member-eligibility) ;;
  savings) scripts=(core-savings-statement core-savings-grpc) ;;
  *) scripts=("$WHICH") ;;
esac
mkdir -p k6-report
status=0
# The token of the single sign-in lasts 10 min: the 100 000 eligibility requests run in two passes
if [ -z "${DURATION:-}" ] && [[ " ${scripts[*]} " == *" member-eligibility "* ]]; then
  scripts+=(member-eligibility)
fi
for script in "${scripts[@]}"; do
  if [ "$script" = core-savings-grpc ] && [ -z "${GRPC_ADDR:-}" ]; then
    echo "core-savings-grpc needs GRPC_ADDR (the gRPC port is not behind the HTTP API)"; status=1; continue
  fi
  duration="${DURATION:-}"
  [ "$script" != member-eligibility ] || duration="${duration:-334s}"
  # Values are passed by name so that they never appear in the command line.
  # As the runner user: the image user cannot write the summary in the checkout
  DURATION="$duration" docker run --rm --user "$(id -u):$(id -g)" -v "$PWD:/w" -w /w \
    -e BASE_URL -e ORIGIN_VERIFY -e RATE -e DURATION -e PROFILE -e MEMBER_NUMBER -e MEMBER_PASSWORD -e MEMBER_ID \
    -e VUS -e MAX_VUS -e P95_MS -e PERIOD_START -e PERIOD_END \
    -e AUTH_ORIGIN -e M2M_CLIENT_ID -e M2M_CLIENT_SECRET -e ACCOUNT_ID -e GRPC_ADDR \
    grafana/k6:1.0.0 run --include-system-env-vars --summary-export "k6-report/${script}.json" "tests/load/${script}.js" || status=1
done
exit "$status"
