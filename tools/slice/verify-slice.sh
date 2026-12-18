#!/usr/bin/env bash
# Usage: tools/slice/verify-slice.sh [HEAD-ref]
# Fails if the release branch differs from its qa commit outside the adaptable files.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

REF="${1:-HEAD}"
read -r SHA SLICE < .release/SOURCE
CONF=".release/slices.conf"
conf() { git show "$SHA:$CONF"; }

paths() {
  conf | awk -v s="$1" '
    /^\[/ { cur = substr($0, 2, length($0) - 2); next }
    cur == s && NF && $0 !~ /^#/ { print }'
}
resolve() {
  local line
  paths "$1" | while read -r line; do
    if [[ "$line" == @* ]]; then resolve "${line#@}"; else echo "$line"; fi
  done
}

# The source must be a commit that qa contains (QA_REF can be overridden for tests).
QA_REF="${QA_REF:-origin/qa}"
git merge-base --is-ancestor "$SHA" "$QA_REF" || { echo "FAIL $SHA is not in $QA_REF"; exit 1; }

ADAPT=$(conf | awk '/^\[adaptable\]/{a=1;next} /^\[/{a=0} a&&NF&&$0!~/^#/{print}')
SLICEPATHS=$(resolve "$SLICE" | sort -u)
is_adaptable() { grep -qxF -- "$1" <<<"$ADAPT"; }
in_slice() {
  local p
  while read -r p; do [[ "$1" == "$p" || "$1" == "$p"/* ]] && return 0; done <<<"$SLICEPATHS"
  return 1
}

fail=0
while IFS=$'\t' read -r status file; do
  is_adaptable "$file" && continue
  case "$status" in
    A) echo "FAIL not in qa commit: $file"; fail=1 ;;
    M) echo "FAIL differs from qa commit: $file"; fail=1 ;;
    D) if in_slice "$file"; then echo "FAIL missing from slice: $file"; fail=1; fi ;;
  esac
done < <(git diff --name-status --no-renames "$SHA" "$REF")

[ "$fail" -eq 0 ] && echo "OK slice $SLICE matches $SHA" || exit 1
