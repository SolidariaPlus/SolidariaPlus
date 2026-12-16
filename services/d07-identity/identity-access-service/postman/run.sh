#!/usr/bin/env bash
# Functional tests of MS-17: its stores, the service with the local profile and the Postman
# collection with newman. The CI and a developer run this same script (README, "Tests").
#
#   bash services/d07-identity/identity-access-service/postman/run.sh
#
# The containers belong to their own Compose project, so they start empty on every run and the data
# of the development stack is kept. Stop that stack and any running MS-17 first: the ports are shared.
set -euo pipefail

SERVICE_DIR=services/d07-identity/identity-access-service
cd "$(dirname "$0")/../../../.."

export COMPOSE_PROJECT_NAME=solidaria-functional
# The password the collection signs staff in with: it wins over the one of a local .env.
export STAFF_LOCAL_PASSWORD=local-staff-password
BASE_URL=http://localhost:8097/auth
REPORTS="$SERVICE_DIR/build/test-results/functional"
LOG="$SERVICE_DIR/build/functional-service.log"
STORES=(postgres postgres-provisioner valkey kafka kafka-provisioner localstack)
SERVICE_PID=""

compose() { docker compose --profile identity "$@"; }

cleanup() {
  status=$?
  [ -z "$SERVICE_PID" ] || kill "$SERVICE_PID" 2>/dev/null || true
  [ "$status" = 0 ] || { echo "--- Last lines of the service log ($LOG)"; tail -60 "$LOG" 2>/dev/null || true; }
  compose down -v >/dev/null 2>&1 || true
  exit "$status"
}

if curl -fsS -o /dev/null "$BASE_URL/actuator/health" 2>/dev/null; then
  echo "Something already answers on $BASE_URL: stop it first"
  exit 1
fi

# The service needs Java 21. When JAVA_HOME or PATH give another one, take the JDK that Gradle uses.
is_java21() { "$1" -version 2>&1 | grep -q 'version "21'; }
java="${JAVA_HOME:+$JAVA_HOME/bin/}java"
if ! is_java21 "$java"; then
  while IFS= read -r home; do
    java="$home/bin/java"
    is_java21 "$java" && break
  done < <(./gradlew -q javaToolchains | sed -n 's/.*Location:[[:space:]]*//p' | tr -d '\r')
  is_java21 "$java" || { echo "Java 21 not found: set JAVA_HOME to a JDK 21"; exit 1; }
fi

[ ! -d apps/auth-portal ] || [ -f apps/auth-portal/dist/index.html ] || pnpm exec turbo run build --filter=@solidariaplus/auth-portal
bash .github/scripts/gradle.sh :identity-access-service:bootJar --console=plain

mkdir -p "$REPORTS"
trap cleanup EXIT
compose down -v >/dev/null 2>&1 || true
compose up -d --wait "${STORES[@]}"

SPRING_PROFILES_ACTIVE=local "$java" -jar "$SERVICE_DIR/build/libs/app.jar" >"$LOG" 2>&1 &
SERVICE_PID=$!
for _ in $(seq 1 60); do
  curl -fsS -o /dev/null "$BASE_URL/actuator/health" 2>/dev/null && break
  kill -0 "$SERVICE_PID" 2>/dev/null || { echo "The service stopped while starting"; exit 1; }
  sleep 2
done
curl -fsS -o /dev/null "$BASE_URL/actuator/health"

# A member only exists once MS-01 admits them: publish that event, as folder "00 Setup" describes.
uuid() { node -e 'console.log(require("node:crypto").randomUUID())'; }
member_id=$(uuid)
member_number=$((100000 + RANDOM))
event=$(printf '{"specversion":"1.0","id":"%s","source":"/services/member-management-service","type":"ec.solidariaplus.membership.MemberAdmitted.v1","datacontenttype":"application/json","data":{"memberId":"%s","memberNumber":"%s"}}' \
  "$(uuid)" "$member_id" "$member_number")
# shellcheck disable=SC2016 # expanded inside the container
printf '%s\n' "$event" | compose exec -T kafka-provisioner bash -c '
  printf "security.protocol=SASL_PLAINTEXT\nsasl.mechanism=SCRAM-SHA-512\nsasl.jaas.config=org.apache.kafka.common.security.scram.ScramLoginModule required username=\"admin\" password=\"%s\";\n" "$KAFKA_ADMIN_PASSWORD" > /tmp/admin.properties
  /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server kafka:9092 --producer.config /tmp/admin.properties --topic member-management.events'

created=""
for _ in $(seq 1 60); do
  created=$(compose exec -T postgres psql -U postgres -d identity_access -tAc \
    "SELECT 1 FROM member_accounts WHERE member_id = '$member_id'")
  [ "$created" = 1 ] && break
  sleep 2
done
[ "$created" = 1 ] || { echo "MemberAdmitted did not create the member account"; exit 1; }

npx --yes newman@6 run "$SERVICE_DIR/postman/identity-access.postman_collection.json" \
  -e "$SERVICE_DIR/postman/environments/local.postman_environment.json" \
  --env-var "memberId=$member_id" --env-var "memberNumber=$member_number" \
  --reporters cli,junit --reporter-junit-export "$REPORTS/newman.xml"
