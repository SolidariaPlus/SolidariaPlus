#!/bin/sh
# LocalStack ready hook: creates the secrets and parameters each service reads in AWS,
# with the same names as in QA and Production but the environment "local".
# Names: /solidaria/<env>/<service>/<kind> (KAN-11 section 5.2, parity table).
set -eu

ENVIRONMENT=local
SERVICES_FILE="${SERVICES_FILE:-/opt/solidaria/services.conf}"
DB_PASSWORD="${SERVICE_DB_PASSWORD:?SERVICE_DB_PASSWORD is required}"
CACHE_PASSWORD="${SERVICE_CACHE_PASSWORD:?SERVICE_CACHE_PASSWORD is required}"
KAFKA_PASSWORD="${KAFKA_SERVICE_PASSWORD:?KAFKA_SERVICE_PASSWORD is required}"

put_secret() {
  if awslocal secretsmanager describe-secret --secret-id "$1" >/dev/null 2>&1; then
    awslocal secretsmanager put-secret-value --secret-id "$1" --secret-string "$2" >/dev/null
  else
    awslocal secretsmanager create-secret --name "$1" --secret-string "$2" >/dev/null
  fi
}

put_parameter() {
  awslocal ssm put-parameter --name "$1" --type String --value "$2" --overwrite >/dev/null
}

grep -Ev '^[[:space:]]*(#|$)' "$SERVICES_FILE" | while read -r service database prefix; do
  base="/solidaria/${ENVIRONMENT}/${service}"
  role="$(printf '%s' "$service" | tr '-' '_')"
  put_secret "${base}/db" \
    "{\"username\":\"${role}\",\"password\":\"${DB_PASSWORD}\",\"host\":\"postgres\",\"port\":5432,\"dbname\":\"${database}\"}"
  put_secret "${base}/cache" \
    "{\"username\":\"${service}\",\"password\":\"${CACHE_PASSWORD}\",\"host\":\"valkey\",\"port\":6379,\"keyPrefix\":\"${prefix}:\"}"
  put_secret "${base}/kafka" \
    "{\"username\":\"${service}\",\"password\":\"${KAFKA_PASSWORD}\",\"mechanism\":\"SCRAM-SHA-512\"}"
  put_secret "/solidaria/${ENVIRONMENT}/kafka/users/${service}" "${KAFKA_PASSWORD}"
  put_parameter "${base}/kafka/bootstrap-servers" "kafka:9092"
  put_parameter "${base}/rabbitmq/endpoint" "amqp://rabbitmq:5672/solidaria"
  # HMAC keys of the receipts and the withdrawal codes; fixed so that stored receipts stay verifiable.
  if [ "$service" = "teller-transactions-service" ]; then
    for key in receipt-key withdrawal-code-key; do
      awslocal ssm put-parameter --name "${base}/hmac/${key}" --type SecureString --value "local-${key}" --overwrite >/dev/null
    done
  fi
  echo "LocalStack: settings of ${service} ready"
done

# MS-17 keys, generated once per volume so tokens and encrypted secrets survive a restart.
# LocalStack keeps secrets in memory only, while Postgres keeps the TOTP secrets encrypted with
# these keys, so a copy is stored in the volume and restored on every start.
KEYS_DIR="${KEYS_DIR:-/var/lib/localstack/solidaria-keys}"
mkdir -p "$KEYS_DIR"

restore_or_create_secret() {
  stored="${KEYS_DIR}/$(basename "$1").json"
  case "$1" in
    */member-management-service/*) stored="${KEYS_DIR}/member-management-$(basename "$1").json" ;;
  esac
  if [ ! -s "$stored" ]; then
    if ! awslocal secretsmanager get-secret-value --secret-id "$1" \
      --query SecretString --output text >"$stored" 2>/dev/null; then
      printf '%s' "$2" >"$stored"
    fi
  fi
  put_secret "$1" "$(cat "$stored")"
}
# MS-01 keys of the personal data fields and of the blind index; kept with the data they protect.
restore_or_create_secret "/solidaria/${ENVIRONMENT}/member-management-service/field-encryption-key" \
  "{\"aesKey\":\"$(head -c 32 /dev/urandom | base64 | tr -d '\n')\",\"blindIndexKey\":\"$(head -c 32 /dev/urandom | base64 | tr -d '\n')\"}"

# Private bucket of the contribution certificates of MS-01.
awslocal s3api head-bucket --bucket contribution-certificates >/dev/null 2>&1 ||
  awslocal s3 mb s3://contribution-certificates >/dev/null

# Bucket of the restricted lists, readable only by MS-01 (ADR-081).
awslocal s3api head-bucket --bucket restricted-lists >/dev/null 2>&1 ||
  awslocal s3 mb s3://restricted-lists >/dev/null

identity="/solidaria/${ENVIRONMENT}/identity-access-service"
key_file="$(mktemp)"
openssl genpkey -algorithm EC -pkeyopt ec_paramgen_curve:P-256 -out "$key_file" 2>/dev/null
restore_or_create_secret "${identity}/signing-key" \
  "{\"kid\":\"local-$(date +%Y%m%d)\",\"privateKey\":\"$(openssl pkcs8 -topk8 -nocrypt -in "$key_file" -outform DER | base64 | tr -d '\n')\",\"publicKey\":\"$(openssl pkey -in "$key_file" -pubout -outform DER | base64 | tr -d '\n')\"}"
rm -f "$key_file"
restore_or_create_secret "${identity}/field-encryption-key" "{\"aesKey\":\"$(head -c 32 /dev/urandom | base64 | tr -d '\n')\"}"
put_secret "${identity}/directory" "{\"password\":\"${STAFF_LOCAL_PASSWORD:?STAFF_LOCAL_PASSWORD is required}\"}"
# Secret of the M2M client solidaria-services (KAN-48). {noop} only on localhost; QA and PROD
# store a {bcrypt} hash.
put_secret "${identity}/clients" "{\"services-secret\":\"{noop}${SERVICES_CLIENT_SECRET:?SERVICES_CLIENT_SECRET is required}\"}"

put_parameter "/solidaria/${ENVIRONMENT}/session/state" "on"
echo "LocalStack initialization complete"
