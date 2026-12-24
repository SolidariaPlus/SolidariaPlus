#!/usr/bin/env bash
# Functional and load tests of MS-01 against the running service: its stores, the service with the
# local profile and a token issuer that stands for MS-17. The CI and a developer run this same
# script (README, "Tests").
#
#   bash services/d01-membership/member-management-service/postman/run.sh             # Postman
#   bash services/d01-membership/member-management-service/postman/run.sh load        # k6
#
# The containers belong to their own Compose project, so they start empty on every run and the data
# of the development stack is kept. Stop that stack and any running MS-01 first: the ports are shared.
set -euo pipefail

MODE="${1:-functional}"
case "$MODE" in functional | load) ;; *) echo "Unknown mode $MODE: functional or load"; exit 1 ;; esac

SERVICE_DIR=services/d01-membership/member-management-service
cd "$(dirname "$0")/../../../.."

export COMPOSE_PROJECT_NAME=solidaria-functional-ms01
export IDENTITY_ISSUER=http://token-issuer.test/auth
ISSUER_PORT=9899
ISSUER_URL=http://127.0.0.1:$ISSUER_PORT
BASE_URL=http://localhost:8081
REPORTS="$SERVICE_DIR/build/test-results/functional"
LOG="$SERVICE_DIR/build/functional-service.log"
STORES=(postgres postgres-provisioner valkey kafka kafka-provisioner localstack)
SERVICE_PID=""
ISSUER_PID=""

compose() { docker compose --profile identity "$@"; }

cleanup() {
  status=$?
  [ -z "$SERVICE_PID" ] || kill "$SERVICE_PID" 2>/dev/null || true
  [ -z "$ISSUER_PID" ] || kill "$ISSUER_PID" 2>/dev/null || true
  [ "$status" = 0 ] || { echo "--- Last lines of the service log ($LOG)"; tail -60 "$LOG" 2>/dev/null || true; }
  compose down -v >/dev/null 2>&1 || true
  exit "$status"
}

if curl -s -o /dev/null "$BASE_URL/actuator/health" 2>/dev/null; then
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

bash .github/scripts/gradle.sh :member-management-service:bootJar --console=plain

mkdir -p "$REPORTS"
trap cleanup EXIT
compose down -v >/dev/null 2>&1 || true
compose up -d --wait "${STORES[@]}"

node "$SERVICE_DIR/postman/token-issuer.mjs" "$ISSUER_PORT" &
ISSUER_PID=$!

SPRING_PROFILES_ACTIVE=local IDENTITY_JWKS_URI="$ISSUER_URL/jwks" \
  "$java" -jar "$SERVICE_DIR/build/libs/app.jar" >"$LOG" 2>&1 &
SERVICE_PID=$!
# Readiness, as Kubernetes asks: the overall health reports DOWN here because the cache user may
# not run the INFO command of the Redis indicator.
READY="$BASE_URL/actuator/health/readiness"
for _ in $(seq 1 90); do
  curl -fsS -o /dev/null "$READY" 2>/dev/null && break
  kill -0 "$SERVICE_PID" 2>/dev/null || { echo "The service stopped while starting"; exit 1; }
  sleep 2
done
curl -fsS -o /dev/null "$READY"

# Each call of the issuer without "sub" is another person, so the two board tokens differ.
token() { curl -fsS "$ISSUER_URL/token?$1"; }
teller=$(token "role=TELLER")
board=$(token "role=BOARD")
second_board=$(token "role=BOARD")
compliance=$(token "role=BOARD&fn=COMPLIANCE")

# newman <collection> <report name> [options]
run_collection() {
  local collection=$1 report=$2
  shift 2
  npx --yes newman@6 run "$collection" \
    -e "$SERVICE_DIR/postman/environments/local.postman_environment.json" \
    --env-var "issuerUrl=$ISSUER_URL" --env-var "tellerToken=$teller" --env-var "boardToken=$board" \
    --env-var "secondBoardToken=$second_board" --env-var "complianceToken=$compliance" \
    --env-var "tellerAccessToken=$teller" \
    --reporters cli,junit --reporter-junit-export "$REPORTS/$report.xml" "$@"
}
LIFECYCLE="$SERVICE_DIR/postman/member-management-lifecycle.postman_collection.json"

if [ "$MODE" = functional ]; then
  run_collection "$LIFECYCLE" lifecycle
  # The collection that is also run by hand against QA: smoke, reads and negative cases.
  run_collection "$SERVICE_DIR/postman/member-management.postman_collection.json" reads \
    --env-var "memberAccessToken=$(token "role=MEMBER&mid=00000000-0000-7000-8000-000000000001")"
  exit 0
fi

# Load: one admitted member, then the eligibility query of RNF-01-01 with k6.
globals="$SERVICE_DIR/build/load-globals.json"
run_collection "$LIFECYCLE" load-setup --folder Registration --folder Admission --export-globals "$globals"
member_id=$(node -e 'const g=require("./"+process.argv[1]); console.log(g.values.find((v) => v.key === "loadMemberId").value)' "$globals")

mkdir -p k6-report
# A container reaches the host by this name, on Docker Desktop and, with the mapping, on Linux.
load_token=$(token "role=TELLER&ttl=3600")
# k6_run <req/s> <duration> <p95 ms> [k6 options]
k6_run() {
  local rate=$1 duration=$2 p95=$3
  shift 3
  BASE_URL=http://host.docker.internal:8081 MEMBER_ID="$member_id" TOKEN="$load_token" \
    RATE="$rate" DURATION="$duration" P95_MS="$p95" MSYS_NO_PATHCONV=1 \
    docker run --rm --user "$(id -u):$(id -g)" --add-host=host.docker.internal:host-gateway -v "$PWD:/w" -w /w \
    -e BASE_URL -e MEMBER_ID -e TOKEN -e RATE -e DURATION -e P95_MS \
    grafana/k6:1.0.0 run --include-system-env-vars "$@" tests/load/member-eligibility.js
}
echo "Warm-up of the JVM, not measured"
k6_run 20 30s 10000 --quiet
k6_run "${RATE:-50}" "${DURATION:-60s}" 100 --summary-export k6-report/member-eligibility.json
