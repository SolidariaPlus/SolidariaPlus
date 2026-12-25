#!/bin/bash
# Points the HTTP API of one QA slot at the ALB of its Ingress (second pass of infra apply), unless
# it is already wired. The ALB exists only after the first deployment of the slot.
#
#   .github/scripts/wire-entry.sh <A1..A5>
set -euo pipefail
SLOT="$1"
SLOT_LOWER="$(printf '%s' "$SLOT" | tr '[:upper:]' '[:lower:]')"
cluster="solidaria-qa-$SLOT_LOWER"
endpoint=$(aws ssm get-parameter --name "/solidaria/qa/$SLOT_LOWER/platform/http-api-endpoint" --query Parameter.Value --output text)
api_id=${endpoint#https://}; api_id=${api_id%%.*}

alb=""
for _ in $(seq 1 40); do
  alb=$(aws resourcegroupstaggingapi get-resources --resource-type-filters elasticloadbalancing:loadbalancer \
    --tag-filters "Key=elbv2.k8s.aws/cluster,Values=$cluster" \
    --query 'ResourceTagMappingList[0].ResourceARN' --output text)
  [ -n "$alb" ] && [ "$alb" != "None" ] && break
  echo "Waiting for the ALB of the Ingress"; sleep 15
done
{ [ -n "$alb" ] && [ "$alb" != "None" ]; } || { echo "::error::The ALB of the Ingress was not created"; exit 1; }
listener=$(aws elbv2 describe-listeners --load-balancer-arn "$alb" --output json \
  | jq -r '.Listeners[] | select(.Port == 80) | .ListenerArn')
wired=$(aws apigatewayv2 get-integrations --api-id "$api_id" --output json \
  | jq -r --arg l "$listener" 'first(.Items[].IntegrationUri | select(. == $l)) // ""')
routes=$(aws apigatewayv2 get-routes --api-id "$api_id" --query 'length(Items)' --output text)
echo "ALB listener: $listener"; echo "Wired to: ${wired:-nothing} ($routes routes)"
if [ "$wired" = "$listener" ] && [ "$routes" -ge 1 ]; then
  echo "The HTTP API already points to this ALB"
else
  .github/scripts/tf.sh qa "$SLOT" infra apply -var session=on
fi
