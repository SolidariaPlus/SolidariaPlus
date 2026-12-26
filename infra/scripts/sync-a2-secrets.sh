#!/usr/bin/env bash
# Copies from A1 to A2 the secrets that MS-03 and MS-04 share with it: Kafka passwords and M2M client.
#
#   bash infra/scripts/sync-a2-secrets.sh <qa|prod>     # AWS profiles solidaria-<env>-a1 and -a2
#
# Run it after infra.yml has created the A2 secrets and again whenever an account is replaced.
set -euo pipefail
export MSYS_NO_PATHCONV=1

ENVIRONMENT="${1:-}"
case "$ENVIRONMENT" in qa | prod) ;; *) echo "Usage: $0 <qa|prod>" >&2; exit 2 ;; esac
cd "$(dirname "$0")/../.."
PYTHON=$(command -v python3 || command -v python)
accounts() { "$PYTHON" .github/scripts/accounts.py "$@" | tr -d '\r'; }
REGION=$(accounts region "$ENVIRONMENT")
a1() { aws --profile "solidaria-$ENVIRONMENT-a1" --region "$REGION" "$@"; }
a2() { aws --profile "solidaria-$ENVIRONMENT-a2" --region "$REGION" "$@"; }

for slot in a1 a2; do
  expected=$(accounts account-id "$ENVIRONMENT" "${slot^^}")
  actual=$("$slot" sts get-caller-identity --query Account --output text | tr -d '\r')
  [ "$actual" = "$expected" ] || { echo "Profile solidaria-$ENVIRONMENT-$slot is account $actual, not $expected" >&2; exit 1; }
done

read_secret() { "$1" secretsmanager get-secret-value --secret-id "$2" --query SecretString --output text; }

copy() { # <secret in A1> <secret in A2>
  local value
  value=$(read_secret a1 "/solidaria/$ENVIRONMENT/$1")
  a2 secretsmanager describe-secret --secret-id "/solidaria/$ENVIRONMENT/$2" >/dev/null 2>&1 ||
    { echo "Missing in A2: /solidaria/$ENVIRONMENT/$2 (run infra.yml first)" >&2; exit 1; }
  if [ "$(read_secret a2 "/solidaria/$ENVIRONMENT/$2" 2>/dev/null || true)" = "$value" ]; then
    echo "Up to date: $2"
  else
    a2 secretsmanager put-secret-value --secret-id "/solidaria/$ENVIRONMENT/$2" --secret-string "$value" >/dev/null
    echo "Copied: $2"
  fi
}

for service in core-savings-service interest-and-contributions-service; do
  copy "kafka/users/$service" "kafka/users/$service"
  copy identity-access-service/m2m-client "$service/m2m-client"
done
