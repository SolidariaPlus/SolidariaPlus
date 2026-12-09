#!/bin/bash
# Runs the Smoke folder of the Postman collection of a service against a deployed environment (KAN-97).
# The URL and the origin header come from AWS, never from the repository.
#
#   .github/scripts/newman.sh <qa|prod> <service>
set -euo pipefail
ENVIRONMENT="$1"
SERVICE="$2"

collection="$(ls services/*/"$SERVICE"/postman/*.postman_collection.json 2>/dev/null | head -1 || true)"
if [ -z "$collection" ]; then
  echo "No Postman collection for ${SERVICE}; nothing to run"
  exit 0
fi
dir="$(dirname "$collection")"
slot_lower="$(python3 .github/scripts/accounts.py slot-of "$ENVIRONMENT" "$SERVICE" | tr '[:upper:]' '[:lower:]')"
endpoint="$(aws ssm get-parameter --name "/solidaria/${ENVIRONMENT}/${slot_lower}/platform/http-api-endpoint" \
  --query Parameter.Value --output text)"
origin_verify="$(aws secretsmanager get-secret-value --secret-id "/solidaria/${ENVIRONMENT}/edge/origin-verify" \
  --query SecretString --output text 2>/dev/null || true)"
# The identity service lives under /auth; the GraphQL path is part of the requests of MS-01.
base="$endpoint"
[ "$SERVICE" = identity-access-service ] && base="${endpoint}/auth"

mkdir -p newman-report
docker run --rm -v "$PWD:/w" -w /w postman/newman:6-alpine run "$collection" \
  --environment "$dir/environments/${ENVIRONMENT}.postman_environment.json" \
  --env-var "baseUrl=${base}" --env-var "originVerify=${origin_verify}" \
  --folder Smoke --reporters cli,junit --reporter-junit-export "newman-report/${SERVICE}.xml"
