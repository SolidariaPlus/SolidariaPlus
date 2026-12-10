#!/usr/bin/env bash
# Read-only check of the A1 infrastructure of one environment (KAN-91). Run it with the AWS
# credentials of that environment: tools/verify-infra.sh <qa|prod> [--session on|off]
# Expected sizes come from infra/terraform/envs/<env>/a1/terraform.tfvars. Exit code 1 if a check fails.
set -u
export MSYS_NO_PATHCONV=1

ENV_NAME="${1:-}"
case "$ENV_NAME" in qa | prod) ;; *)
  echo "usage: $0 <qa|prod> [--session on|off]" >&2
  exit 2
  ;;
esac
SESSION=auto
[ "${2:-}" = "--session" ] && SESSION="${3:-auto}"

cd "$(dirname "${BASH_SOURCE[0]}")/.." || exit 2
TFVARS="infra/terraform/envs/$ENV_NAME/a1/terraform.tfvars"
NAME="solidaria-$ENV_NAME-a1"
PY=$(command -v python3 || command -v python)
REGION=$("$PY" .github/scripts/accounts.py region "$ENV_NAME")
EXPECTED_ACCOUNT=$("$PY" .github/scripts/accounts.py account-id "$ENV_NAME" A1)

fails=0
ok() { echo "OK    $1"; }
bad() {
  echo "FAIL  $1"
  fails=$((fails + 1))
}
skip() { echo "SKIP  $1"; }
aws_() { aws --region "$REGION" --output text "$@" 2>/dev/null; }
var() { awk -F= -v k="$1" '$1 ~ "^"k"[ ]*$" {gsub(/[ "]/, "", $2); print $2}' "$TFVARS"; }
expect() { # expect <label> <actual> <wanted>
  if [ "$2" = "$3" ]; then ok "$1 = $2"; else bad "$1: found '$2', expected '$3'"; fi
}

NAT=$(var nat_gateway_count)
READERS=$(var aurora_reader_count)
REPLICAS=$(var valkey_replicas)
NODES=$(var node_desired_size)
SERVICES=$(awk -F'[][]' '/^services/ {gsub(/[",]/, " ", $2); print $2}' "$TFVARS")

echo "== $ENV_NAME ($NAME, $REGION)"

# Account
ACCOUNT=$(aws sts get-caller-identity --query Account --output text 2>/dev/null)
if [ -z "$ACCOUNT" ]; then
  bad "AWS credentials: no valid session (is the Learner Lab on and the profile current?)"
  echo "$fails check(s) failed"
  exit 1
fi
if [ "$ACCOUNT" != "$EXPECTED_ACCOUNT" ]; then
  bad "account $ACCOUNT is not the $ENV_NAME account $EXPECTED_ACCOUNT of infra/accounts.yml (check AWS_PROFILE)"
  echo "$fails check(s) failed"
  exit 1
fi
ok "account = $ACCOUNT"
if aws --region "$REGION" ec2 describe-vpcs --max-items 1 2>&1 | grep -qE 'AccessDenied|UnauthorizedOperation|ExpiredToken'; then
  bad "AWS denies the calls: the Learner Lab session is not active or the credentials are old"
  echo "$fails check(s) failed"
  exit 1
fi

# Session
if [ "$SESSION" = auto ]; then
  SESSION=$(aws_ ssm get-parameter --name "/solidaria/$ENV_NAME/a1/session/state" --query Parameter.Value)
  [ -n "$SESSION" ] || SESSION=off
fi
echo "session: $SESSION"

# Network
VPC=$(aws_ ec2 describe-vpcs --filters "Name=tag:Name,Values=$NAME" --query 'Vpcs[0].VpcId')
if [ -z "$VPC" ] || [ "$VPC" = None ]; then
  bad "VPC $NAME not found"
  echo "$fails check(s) failed"
  exit 1
fi
ok "VPC $VPC"
ZONES=$(aws_ ec2 describe-subnets --filters "Name=vpc-id,Values=$VPC" --query 'Subnets[].AvailabilityZone' | tr '\t' '\n' | sort -u | wc -l | tr -d ' ')
[ "${ZONES:-0}" -ge 2 ] && ok "subnets in $ZONES zones" || bad "subnets in $ZONES zone(s), expected 2 or more"

OPEN=$(aws_ ec2 describe-security-groups --filters "Name=vpc-id,Values=$VPC" \
  --query "SecurityGroups[?IpPermissions[?IpRanges[?CidrIp=='0.0.0.0/0']]].GroupName")
[ -z "$OPEN" ] && ok "no security group admits 0.0.0.0/0" || bad "security groups open to 0.0.0.0/0: $OPEN"

# Buckets
for bucket in "$NAME-certificates-$ACCOUNT" "$NAME-restricted-lists-$ACCOUNT" "$NAME-mobile-releases-$ACCOUNT" "$NAME-broker-$ACCOUNT"; do
  if aws s3api head-bucket --bucket "$bucket" --region "$REGION" >/dev/null 2>&1; then
    if aws s3api get-bucket-policy --bucket "$bucket" --query Policy --output text 2>/dev/null | grep -q SecureTransport; then
      ok "bucket $bucket (TLS only)"
    else
      bad "bucket $bucket has no TLS-only policy"
    fi
  else
    bad "bucket $bucket not found"
  fi
done

# Registries
for repo in $SERVICES web; do
  [ -n "$(aws_ ecr describe-repositories --repository-names "$repo" --query 'repositories[0].repositoryName')" ] &&
    ok "ECR $repo" || bad "ECR repository $repo not found"
done

# API Gateway
API=$(aws_ apigatewayv2 get-apis --query "Items[?Name=='$NAME'].ApiId | [0]")
if [ -n "$API" ] && [ "$API" != None ]; then
  ok "HTTP API $API"
  if [ "$SESSION" = on ]; then
    ROUTES=$(aws_ apigatewayv2 get-routes --api-id "$API" --query 'length(Items)')
    [ "${ROUTES:-0}" -gt 0 ] && ok "API routes: $ROUTES" || bad "API has no routes"
  fi
else
  bad "HTTP API $NAME not found"
fi

if [ "$SESSION" = on ]; then
  # NAT gateways
  FOUND=$(aws_ ec2 describe-nat-gateways --filter "Name=vpc-id,Values=$VPC" "Name=state,Values=available" --query 'length(NatGateways)')
  expect "NAT gateways" "$FOUND" "$NAT"

  # EKS
  STATUS=$(aws_ eks describe-cluster --name "$NAME" --query cluster.status)
  expect "EKS cluster" "$STATUS" ACTIVE
  GROUP=$(aws_ eks describe-nodegroup --cluster-name "$NAME" --nodegroup-name default --query 'nodegroup.[status,scalingConfig.desiredSize]')
  expect "EKS node group" "$(echo "$GROUP" | awk '{print $1}')" ACTIVE
  RUNNING=$(aws_ ec2 describe-instances --filters "Name=tag:eks:cluster-name,Values=$NAME" "Name=instance-state-name,Values=running" --query 'length(Reservations[].Instances[])')
  expect "EKS nodes running" "$RUNNING" "$NODES"

  # Aurora and Valkey
  AURORA=$(aws_ rds describe-db-clusters --db-cluster-identifier "$NAME" --query 'DBClusters[0].[Status,length(DBClusterMembers)]')
  expect "Aurora status" "$(echo "$AURORA" | awk '{print $1}')" available
  expect "Aurora instances" "$(echo "$AURORA" | awk '{print $2}')" "$((1 + ${READERS:-0}))"
  VALKEY=$(aws_ elasticache describe-replication-groups --replication-group-id "$NAME" --query 'ReplicationGroups[0].[Status,length(MemberClusters)]')
  expect "Valkey status" "$(echo "$VALKEY" | awk '{print $1}')" available
  expect "Valkey nodes" "$(echo "$VALKEY" | awk '{print $2}')" "$((1 + ${REPLICAS:-0}))"

  # Load balancer created by the Ingress
  LB=$(aws_ resourcegroupstaggingapi get-resources --resource-type-filters elasticloadbalancing:loadbalancer \
    --tag-filters "Key=elbv2.k8s.aws/cluster,Values=$NAME" --query 'ResourceTagMappingList[0].ResourceARN')
  if [ -n "$LB" ] && [ "$LB" != None ]; then
    ok "load balancer found"
    for tg in $(aws_ elbv2 describe-target-groups --load-balancer-arn "$LB" --query 'TargetGroups[].TargetGroupArn'); do
      HEALTH=$(aws_ elbv2 describe-target-health --target-group-arn "$tg" --query 'TargetHealthDescriptions[].TargetHealth.State')
      UNHEALTHY=$(echo "$HEALTH" | tr '\t' '\n' | grep -vcE '^(healthy|draining)$')
      HEALTHY=$(echo "$HEALTH" | tr '\t' '\n' | grep -c '^healthy$')
      [ "$HEALTHY" -ge 1 ] && [ "$UNHEALTHY" -eq 0 ] && ok "targets of ${tg##*/}: $HEALTHY healthy" || bad "targets of ${tg##*/}: $HEALTHY healthy, $UNHEALTHY not healthy"
    done
  else
    bad "no load balancer with the tag elbv2.k8s.aws/cluster=$NAME"
  fi

  # Instances of the platform
  for role in broker dc n8n; do
    STATE=$(aws_ ec2 describe-instances --filters "Name=tag:Name,Values=$NAME-$role" --query 'Reservations[].Instances[].State.Name | [0]')
    expect "instance $role" "${STATE:-missing}" running
  done
else
  skip "session off: NAT, EKS, Aurora, Valkey, load balancer and instances are checked only with the session on"
fi

echo
if [ "$fails" -eq 0 ]; then echo "All checks passed"; else echo "$fails check(s) failed"; fi
[ "$fails" -eq 0 ]
