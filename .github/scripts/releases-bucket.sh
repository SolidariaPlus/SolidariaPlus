#!/usr/bin/env bash
# Prints the name of the mobile releases bucket of an environment (slot A1), creating it first when
# it does not exist. Terraform only configures it: Learner Lab denies the refresh of aws_s3_bucket
# (infra/terraform/modules/s3-bucket). A new bucket is already private and encrypted by default.
#
#   .github/scripts/releases-bucket.sh <qa|prod> <region> <account-id>
set -euo pipefail

bucket="solidaria-$1-a1-mobile-releases-$3"
if ! aws s3api head-bucket --bucket "$bucket" >/dev/null 2>&1; then
  location=()
  # us-east-1 is the default location and is refused as an explicit constraint.
  [ "$2" = "us-east-1" ] || location=(--create-bucket-configuration "LocationConstraint=$2")
  aws s3api create-bucket --bucket "$bucket" --region "$2" "${location[@]}" >/dev/null
  echo "Created bucket $bucket" >&2
fi
echo "$bucket"
