#!/bin/bash
# Creates the Kafka topics, SCRAM users and ACLs declared in infra/messaging/kafka.
# The same script runs on localhost (kafka-provisioner in compose.yaml) and on the broker
# instance of A1 (broker-start.sh), so both environments get the same definitions (KAN-26, KAN-31).
# Idempotent: existing topics are kept (their retention is re-applied), user passwords are
# re-set and ACLs are added only when missing. It never deletes a topic, user or ACL.
#
# Environment:
#   KAFKA_BOOTSTRAP          host:port of a SCRAM listener (required)
#   KAFKA_ADMIN_PASSWORD     password of the super user "admin" (required)
#   KAFKA_CLIENT_PROTOCOL    SASL_PLAINTEXT or SASL_SSL; default SASL_PLAINTEXT
#   KAFKA_TRUSTSTORE_FILE    PEM file of the environment CA, required with SASL_SSL
#   KAFKA_PASSWORD_SOURCE    "env": every user gets KAFKA_SERVICE_PASSWORD (localhost only);
#                            "dir": the password of user <u> is the content of $KAFKA_PASSWORD_DIR/<u>
#   DEFINITIONS_DIR          directory with topics.conf, users.conf and acls.conf
#   KAFKA_NONPROD_ACLS       "true" also applies acls.nonprod.conf (localhost and QA); default false
set -euo pipefail

: "${KAFKA_BOOTSTRAP:?KAFKA_BOOTSTRAP is required}"
: "${KAFKA_ADMIN_PASSWORD:?KAFKA_ADMIN_PASSWORD is required}"
PROTOCOL="${KAFKA_CLIENT_PROTOCOL:-SASL_PLAINTEXT}"
SOURCE="${KAFKA_PASSWORD_SOURCE:-env}"
DEFS="${DEFINITIONS_DIR:-/opt/solidaria/messaging/kafka}"
BIN="${KAFKA_HOME:-/opt/kafka}/bin"
ADMIN_CONFIG="$(mktemp)"
trap 'rm -f "$ADMIN_CONFIG"' EXIT

cat > "$ADMIN_CONFIG" <<EOF
security.protocol=${PROTOCOL}
sasl.mechanism=SCRAM-SHA-512
sasl.jaas.config=org.apache.kafka.common.security.scram.ScramLoginModule required username="admin" password="${KAFKA_ADMIN_PASSWORD}";
EOF
if [ "$PROTOCOL" = "SASL_SSL" ]; then
  : "${KAFKA_TRUSTSTORE_FILE:?KAFKA_TRUSTSTORE_FILE is required with SASL_SSL}"
  printf 'ssl.truststore.type=PEM\nssl.truststore.location=%s\n' "$KAFKA_TRUSTSTORE_FILE" >> "$ADMIN_CONFIG"
fi

records() { grep -Ev '^[[:space:]]*(#|$)' "$1"; }

password_of() {
  case "$SOURCE" in
    env) printf '%s' "${KAFKA_SERVICE_PASSWORD:?KAFKA_SERVICE_PASSWORD is required}" ;;
    dir) cat "${KAFKA_PASSWORD_DIR:?KAFKA_PASSWORD_DIR is required}/$1" ;;
    *) echo "Unknown KAFKA_PASSWORD_SOURCE: $SOURCE" >&2; return 1 ;;
  esac
}

echo "Waiting for Kafka at ${KAFKA_BOOTSTRAP}"
for _ in $(seq 1 60); do
  if "$BIN/kafka-topics.sh" --bootstrap-server "$KAFKA_BOOTSTRAP" --command-config "$ADMIN_CONFIG" --list >/dev/null 2>&1; then
    break
  fi
  sleep 2
done

existing="$("$BIN/kafka-topics.sh" --bootstrap-server "$KAFKA_BOOTSTRAP" --command-config "$ADMIN_CONFIG" --list)"
while read -r topic partitions retention; do
  if grep -qxF "$topic" <<< "$existing"; then
    "$BIN/kafka-configs.sh" --bootstrap-server "$KAFKA_BOOTSTRAP" --command-config "$ADMIN_CONFIG" \
      --alter --entity-type topics --entity-name "$topic" --add-config "retention.ms=${retention}" >/dev/null
  else
    "$BIN/kafka-topics.sh" --bootstrap-server "$KAFKA_BOOTSTRAP" --command-config "$ADMIN_CONFIG" \
      --create --if-not-exists --topic "$topic" --partitions "$partitions" --replication-factor 1 \
      --config "retention.ms=${retention}" >/dev/null
  fi
  echo "topic   ${topic}"
done < <(records "$DEFS/topics.conf")

while read -r user; do
  password="$(password_of "$user")"
  "$BIN/kafka-configs.sh" --bootstrap-server "$KAFKA_BOOTSTRAP" --command-config "$ADMIN_CONFIG" \
    --alter --entity-type users --entity-name "$user" \
    --add-config "SCRAM-SHA-512=[iterations=8192,password=${password}]" >/dev/null
  echo "user    ${user}"
done < <(records "$DEFS/users.conf")

# One JVM per line takes many minutes: lines that share user, resource type, pattern and operations go in one call,
# which adds every operation to every name.
group_acls() {
  records "$1" | awk '
    { key = $1 " " $3 " " $5 " " $4; ops[key] = ops[key] (ops[key] ? "," : "") $2 }
    END {
      for (key in ops) {
        split(key, part, " "); group = part[1] " " part[2] " " part[3] " " ops[key]
        names[group] = names[group] (names[group] ? "," : "") part[4]
      }
      for (group in names) print group, names[group]
    }' | sort
}

apply_acls() {
  while read -r user type pattern operations names; do
    args=()
    IFS=, read -ra list <<< "$operations"
    for operation in "${list[@]}"; do args+=(--operation "$operation"); done
    IFS=, read -ra list <<< "$names"
    for name in "${list[@]}"; do
      case "$type" in
        topic) args+=(--topic "$name") ;;
        group) args+=(--group "$name") ;;
        cluster) args+=(--cluster) ;;
        *) echo "Unknown resource type '$type' in $1" >&2; exit 1 ;;
      esac
    done
    "$BIN/kafka-acls.sh" --bootstrap-server "$KAFKA_BOOTSTRAP" --command-config "$ADMIN_CONFIG" \
      --add --allow-principal "User:${user}" "${args[@]}" --resource-pattern-type "$pattern" >/dev/null
    echo "acl     ${user} ${operations} ${type}:${names} (${pattern})"
  done < <(group_acls "$1")
}

apply_acls "$DEFS/acls.conf"
if [ "${KAFKA_NONPROD_ACLS:-false}" = "true" ]; then
  apply_acls "$DEFS/acls.nonprod.conf"
fi

echo "Kafka provisioning complete"
