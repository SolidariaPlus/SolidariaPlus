#!/usr/bin/env bash
# Functional, integration and load tests of MS-03 against the running services: the stores and brokers of
# compose.yaml, MS-01 (the real producer of the member events), MS-03 and a token issuer that stands for MS-17.
#
#   bash services/d02-savings/core-savings-service/postman/run.sh           # functional and integration
#   bash services/d02-savings/core-savings-service/postman/run.sh load      # k6
#
# The containers belong to their own Compose project, so they start empty on every run. Stop the development
# stack and any running MS-01 or MS-03 first: the ports are shared. KEEP=true leaves everything running and
# REUSE=true starts on the containers left by it.
set -euo pipefail

MODE="${1:-functional}"
case "$MODE" in functional | load) ;; *) echo "Unknown mode $MODE: functional or load"; exit 1 ;; esac

SERVICE_DIR=services/d02-savings/core-savings-service
MEMBERS_DIR=services/d01-membership/member-management-service
cd "$(dirname "$0")/../../../.."

export COMPOSE_PROJECT_NAME=solidaria-functional-ms03
export IDENTITY_ISSUER=http://token-issuer.test/auth
ISSUER_PORT=9899
ISSUER_URL=http://127.0.0.1:$ISSUER_PORT
BASE_URL=http://localhost:8083
REPORTS="$SERVICE_DIR/build/test-results/functional"
LOG="$SERVICE_DIR/build/functional-service.log"
MEMBERS_LOG="$SERVICE_DIR/build/functional-members.log"
STORES=(postgres postgres-provisioner valkey kafka kafka-provisioner rabbitmq rabbitmq-provisioner localstack)
PIDS=()

compose() { docker compose --profile identity "$@"; }

cleanup() {
  status=$?
  [ "$status" = 0 ] || { echo "--- Last lines of the service log ($LOG)"; tail -60 "$LOG" 2>/dev/null || true; }
  if [ "${KEEP:-false}" != true ]; then
    for pid in "${PIDS[@]}"; do kill "$pid" 2>/dev/null || true; done
    compose down -v >/dev/null 2>&1 || true
  fi
  exit "$status"
}

for url in "$BASE_URL/actuator/health" http://localhost:8081/actuator/health; do
  if curl -s -o /dev/null "$url" 2>/dev/null; then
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

bash .github/scripts/gradle.sh :member-management-service:bootJar :core-savings-service:bootJar --console=plain

mkdir -p "$REPORTS"
trap cleanup EXIT
[ "${REUSE:-false}" = true ] || compose down -v >/dev/null 2>&1 || true
# The Kafka provisioner creates one ACL per JVM and can outlast its health check on a slow workstation.
if ! compose up -d --wait "${STORES[@]}"; then
  for _ in $(seq 1 90); do
    compose exec -T kafka-provisioner test -f /tmp/provisioned && break
    sleep 10
  done
  sleep 10
  compose up -d --wait "${STORES[@]}"
fi

node "$MEMBERS_DIR/postman/token-issuer.mjs" "$ISSUER_PORT" &
PIDS+=($!)

SPRING_PROFILES_ACTIVE=local IDENTITY_JWKS_URI="$ISSUER_URL/jwks" \
  "$java" -jar "$MEMBERS_DIR/build/libs/app.jar" >"$MEMBERS_LOG" 2>&1 &
PIDS+=($!)
# The password of the broker may come from .env, which only Compose reads
rabbit_password="$(compose exec -T rabbitmq printenv RABBITMQ_DEFAULT_PASS | tr -d '\r')"
rabbit_user="admin:$rabbit_password"
# IPv4 for the broker: Docker Desktop may not forward its port on ::1
SPRING_PROFILES_ACTIVE=local SOLIDARIA_SECURITY_JWK_SET_URI="$ISSUER_URL/jwks" SPRING_RABBITMQ_HOST=127.0.0.1 \
  SPRING_RABBITMQ_PASSWORD="$rabbit_password" \
  "$java" -jar "$SERVICE_DIR/build/libs/app.jar" >"$LOG" 2>&1 &
PIDS+=($!)
for url in http://localhost:8081 "$BASE_URL"; do
  for _ in $(seq 1 120); do
    curl -fsS -o /dev/null "$url/actuator/health/readiness" 2>/dev/null && break
    sleep 2
  done
  curl -fsS -o /dev/null "$url/actuator/health/readiness"
done

token() { curl -fsS "$ISSUER_URL/token?$1"; }
teller=$(token "role=TELLER&ttl=3600")
board=$(token "role=BOARD&ttl=3600")
service=$(token "role=SERVICE&scope=solidaria.internal&ttl=3600")

sql() { compose exec -T postgres psql -U postgres -d core_savings -tAc "$1" | tr -d '\r'; }

# wait_sql <description> <query> <expected>
wait_sql() {
  for _ in $(seq 1 90); do
    [ "$(sql "$2")" = "$3" ] && return 0
    sleep 2
  done
  echo "Timed out: $1 (got '$(sql "$2")', expected '$3')"
  return 1
}

# MS-01 admits a member and publishes MemberAdmitted; MS-03 opens the account from that event.
admit_member() {
  local globals="$SERVICE_DIR/build/globals.json"
  npx --yes newman@6 run "$MEMBERS_DIR/postman/member-management-lifecycle.postman_collection.json" \
    -e "$MEMBERS_DIR/postman/environments/local.postman_environment.json" \
    --env-var "issuerUrl=$ISSUER_URL" --env-var "tellerToken=$teller" --env-var "tellerAccessToken=$teller" \
    --env-var "boardToken=$board" --env-var "secondBoardToken=$(token role=BOARD)" \
    --env-var "complianceToken=$(token "role=BOARD&fn=COMPLIANCE")" \
    --folder Registration --folder Admission --export-globals "$globals" --silent >&2
  node -e 'const g=require("./"+process.argv[1]); console.log(g.values.find((v) => v.key === "loadMemberId").value)' "$globals"
}

account_of() {
  wait_sql "MemberAdmitted of $1 opens an account" \
    "SELECT count(*) FROM savings_accounts WHERE member_id = '$1'" 1 >&2
  sql "SELECT account_id FROM savings_accounts WHERE member_id = '$1'"
}

member=$(admit_member)
account=$(account_of "$member")
other_member=$(admit_member)
other_account=$(account_of "$other_member")
wait_sql "eligibility heartbeat of MS-01 reaches MS-03" \
  "SELECT count(*) > 0 FROM eligibility_heartbeat WHERE last_heartbeat_at > now() - interval '5 minutes'" t
echo "Accounts opened from the events of MS-01: $account $other_account"
member_token=$(token "role=MEMBER&mid=$member&ttl=3600")

k6_run() {
  MSYS_NO_PATHCONV=1 docker run --rm --user "$(id -u):$(id -g)" \
    --add-host=host.docker.internal:host-gateway -v "$PWD:/w" -w /w grafana/k6:1.0.0 run "$@"
}

if [ "$MODE" = load ]; then
  mkdir -p k6-report
  # Writes of one account are serialized: the writes go to several accounts, as the members do.
  # The queried account takes none, so the size of its statement does not depend on the load.
  accounts="$other_account"
  # 30 accounts: at 150 writes/s, 5 per second for each member
  for _ in $(seq 1 "${LOAD_EXTRA_MEMBERS:-29}"); do
    accounts="$accounts,$(account_of "$(admit_member)")"
  done
  load_env=(-e GRPC_ADDR=host.docker.internal:9090 -e PLAINTEXT=true -e BASE_URL=http://host.docker.internal:8083
    -e GRAPHQL_PATH=/graphql -e ACCOUNT_ID="$account" -e ACCOUNT_IDS="$accounts" -e TOKEN="$member_token"
    -e SERVICE_TOKEN="$service"
    -e PERIOD_START="$(date -u +%Y-%m-01)" -e PERIOD_END="$(date -u +%Y-%m-%d)"
    # Every script run funds the account again: small enough to stay under the RESU threshold
    -e OPENING_CREDIT_CENTS=100000)
  echo "Warm-up of the JVM, not measured"
  k6_run "${load_env[@]}" -e RATE=20 -e DURATION=30s -e P95_MS=10000 --quiet tests/load/core-savings-grpc.js
  k6_run "${load_env[@]}" -e RATE=20 -e DURATION=30s -e P95_MS=10000 --quiet tests/load/core-savings-statement.js
  # A heavy but fixed month for one member
  echo "Seeding the queried account"
  k6_run "${load_env[@]}" -e ACCOUNT_IDS="$account" -e RATE=10 -e DURATION="${STATEMENT_SEED:-10s}" -e P95_MS=10000 \
    --quiet tests/load/core-savings-grpc.js
  echo "Movements in the queried statement: $(sql "SELECT count(*) FROM savings_account_events WHERE account_id = '$account'")"
  # The full statement and the measured rate run code paths that the light warm-up does not reach
  for script in core-savings-grpc core-savings-statement; do
    k6_run "${load_env[@]}" -e RATE="${RATE:-150}" -e DURATION=20s -e P95_MS=10000 --quiet "tests/load/$script.js"
  done
  status=0
  for script in core-savings-grpc core-savings-statement; do
    k6_run "${load_env[@]}" -e RATE="${RATE:-150}" -e DURATION="${DURATION:-60s}" \
      --summary-export "k6-report/$script.json" "tests/load/$script.js" || status=1
  done
  exit "$status"
fi

echo "--- gRPC API"
k6_run -e GRPC_ADDR=host.docker.internal:9090 -e ACCOUNT_ID="$account" -e TOKEN="$member_token" \
  -e SERVICE_TOKEN="$service" "$SERVICE_DIR/postman/grpc-functional.js"

collection() {
  local report=$1
  shift
  # POSTMAN_COLLECTION=<uid> runs the copy of the workspace with the Postman CLI instead of the file
  local runner=(npx --yes newman@6 run "$SERVICE_DIR/postman/core-savings.postman_collection.json")
  [ -z "${POSTMAN_COLLECTION:-}" ] || runner=(postman collection run "$POSTMAN_COLLECTION")
  "${runner[@]}" \
    -e"$SERVICE_DIR/postman/core-savings.local.postman_environment.json" \
    --env-var "memberAccessToken=$member_token" --env-var "tellerAccessToken=$teller" \
    --env-var "boardAccessToken=$board" --env-var "memberAccountId=$account" \
    --env-var "otherAccountId=$other_account" --env-var "periodStart=$(date -u +%Y-%m-01)" \
    --env-var "periodEnd=$(date -u +%Y-%m-%d)" \
    --reporters cli,junit --reporter-junit-export "$REPORTS/$report.xml" "$@"
}

echo "--- GraphQL and health"
collection graphql

echo "--- Events and commands of other services"
uuid() { node -e 'console.log(require("node:crypto").randomUUID())'; }
balance() { sql "SELECT balance_cents FROM savings_accounts WHERE account_id = '$account'"; }

# produce <topic> <type> <data json>
produce() {
  printf '{"specversion":"1.0","id":"%s","source":"/services/test","type":"%s","time":"%s","datacontenttype":"application/json","data":%s}\n' \
    "$(uuid)" "$2" "$(date -u +%Y-%m-%dT%H:%M:%SZ)" "$3" |
    compose exec -T kafka-provisioner bash -c '
      printf "security.protocol=SASL_PLAINTEXT\nsasl.mechanism=SCRAM-SHA-512\nsasl.jaas.config=org.apache.kafka.common.security.scram.ScramLoginModule required username=\"admin\" password=\"%s\";\n" "$KAFKA_ADMIN_PASSWORD" > /tmp/admin.properties
      /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server kafka:9092 --producer.config /tmp/admin.properties --topic '"$1"
}

# publish_command <json>: InterestCreditCommand of MS-04 on the jobs exchange
publish_command() {
  node -e 'console.log(JSON.stringify({properties:{delivery_mode:2,content_type:"application/json"},routing_key:"core-savings-service.interest-credit",payload:process.argv[1],payload_encoding:"string"}))' "$1" |
    curl -fsS -u "$rabbit_user" -H 'content-type: application/json' \
      --data-binary @- http://localhost:15672/api/exchanges/solidaria/solidaria.jobs/publish | grep -q '"routed":true'
}

before=$(balance)
command_id=$(uuid)
interest=$(printf '{"commandId":"%s","accountRef":"%s","amountMinorUnits":125,"currencyCode":"USD","idempotencyKey":"%s","requestedAt":"%s"}' \
  "$command_id" "$account" "$command_id" "$(date -u +%Y-%m-%dT%H:%M:%SZ)")
publish_command "$interest"
publish_command "$interest"
wait_sql "interest command credits the account" \
  "SELECT balance_cents FROM savings_accounts WHERE account_id = '$account'" "$((before + 125))"
sleep 3
[ "$(balance)" = "$((before + 125))" ] || { echo "The repeated interest command credited twice"; exit 1; }
echo "OK interest credit (RabbitMQ), applied once"

publish_command '{"commandId":"broken"}'
dead_letters() {
  curl -fsS -u "$rabbit_user" \
    http://localhost:15672/api/queues/solidaria/core-savings-service.interest-credit.dlq |
    node -pe 'JSON.parse(require("fs").readFileSync(0,"utf8")).messages ?? 0'
}
for _ in $(seq 1 30); do [ "$(dead_letters)" -ge 1 ] && break; sleep 2; done
[ "$(dead_letters)" -ge 1 ] || { echo "The invalid command did not reach the dead-letter queue"; exit 1; }
echo "OK invalid command parked in the dead-letter queue"

loan=$(uuid)
k6_run -e GRPC_ADDR=host.docker.internal:9090 -e ACCOUNT_ID="$account" -e TOKEN="$member_token" \
  -e SERVICE_TOKEN="$service" -e LOAN_ID="$loan" --quiet "$SERVICE_DIR/postman/collateral-hold.js"
produce loan-origination.events ec.solidariaplus.loans.LoanClosed.v1 \
  "{\"loanId\":\"$loan\",\"memberId\":\"$member\",\"closedAt\":\"$(date -u +%Y-%m-%dT%H:%M:%SZ)\"}"
wait_sql "LoanClosed releases the collateral hold" \
  "SELECT status FROM account_holds WHERE hold_id = '$loan'" RELEASED
echo "OK LoanClosed released the collateral hold"

wait_sql "the outbox publishes every event" "SELECT count(*) FROM outbox_events WHERE status <> 'PUBLISHED'" 0
echo "OK outbox drained: $(sql "SELECT string_agg(event_type || '=' || n, ' ') FROM (SELECT event_type, count(*) n FROM outbox_events GROUP BY 1 ORDER BY 1) t")"

# MS-01 suspends nobody here: the event is produced with its contract shape to check the fail-closed replica.
produce member-management.events ec.solidariaplus.membership.EligibilityChanged.v1 \
  "{\"memberId\":\"$member\",\"version\":1000,\"canTransact\":false,\"effectiveAt\":\"$(date -u +%Y-%m-%dT%H:%M:%SZ)\"}"
wait_sql "EligibilityChanged blocks the member" \
  "SELECT can_transact FROM member_eligibility_replica WHERE member_id = '$member'" f
k6_run -e GRPC_ADDR=host.docker.internal:9090 -e ACCOUNT_ID="$account" -e TOKEN="$member_token" \
  -e SERVICE_TOKEN="$service" -e EXPECT_DENIED=true --quiet "$SERVICE_DIR/postman/collateral-hold.js"
echo "OK ineligible member cannot debit"

subject=$(node -pe 'JSON.parse(Buffer.from(process.argv[1].split(".")[1],"base64url")).sub' "$member_token")
sid=$(node -pe 'JSON.parse(Buffer.from(process.argv[1].split(".")[1],"base64url")).sid' "$member_token")
produce identity-access.events ec.solidariaplus.identity.SessionRevoked.v1 \
  "{\"subject\":\"$subject\",\"sessionId\":\"$sid\",\"scope\":\"SESSION\",\"revokedAt\":\"$(date -u +%Y-%m-%dT%H:%M:%SZ)\"}"
status_of_member() {
  curl -s -o /dev/null -w '%{http_code}' -H "Authorization: Bearer $member_token" \
    -H 'content-type: application/json' -d '{"query":"{ __typename }"}' "$BASE_URL/graphql"
}
for _ in $(seq 1 30); do [ "$(status_of_member)" = 401 ] && break; sleep 2; done
[ "$(status_of_member)" = 401 ] || { echo "The revoked session is still accepted"; exit 1; }
echo "OK SessionRevoked rejects the token"
echo "All functional and integration checks passed"
