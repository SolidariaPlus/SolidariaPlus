#!/usr/bin/env bash
# Functional, communication and load tests of MS-08 with the real services of the backend: MS-17 (tokens), MS-01
# (members), MS-03 (accounts), MS-04 (dues) and MS-08, over the stores and brokers of compose.yaml. MS-09 does not
# exist yet, so its till sessions are produced by the script.
#
#   bash services/d04-teller-treasury/teller-transactions-service/postman/run.sh          # functional
#   bash services/d04-teller-treasury/teller-transactions-service/postman/run.sh load     # k6 latency gate
#
# The containers belong to their own Compose project, so they start empty. Stop the development stack and any
# running service first: the ports are shared. KEEP=true leaves services and stores running to inspect them.
set -euo pipefail

MODE="${1:-functional}"
case "$MODE" in functional | load) ;; *) echo "Unknown mode $MODE: functional or load"; exit 1 ;; esac

SERVICE_DIR=services/d04-teller-treasury/teller-transactions-service
DUES_DIR=services/d02-savings/interest-and-contributions-service
IDENTITY_DIR=services/d07-identity/identity-access-service
MEMBERS_DIR=services/d01-membership/member-management-service
SAVINGS_DIR=services/d02-savings/core-savings-service
cd "$(dirname "$0")/../../../.."

export COMPOSE_PROJECT_NAME=solidaria-functional-ms08
export STAFF_LOCAL_PASSWORD=local-staff-password
MS17=http://localhost:8097/auth
MS01=http://localhost:8081
MS03=http://localhost:8083
MS04=http://localhost:8084
MS08=http://localhost:8088
BUILD="$SERVICE_DIR/build"
WORK="$BUILD/functional"
REPORTS="$BUILD/test-results/functional"
STORES=(postgres postgres-provisioner valkey kafka kafka-provisioner rabbitmq rabbitmq-provisioner localstack)
PIDS=()

compose() { docker compose --profile identity "$@"; }

cleanup() {
  status=$?
  if [ "$status" != 0 ]; then
    for log in "$WORK"/*.log; do
      echo "--- Errors of $log"
      grep -E '"level":"ERROR"|"log.level":"ERROR"|APPLICATION FAILED' "$log" 2>/dev/null | tail -5 | cut -c1-600 || true
    done
  fi
  if [ "${KEEP:-false}" != true ]; then
    for pid in "${PIDS[@]}"; do kill "$pid" 2>/dev/null || true; done
    compose down -v >/dev/null 2>&1 || true
  fi
  exit "$status"
}

for url in "$MS17" "$MS01" "$MS03" "$MS04" "$MS08"; do
  if curl -s -o /dev/null "$url/actuator/health" 2>/dev/null; then
    echo "Something already answers on $url: stop it first"
    exit 1
  fi
done

is_java21() { "$1" -version 2>&1 | grep -q 'version "21'; }
java="${JAVA_HOME:+$JAVA_HOME/bin/}java"
if ! is_java21 "$java"; then
  while IFS= read -r home; do
    java="$home/bin/java"
    is_java21 "$java" && break
  done < <(./gradlew -q javaToolchains | sed -n 's/.*Location:[[:space:]]*//p' | tr -d '\r')
  is_java21 "$java" || { echo "Java 21 not found: set JAVA_HOME to a JDK 21"; exit 1; }
fi

# MS-17 serves the sign-in pages of the auth portal
[ -f apps/auth-portal/dist/index.html ] || pnpm exec turbo run build --filter=@solidariaplus/auth-portal
bash .github/scripts/gradle.sh :identity-access-service:bootJar :member-management-service:bootJar \
  :core-savings-service:bootJar :interest-and-contributions-service:bootJar \
  :teller-transactions-service:bootJar --console=plain

rm -rf "$WORK" && mkdir -p "$WORK" "$REPORTS"
trap cleanup EXIT
compose down -v >/dev/null 2>&1 || true
# The Kafka provisioner creates one ACL per JVM and can outlast its health check on a slow workstation
if ! compose up -d --wait "${STORES[@]}"; then
  for _ in $(seq 1 90); do
    compose exec -T kafka-provisioner test -f /tmp/provisioned && break
    sleep 10
  done
  compose exec -T kafka-provisioner test -f /tmp/provisioned
fi

# start <name> <jar directory> <base url> [VAR=value...]
start() {
  local name=$1 dir=$2
  shift 3
  env SPRING_PROFILES_ACTIVE=local "$@" "$java" -Xmx384m -jar "$dir/build/libs/app.jar" >"$WORK/$name.log" 2>&1 &
  PIDS+=($!)
}
wait_ready() {
  for _ in $(seq 1 150); do
    curl -fsS -o /dev/null "$1/actuator/health/readiness" 2>/dev/null && return 0
    sleep 2
  done
  echo "Not ready: $1"
  return 1
}
# The password of the broker may come from .env, which only Compose reads
rabbit_password="$(compose exec -T rabbitmq printenv RABBITMQ_DEFAULT_PASS | tr -d '\r')"

start ms17 "$IDENTITY_DIR" "$MS17"
wait_ready "$MS17"
# MS-01 checks the issuer and by default expects the web dev server; these tokens come from MS-17 directly
start ms01 "$MEMBERS_DIR" "$MS01" IDENTITY_ISSUER="$MS17"
start ms03 "$SAVINGS_DIR" "$MS03" SPRING_RABBITMQ_HOST=127.0.0.1 SPRING_RABBITMQ_PASSWORD="$rabbit_password"
start ms04 "$DUES_DIR" "$MS04" SOLIDARIA_CONTRIBUTIONS_AMQP_HOST=127.0.0.1 \
  SOLIDARIA_CONTRIBUTIONS_AMQP_PASSWORD="$rabbit_password"
start ms08 "$SERVICE_DIR" "$MS08"
for url in "$MS01" "$MS03" "$MS04" "$MS08"; do wait_ready "$url"; done
echo "OK the five services are ready"

json() { node -e 'const v=JSON.parse(require("fs").readFileSync(0,"utf8")); const r=process.argv[1].split(".").reduce((o,k)=>o?.[k], v); console.log(typeof r === "object" ? JSON.stringify(r) : r)' "$1"; }
uuid() { node -e 'console.log(require("node:crypto").randomUUID())'; }
# Business dates in America/Guayaquil (UTC-5): date_of <JavaScript expression over the Date d>
date_of() { node -e 'const d=new Date(Date.now()-5*3600e3); console.log(eval(process.argv[1]))' "$1"; }

sql() { compose exec -T postgres psql -U postgres -d "$1" -v ON_ERROR_STOP=1 -tAc "$2" | tr -d '\r'; }
# wait_sql <description> <database> <query> <expected>
wait_sql() {
  for _ in $(seq 1 90); do
    [ "$(sql "$2" "$3")" = "$4" ] && return 0
    sleep 2
  done
  echo "Timed out: $1 (got '$(sql "$2" "$3")', expected '$4')"
  return 1
}

newman() { npx --yes newman@6 run "$@"; }
# The database is new on every run, so the staff enrol here
sign_in() { TOTP_ENROL=true node "$DUES_DIR/postman/sign-in.mjs" "$@"; }
teller=$(sign_in staff "${TELLER_USER:-ana.prue01}")
board=$(sign_in staff "${BOARD_USER:-fernanda.prue19}")
second_teller=$(sign_in staff luis.fict02)
echo "OK staff signed in with MS-17 (two tellers, board)"

k6_run() {
  MSYS_NO_PATHCONV=1 docker run --rm --user "$(id -u):$(id -g)" \
    --add-host=host.docker.internal:host-gateway -v "$PWD:/w" -w /w grafana/k6:1.0.0 run "$@"
}

# run_job <job> [name=value...]: the CronJob of the chart, as a process of its own
run_job() {
  local job=$1
  shift
  env SPRING_PROFILES_ACTIVE=local GRPC_SERVER_PORT=0 SOLIDARIA_CONTRIBUTIONS_AMQP_HOST=127.0.0.1 \
    SOLIDARIA_CONTRIBUTIONS_AMQP_PASSWORD="$rabbit_password" \
    "$java" -Xmx384m -jar "$DUES_DIR/build/libs/app.jar" --spring.main.web-application-type=none \
    --spring.batch.job.enabled=true --spring.batch.job.name="$job" --spring.kafka.listener.auto-startup=false \
    "$@" >"$WORK/job-$job.log" 2>&1 || { echo "Job $job failed, see $WORK/job-$job.log"; return 1; }
}

# produce <topic> <source> <type> <data json>: an event of a service that does not exist yet
produce() {
  printf '{"specversion":"1.0","id":"%s","source":"/services/%s","type":"%s","time":"%s","datacontenttype":"application/json","data":%s}\n' \
    "$(uuid)" "$2" "$3" "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$4" |
    compose exec -T kafka-provisioner bash -c '
      printf "security.protocol=SASL_PLAINTEXT\nsasl.mechanism=SCRAM-SHA-512\nsasl.jaas.config=org.apache.kafka.common.security.scram.ScramLoginModule required username=\"admin\" password=\"%s\";\n" "$KAFKA_ADMIN_PASSWORD" > /tmp/admin.properties
      /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server kafka:9092 --producer.config /tmp/admin.properties --topic '"$1"
}
subject_of() { node -e 'console.log(JSON.parse(Buffer.from(process.argv[1].split(".")[1], "base64url")).sub)' "$1"; }
# open_session <teller token>: MS-09 opens a till with 2,000.00; prints its identifier
open_session() {
  local session
  session=$(uuid)
  produce vault-reconciliation.events vault-reconciliation-service ec.solidariaplus.cash.SessionOpened.v1 \
    "{\"sessionId\":\"$session\",\"tellerSub\":\"$(subject_of "$1")\",\"stationId\":\"ST-01\",\"openingCashCents\":200000,\"businessDate\":\"$(date_of 'd.toISOString().slice(0,10)')\",\"openedAt\":\"$(date -u +%Y-%m-%dT%H:%M:%SZ)\"}"
  wait_sql "the till session reaches MS-08" teller_transactions \
    "SELECT count(*) FROM session_replica WHERE session_id = '$session'" 1 >&2
  echo "$session"
}

# admit_member: MS-01 admits one; MS-17, MS-03 and MS-04 learn about them from its events. Prints the identifier.
admit_member() {
  newman "$MEMBERS_DIR/postman/member-management-lifecycle.postman_collection.json" \
    -e "$MEMBERS_DIR/postman/environments/local.postman_environment.json" \
    --env-var "tellerToken=$teller" --env-var "tellerAccessToken=$teller" --env-var "boardToken=$board" \
    --env-var "secondBoardToken=$board" --env-var "complianceToken=$board" \
    --folder Registration --folder Admission --export-globals "$WORK/member.json" --silent >&2
  local member
  member=$(node -e 'const g=require("./"+process.argv[1]).values; console.log((g.find((v)=>v.key==="loadMemberId") ?? g.find((v)=>v.key==="memberId")).value)' "$WORK/member.json")
  wait_sql "MemberAdmitted reaches MS-17" identity_access \
    "SELECT count(*) FROM member_accounts WHERE member_id = '$member'" 1 >&2
  wait_sql "MemberAdmitted opens an account in MS-03" core_savings \
    "SELECT count(*) FROM savings_accounts WHERE member_id = '$member'" 1 >&2
  wait_sql "MemberAdmitted reaches MS-04" interest_contributions \
    "SELECT count(*) FROM member_replica WHERE member_id = '$member' AND active" 1 >&2
  echo "$member"
}

member=$(admit_member)
wait_sql "the eligibility heartbeat of MS-01 reaches MS-03" core_savings \
  "SELECT count(*) > 0 FROM eligibility_heartbeat WHERE last_heartbeat_at > now() - interval '5 minutes'" t
session=$(open_session "$teller")
echo "OK MS-01 -> MS-17, MS-03, MS-04; till session open in MS-08"

if [ "$MODE" = load ]; then
  members="$member"
  for _ in $(seq 1 "${LOAD_EXTRA_MEMBERS:-9}"); do members="$members,$(admit_member)"; done
  open_session "$second_teller" >/dev/null
  mkdir -p k6-report
  load_k6() {
    k6_run -e BASE_URL=http://host.docker.internal:8088 -e TELLER_TOKENS="$teller,$second_teller" \
      -e MEMBER_IDS="$members" "$@" "$SERVICE_DIR/postman/load.js"
  }
  echo "Warm-up of the JVMs, not measured"
  load_k6 -e VUS=10 -e DURATION=60s -e P95_MS=10000 -e P99_MS=20000 --quiet
  # The measured concurrency reaches code paths and pool sizes that the light warm-up does not
  load_k6 -e VUS="${VUS:-25}" -e DURATION=60s -e P95_MS=10000 -e P99_MS=20000 --quiet
  load_k6 -e VUS="${VUS:-25}" -e DURATION="${DURATION:-60s}" --summary-export k6-report/teller-transactions.json
  gaps=$(sql teller_transactions "SELECT max(split_part(folio, '-', 2)::int) - min(split_part(folio, '-', 2)::int) + 1 - count(*) FROM transactions WHERE folio IS NOT NULL AND session_id IN (SELECT session_id FROM session_replica WHERE status = 'OPEN')")
  echo "Folio gaps under load: $gaps"
  [ "$gaps" = 0 ]
  exit
fi

# --- Activation and sign-in of the member, and one month of dues to collect
member_number=$(sql member_management "SELECT member_number FROM members WHERE member_id = '$member'")
member_password='Local-Member-Password-2026'
activation_code=$(curl -fsS -X POST -H "Authorization: Bearer $teller" "$MS17/members/$member/activation-codes" | json code)
sign_in activate "$member_number" "$activation_code" "$member_password"
member_token=$(sign_in member "$member_number" "$member_password")
run_job ordinary-dues-issue "period=$(date_of 'new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth()-1, 1)).toISOString().slice(0,7)')"
echo "OK member activated and signed in; dues issued"
dues_of_member() {
  sql interest_contributions "SELECT coalesce(sum(outstanding_cents), 0) FROM dues WHERE member_id = '$member'"
}
dues_before=$(dues_of_member)

newman "$SERVICE_DIR/postman/teller-transactions.postman_collection.json" \
  -e "$SERVICE_DIR/postman/teller-transactions.local.postman_environment.json" \
  --env-var "tellerToken=$teller" --env-var "boardToken=$board" --env-var "memberToken=$member_token" \
  --env-var "memberId=$member" --env-var "sessionId=$session" \
  --reporters cli,junit --reporter-junit-export "$REPORTS/teller-transactions.xml"

# --- What the other services did with the events and commands of MS-08
# 50.00 + 10.00 collected - 5.00 withdrawn - 10.00 reversed
wait_sql "the balance of MS-03 reflects the window" core_savings \
  "SELECT balance_cents FROM savings_accounts WHERE member_id = '$member'" 4500
echo "OK MS-08 -> MS-03 (gRPC): balance 45.00 after deposit, collection, withdrawal and reversal"
wait_sql "MS-04 applies and then reverses the contribution" interest_contributions \
  "SELECT coalesce(sum(outstanding_cents), 0) FROM dues WHERE member_id = '$member'" "$dues_before"
echo "OK MS-08 -> MS-04 (Kafka): the dues are back after the reversal"
wait_sql "the outbox of MS-08 is drained" teller_transactions \
  "SELECT count(*) FROM outbox WHERE published_at IS NULL" 0
echo "All functional and communication checks passed"
