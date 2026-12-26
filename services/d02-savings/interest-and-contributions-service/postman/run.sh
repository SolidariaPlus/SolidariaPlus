#!/usr/bin/env bash
# Functional, communication and load tests of MS-04 with the real services of the backend: MS-17 (tokens), MS-01
# (members), MS-03 (accounts) and MS-04, over the stores and brokers of compose.yaml. MS-08 does not exist yet,
# so its payment events are produced by the script.
#
#   bash services/d02-savings/interest-and-contributions-service/postman/run.sh          # functional
#   bash services/d02-savings/interest-and-contributions-service/postman/run.sh load     # k6 and accrual time
#
# The containers belong to their own Compose project, so they start empty. Stop the development stack and any
# running service first: the ports are shared. KEEP=true leaves services and stores running to inspect them.
set -euo pipefail

MODE="${1:-functional}"
case "$MODE" in functional | load) ;; *) echo "Unknown mode $MODE: functional or load"; exit 1 ;; esac

SERVICE_DIR=services/d02-savings/interest-and-contributions-service
IDENTITY_DIR=services/d07-identity/identity-access-service
MEMBERS_DIR=services/d01-membership/member-management-service
SAVINGS_DIR=services/d02-savings/core-savings-service
cd "$(dirname "$0")/../../../.."

export COMPOSE_PROJECT_NAME=solidaria-functional-ms04
export STAFF_LOCAL_PASSWORD=local-staff-password
MS17=http://localhost:8097/auth
MS01=http://localhost:8081
MS03=http://localhost:8083
MS04=http://localhost:8084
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

for url in "$MS17" "$MS01" "$MS03" "$MS04"; do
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
  :core-savings-service:bootJar :interest-and-contributions-service:bootJar --console=plain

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
start ms04 "$SERVICE_DIR" "$MS04" SOLIDARIA_CONTRIBUTIONS_AMQP_HOST=127.0.0.1 \
  SOLIDARIA_CONTRIBUTIONS_AMQP_PASSWORD="$rabbit_password"
for url in "$MS01" "$MS03" "$MS04"; do wait_ready "$url"; done
echo "OK the four services are ready"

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
sign_in() { TOTP_ENROL=true node "$SERVICE_DIR/postman/sign-in.mjs" "$@"; }
teller=$(sign_in staff "${TELLER_USER:-ana.prue01}")
board=$(sign_in staff "${BOARD_USER:-fernanda.prue19}")
accountant=$(sign_in staff isabel.ejem21)
echo "OK staff signed in with MS-17 (teller, board, accountant)"

m2m() {
  curl -fsS -u "solidaria-services:${SERVICES_CLIENT_SECRET:-local-services-secret}" \
    -d 'grant_type=client_credentials&scope=solidaria.internal' "$MS17/oauth2/token" | json access_token
}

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
    "$java" -Xmx384m -jar "$SERVICE_DIR/build/libs/app.jar" --spring.main.web-application-type=none \
    --spring.batch.job.enabled=true --spring.batch.job.name="$job" --spring.kafka.listener.auto-startup=false \
    "$@" >"$WORK/job-$job.log" 2>&1 || { echo "Job $job failed, see $WORK/job-$job.log"; return 1; }
}

if [ "$MODE" = load ]; then
  accounts="${ACCOUNTS:-10000}"
  members="${MEMBERS:-1000}"
  day=$(date_of 'new Date(d-864e5).toISOString().slice(0,10)')
  echo "Seeding $accounts accounts in MS-03 and $members members with dues in MS-04"
  sql core_savings "
    INSERT INTO savings_accounts (account_id, member_id, balance_cents, available_cents, status, opened_at)
    SELECT md5('load' || n)::uuid, md5('member' || n)::uuid, 100000, 100000, 'ACTIVE', now() - interval '10 days'
    FROM generate_series(1, $accounts) n;
    INSERT INTO closing_balance_snapshots (account_id, business_date, balance_cents, held_cents, currency_code, closed_at)
    SELECT account_id, DATE '$day', balance_cents, 0, 'USD', now() FROM savings_accounts ON CONFLICT DO NOTHING" >/dev/null
  sql interest_contributions "
    INSERT INTO member_replica (member_id, active, changed_at)
    SELECT ('40000000-0000-4000-8000-' || lpad(n::text, 12, '0'))::uuid, FALSE, now()
    FROM generate_series(1, $members) n;
    INSERT INTO runs (run_id, run_type, run_key, status, started_at) VALUES
      ('50000000-0000-4000-8000-000000000001', 'ORDINARY_DUES', 'load', 'COMPLETED', now());
    INSERT INTO dues (due_id, member_id, due_type, period, due_date, amount_cents, outstanding_cents, run_id)
    SELECT md5(m.member_id::text || p)::uuid, m.member_id, 'ORDINARY', p, (p || '-15')::date, 500, 500,
           '50000000-0000-4000-8000-000000000001'
    FROM member_replica m CROSS JOIN unnest(ARRAY['2026-09', '2026-10', '2026-11']) p
    WHERE m.member_id::text LIKE '40000000-%'" >/dev/null

  mkdir -p k6-report
  load_k6() {
    k6_run -e GRPC_ADDR=host.docker.internal:9095 -e SERVICE_TOKEN="$(m2m)" -e USER_TOKEN="$teller" \
      -e MEMBERS="$members" "$@" "$SERVICE_DIR/postman/load.js"
  }
  echo "Warm-up of the JVM, not measured"
  load_k6 -e RATE=20 -e DURATION=30s -e P95_MS=10000 --quiet
  status=0
  load_k6 -e RATE="${RATE:-100}" -e DURATION="${DURATION:-60s}" \
    --summary-export k6-report/interest-and-contributions-dues.json || status=1

  started=$(date +%s)
  run_job daily-accrual "date=$day"
  seconds=$(($(date +%s) - started))
  accrued=$(sql interest_contributions "SELECT count(*) FROM daily_accruals WHERE accrual_date = '$day'")
  echo "Daily accrual of $accrued accounts in $seconds s (limit ${ACCRUAL_LIMIT_SECONDS:-600} s)"
  printf '{"accounts": %s, "seconds": %s}\n' "$accrued" "$seconds" >k6-report/interest-and-contributions-accrual.json
  [ "$accrued" -ge "$accounts" ] && [ "$seconds" -le "${ACCRUAL_LIMIT_SECONDS:-600}" ] || status=1
  exit "$status"
fi

# --- MS-01 admits a member; MS-17, MS-03 and MS-04 learn about them from its events
newman "$MEMBERS_DIR/postman/member-management-lifecycle.postman_collection.json" \
  -e "$MEMBERS_DIR/postman/environments/local.postman_environment.json" \
  --env-var "tellerToken=$teller" --env-var "tellerAccessToken=$teller" --env-var "boardToken=$board" \
  --env-var "secondBoardToken=$board" --env-var "complianceToken=$board" \
  --folder Registration --folder Admission --export-globals "$WORK/member.json" --silent
global() {
  node -e 'const g=require("./"+process.argv[1]); console.log(g.values.find((v)=>v.key===process.argv[2]).value)' \
    "$WORK/member.json" "$1"
}
member=$(global loadMemberId 2>/dev/null || global memberId)
member_number=$(sql member_management "SELECT member_number FROM members WHERE member_id = '$member'")
wait_sql "MemberAdmitted reaches MS-17" identity_access \
  "SELECT count(*) FROM member_accounts WHERE member_id = '$member'" 1
wait_sql "MemberAdmitted opens an account in MS-03" core_savings \
  "SELECT count(*) FROM savings_accounts WHERE member_id = '$member'" 1
wait_sql "MemberAdmitted reaches MS-04" interest_contributions \
  "SELECT count(*) FROM member_replica WHERE member_id = '$member' AND active" 1
wait_sql "the eligibility heartbeat of MS-01 reaches MS-03" core_savings \
  "SELECT count(*) > 0 FROM eligibility_heartbeat WHERE last_heartbeat_at > now() - interval '5 minutes'" t
account=$(sql core_savings "SELECT account_id FROM savings_accounts WHERE member_id = '$member'")
echo "OK MS-01 -> MS-17, MS-03, MS-04: member $member_number, account $account"

# --- Money in MS-03, dated before the end of last month so that it accrues on that closed day
k6_run -e GRPC_ADDR=host.docker.internal:9090 -e ACCOUNT_ID="$account" -e AMOUNT_CENTS=100000 \
  -e SERVICE_TOKEN="$(m2m)" -e USER_TOKEN="$teller" --quiet "$SERVICE_DIR/postman/deposit.js"
days=$(date_of 'd.getUTCDate() + 1')
sql core_savings "
  ALTER TABLE savings_account_events DISABLE TRIGGER trg_savings_account_events_immutable;
  UPDATE savings_account_events SET occurred_at = occurred_at - make_interval(days => $days),
    business_date = business_date - $days WHERE account_id = '$account';
  ALTER TABLE savings_account_events ENABLE TRIGGER trg_savings_account_events_immutable;
  UPDATE savings_accounts SET opened_at = opened_at - make_interval(days => $days) WHERE account_id = '$account'" \
  >/dev/null
echo "OK deposit of 1,000.00 by the teller (gRPC with the tokens of MS-17)"

# --- Jobs of MS-04
accrual_day=$(date_of 'new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth(), 0)).toISOString().slice(0,10)')
credit_month=${accrual_day%-*}
due_period=$(date_of 'new Date(Date.UTC(d.getUTCFullYear(), d.getUTCMonth()-2, 1)).toISOString().slice(0,7)')
run_job ordinary-dues-issue "period=$due_period"
run_job daily-accrual "date=$accrual_day"
[ "$(sql interest_contributions "SELECT closing_balance_cents || '/' || round(accrued_cents) FROM daily_accruals WHERE account_id = '$account'")" = "100000/10" ] ||
  { echo "The accrual of $account on $accrual_day is not 0.10 on 1,000.00"; exit 1; }
echo "OK MS-04 -> MS-03 (gRPC): 0.10 accrued on 1,000.00"

eligibility() {
  curl -fsS -H "Authorization: Bearer $teller" -H 'content-type: application/json' \
    -d "{\"query\":\"{ eligibility(memberId: \\\"$member\\\") { canVote restrictions } }\"}" "$MS01/api/membership/member-management/graphql"
}
wait_eligibility() {
  for _ in $(seq 1 60); do
    [ "$(eligibility | json data.eligibility.canVote)" = "$1" ] && return 0
    sleep 3
  done
  echo "MS-01 did not reach canVote=$1: $(eligibility)"
  return 1
}
wait_eligibility false
echo "OK MS-04 -> MS-01 (Kafka): MemberInArrears removes the right to vote"

balance() { sql core_savings "SELECT balance_cents FROM savings_accounts WHERE account_id = '$account'"; }
run_job monthly-credit "month=$credit_month"
wait_sql "the interest credit reaches MS-03" core_savings \
  "SELECT balance_cents FROM savings_accounts WHERE account_id = '$account'" 100010
run_job monthly-credit "month=$credit_month"
run_job daily-accrual "date=$accrual_day"
sleep 5
[ "$(balance)" = 100010 ] || { echo "A repeated job credited twice"; exit 1; }
echo "OK MS-04 -> MS-03 (RabbitMQ): interest credited once, repeating the jobs changes nothing"

# --- Member activation and sign-in, once MS-17 knows them
member_password='Local-Member-Password-2026'
activation_code=$(curl -fsS -X POST -H "Authorization: Bearer $teller" "$MS17/members/$member/activation-codes" | json code)
sign_in activate "$member_number" "$activation_code" "$member_password"
member_token=$(sign_in member "$member_number" "$member_password")
echo "OK member activated and signed in with MS-17"

newman "$SERVICE_DIR/postman/interest-and-contributions.postman_collection.json" \
  -e "$SERVICE_DIR/postman/interest-and-contributions.local.postman_environment.json" \
  --env-var "tellerAccessToken=$teller" --env-var "boardAccessToken=$board" \
  --env-var "accountantAccessToken=$accountant" --env-var "memberAccessToken=$member_token" \
  --env-var "memberId=$member" --env-var "creditMonth=$credit_month" \
  --env-var "rateFrom=$accrual_day" --env-var "minutesNumber=ASM-$(date +%s)" \
  --env-var "minutesDate=$accrual_day" --env-var "dueDate=$(date_of 'new Date(+d+30*864e5).toISOString().slice(0,10)')" \
  --reporters cli,junit --reporter-junit-export "$REPORTS/interest-and-contributions.xml"

# 500 ordinary (overdue) + 100 extraordinary
k6_run -e GRPC_ADDR=host.docker.internal:9095 -e MEMBER_ID="$member" -e EXPECTED_CENTS=600 \
  -e SERVICE_TOKEN="$(m2m)" -e USER_TOKEN="$teller" --quiet "$SERVICE_DIR/postman/grpc-functional.js"
echo "OK gRPC GetOutstandingDues"

# --- Payments of MS-08 (simulated): produce <type> <data json>
produce() {
  printf '{"specversion":"1.0","id":"%s","source":"/services/teller-transactions-service","type":"%s","time":"%s","datacontenttype":"application/json","data":%s}\n' \
    "$(uuid)" "$1" "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$2" |
    compose exec -T kafka-provisioner bash -c '
      printf "security.protocol=SASL_PLAINTEXT\nsasl.mechanism=SCRAM-SHA-512\nsasl.jaas.config=org.apache.kafka.common.security.scram.ScramLoginModule required username=\"admin\" password=\"%s\";\n" "$KAFKA_ADMIN_PASSWORD" > /tmp/admin.properties
      /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server kafka:9092 --producer.config /tmp/admin.properties --topic teller-transactions.events'
}
outstanding() {
  sql interest_contributions "SELECT coalesce(sum(outstanding_cents), 0) FROM dues WHERE member_id = '$member'"
}
payment=$(uuid)
transaction=$(uuid)
produce ec.solidariaplus.cash.ContributionPaymentReceived.v1 \
  "{\"paymentId\":\"$payment\",\"transactionId\":\"$transaction\",\"memberId\":\"$member\",\"amountCents\":600,\"occurredAt\":\"$(date -u +%Y-%m-%dT%H:%M:%SZ)\"}"
wait_sql "the payment settles the dues" interest_contributions \
  "SELECT coalesce(sum(outstanding_cents), 0) FROM dues WHERE member_id = '$member'" 0
wait_eligibility true
echo "OK payment settles the dues and ArrearsCleared restores the vote in MS-01"
produce ec.solidariaplus.cash.ContributionPaymentReversed.v1 \
  "{\"reversalId\":\"$(uuid)\",\"paymentId\":\"$payment\",\"transactionId\":\"$transaction\",\"occurredAt\":\"$(date -u +%Y-%m-%dT%H:%M:%SZ)\"}"
wait_sql "the reversal restores the dues" interest_contributions \
  "SELECT sum(outstanding_cents) FROM dues WHERE member_id = '$member'" 600
wait_eligibility false
echo "OK reversal restores the dues and the arrears"

wait_sql "the outbox of MS-04 is drained" interest_contributions \
  "SELECT count(*) FROM outbox WHERE status <> 'PUBLISHED'" 0

# --- MS-17 closes the session of the member; MS-04 rejects the token
status_of_member() {
  curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $member_token" \
    -H 'content-type: application/json' -d '{"query":"{ myDues { totalOutstanding } }"}' "$MS04/graphql"
}
[ "$(status_of_member)" = 200 ] || { echo "The member token is not accepted"; exit 1; }
curl -fsS -o /dev/null -X DELETE -H "Authorization: Bearer $member_token" "$MS17/sessions/current"
for _ in $(seq 1 30); do [ "$(status_of_member)" = 401 ] && break; sleep 2; done
[ "$(status_of_member)" = 401 ] || { echo "The revoked session is still accepted by MS-04"; exit 1; }
echo "OK MS-17 -> MS-04 (Kafka): the closed session is rejected"
echo "All functional and communication checks passed"
