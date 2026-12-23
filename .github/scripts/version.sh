#!/usr/bin/env bash
# Semantic version of one component from its Conventional Commits.
#
#   .github/scripts/version.sh [--push] <component> <path>...
#
# Prints <major>.<minor>.<patch> for HEAD. The released versions are the git tags
# <component>-v<version>: the first one is 1.0.0; later a breaking change ("type!:" or a
# "BREAKING CHANGE:" footer) in the paths raises the major, "feat" the minor and anything else the
# patch. A commit that is already tagged keeps its version, so a re-run releases the same one.
# --push also creates and pushes the tag. Needs the full history and tags (fetch-depth: 0).
set -euo pipefail

push=false
if [ "${1:-}" = "--push" ]; then push=true; shift; fi
[ "$#" -ge 2 ] || { echo "Usage: version.sh [--push] <component> <path>..." >&2; exit 2; }
component="$1"; shift
prefix="${component}-v"

tagged=$(git tag --points-at HEAD --list "${prefix}[0-9]*" --sort=-v:refname | sed -n 1p)
if [ -n "$tagged" ]; then
  # A runner can keep a tag that an earlier attempt failed to push; pushing it again is harmless.
  if [ "$push" = true ]; then git push --quiet origin "refs/tags/$tagged"; fi
  echo "${tagged#"$prefix"}"
  exit 0
fi

last=$(git tag --list "${prefix}[0-9]*" --sort=-v:refname | sed -n 1p)
if [ -z "$last" ]; then
  version=1.0.0
else
  IFS=. read -r major minor patch <<<"${last#"$prefix"}"
  subjects=$(git log --no-merges --format=%s "$last..HEAD" -- "$@")
  messages=$(git log --no-merges --format=%B "$last..HEAD" -- "$@")
  if grep -Eq '^[a-z]+(\([^)]*\))?!:' <<<"$subjects" || grep -Eq '^BREAKING[ -]CHANGE:' <<<"$messages"; then
    version="$((major + 1)).0.0"
  elif grep -Eq '^feat(\([^)]*\))?:' <<<"$subjects"; then
    version="${major}.$((minor + 1)).0"
  else
    version="${major}.${minor}.$((patch + 1))"
  fi
fi

if [ "$push" = true ]; then
  git tag "${prefix}${version}"
  git push --quiet origin "refs/tags/${prefix}${version}"
fi
echo "$version"
