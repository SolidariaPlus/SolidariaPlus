#!/usr/bin/env bash
# ./gradlew, tried again only when a repository refuses a download: Maven Central answers 429 to the
# shared runner addresses now and then. A failed test or check is never repeated.
#
#   bash .github/scripts/gradle.sh <tasks and options>
set -uo pipefail
log=$(mktemp)
trap 'rm -f "$log"' EXIT

for attempt in 1 2 3; do
  ./gradlew "$@" 2>&1 | tee "$log" && exit 0
  grep -Eq 'Received status code (429|5[0-9]{2}) from server' "$log" || exit 1
  [ "$attempt" -lt 3 ] || break
  echo "::warning::A repository refused a download, attempt $((attempt + 1)) of 3 in $((attempt * 60)) s"
  sleep $((attempt * 60))
done
exit 1
