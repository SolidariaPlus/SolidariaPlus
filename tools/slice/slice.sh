#!/usr/bin/env bash
# Usage: tools/slice/slice.sh <qa-sha> <slice>
# Run on a release branch created from main. Copies the slice from the qa commit.
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"

SHA="${1:?qa commit}"
SLICE="${2:?slice name}"
CONF=".release/slices.conf"

# The config is read from the qa commit, not from the working tree.
conf() { git show "$SHA:$CONF"; }

# Print the paths of a slice, following @includes.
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

git cat-file -e "$SHA^{commit}"
if [ -z "$(paths "$SLICE")" ]; then echo "unknown slice: $SLICE" >&2; exit 2; fi
git diff --quiet && git diff --cached --quiet || { echo "working tree not clean" >&2; exit 2; }

resolve "$SLICE" | sort -u | while read -r p; do
  git rm -r -q --ignore-unmatch -- "$p"
  git checkout "$SHA" -- "$p"
  echo "copied $p"
done

# Adaptable files start from the qa version when missing, if their folder is in the slice.
SLICEPATHS=$(resolve "$SLICE" | sort -u)
conf | awk '/^\[adaptable\]/{a=1;next} /^\[/{a=0} a&&NF&&$0!~/^#/{print}' | while read -r f; do
  [ "$f" = ".release/SOURCE" ] && continue
  [ -e "$f" ] && continue
  git cat-file -e "$SHA:$f" 2>/dev/null || continue
  ok=0
  [[ "$f" != */* ]] && ok=1
  while read -r p; do [[ "$f" == "$p"/* ]] && ok=1; done <<<"$SLICEPATHS"
  if [ "$ok" -eq 1 ]; then git checkout "$SHA" -- "$f"; fi
done

mkdir -p .release
echo "$SHA $SLICE" > .release/SOURCE
git add .release/SOURCE
echo "slice $SLICE from $SHA ready; adapt the adaptable files, then run tools/slice/verify-slice.sh"
