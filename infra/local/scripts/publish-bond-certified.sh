#!/bin/sh
# Stands for MS-02, which is not implemented yet: publishes BondCertified so that the Board can admit
# a candidate registered in MS-01 on localhost. With the local profile MS-01 does this by itself
# (BondCertificationSimulator); this script is the manual fallback.
#
#   sh infra/local/scripts/publish-bond-certified.sh <memberId> [bondType]
set -eu
member_id="${1:?usage: publish-bond-certified.sh <memberId> [bondType]}"
bond_type="${2:-FAMILY_GROUP}"
event_id="$(cat /proc/sys/kernel/random/uuid 2>/dev/null || uuidgen)"
kyc_file_id="$(cat /proc/sys/kernel/random/uuid 2>/dev/null || uuidgen)"
now="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
event="$(printf '{"specversion":"1.0","id":"%s","source":"/services/smart-kyc-onboarding-service","type":"ec.solidariaplus.membership.BondCertified.v1","subject":"%s","time":"%s","datacontenttype":"application/json","data":{"memberId":"%s","kycFileId":"%s","bondType":"%s","decidedAt":"%s"}}' \
  "$event_id" "$member_id" "$now" "$member_id" "$kyc_file_id" "$bond_type" "$now")"

printf '%s\n' "$event" | MSYS_NO_PATHCONV=1 docker compose exec -T kafka-provisioner bash -c '
  printf "security.protocol=SASL_PLAINTEXT\nsasl.mechanism=SCRAM-SHA-512\nsasl.jaas.config=org.apache.kafka.common.security.scram.ScramLoginModule required username=\"admin\" password=\"%s\";\n" "$KAFKA_ADMIN_PASSWORD" > /tmp/admin.properties
  /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server kafka:9092 --producer.config /tmp/admin.properties --topic smart-kyc-onboarding.events'
echo "BondCertified published for member $member_id"
