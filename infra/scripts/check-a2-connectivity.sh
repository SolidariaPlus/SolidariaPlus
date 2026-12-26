#!/usr/bin/env bash
# From a pod of A2: the broker of A1 (Kafka, RabbitMQ) and the signing keys of MS-17 must answer.
#
#   bash infra/scripts/check-a2-connectivity.sh <qa|prod>     # KUBECONFIG of the A2 cluster
set -euo pipefail

ENVIRONMENT="$1"
parameter() {
  aws ssm get-parameter --name "/solidaria/$ENVIRONMENT/core-savings-service/$1" --query Parameter.Value --output text
}
kafka=$(parameter kafka/bootstrap-servers)
amqps=$(parameter rabbitmq/endpoint)
amqps=${amqps#amqps://}
amqps=${amqps%%/*}
origin=$(parameter identity/origin)

kubectl -n default delete pod a2-connectivity --ignore-not-found >/dev/null
result=$(kubectl -n default run a2-connectivity --rm -i --quiet --restart=Never --pod-running-timeout=3m \
  --image=public.ecr.aws/docker/library/busybox:1.37 --command -- sh -c '
    failed=0
    check() { name=$1; shift; if "$@" >/dev/null 2>&1; then echo "OK   $name"; else echo "FAIL $name"; failed=1; fi; }
    check "Kafka $0:$1" nc -w 5 -z "$0" "$1"
    check "RabbitMQ $2:$3" nc -w 5 -z "$2" "$3"
    check "MS-17 JWKS $4" wget -q -T 10 -O /dev/null "$4/auth/oauth2/jwks"
    exit $failed
  ' "${kafka%:*}" "${kafka##*:}" "${amqps%:*}" "${amqps##*:}" "$origin") || true
echo "$result"
# The three lines decide, whatever exit code kubectl passes on
[ "$(grep -c '^OK ' <<<"$result")" = 3 ] || { echo "::error::A2 does not reach A1: check the broker allow-list, the CA and the A1 session"; exit 1; }
