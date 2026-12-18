#!/usr/bin/env bash
# Creates the S3 buckets of slot A1 that do not exist yet and prints the name of the client releases
# bucket. Terraform only configures them: Learner Lab denies the refresh of aws_s3_bucket
# (infra/terraform/modules/s3-bucket), so without this the first apply of a new account fails with
# NoSuchBucket. A new bucket is already private and encrypted by default.
# The releases bucket keeps the Android APKs and the Windows installers; its name predates desktop.
#   .github/scripts/releases-bucket.sh <qa|prod> <region> <account-id>
set -euo pipefail
ensure_bucket() {
  if ! aws s3api head-bucket --bucket "$1" --region "$2" >/dev/null 2>&1; then
    location=()
    # us-east-1 is the default location and is refused as an explicit constraint.
    [ "$2" = "us-east-1" ] || location=(--create-bucket-configuration "LocationConstraint=$2")
    aws s3api create-bucket --bucket "$1" --region "$2" "${location[@]}" >/dev/null
    echo "Created bucket $1" >&2
  fi
}

for purpose in broker certificates restricted-lists mobile-releases; do
  ensure_bucket "solidaria-$1-a1-$purpose-$3" "$2"
done
echo "solidaria-$1-a1-mobile-releases-$3"
