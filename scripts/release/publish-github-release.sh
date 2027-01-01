#!/usr/bin/env bash
# Publishes the draft GitHub release of a version as the regular, latest release, after checking its files.
#
# Usage: publish-github-release.sh <version>
# Needs gh and jq, and GH_TOKEN and GITHUB_REPOSITORY (owner/name) in the environment.
#
# It fails, and leaves a draft as a draft, when a file is missing or does not match SHA256SUMS.
# A release that is already published is checked, but its status is not changed.
set -euo pipefail

VERSION="${1:?Usage: publish-github-release.sh <version>}"
: "${GITHUB_REPOSITORY:?GITHUB_REPOSITORY must be set}"
TAG="v$VERSION"
REPO_API="repos/$GITHUB_REPOSITORY"

fail() {
  echo "::error::$*"
  exit 1
}

# Drafts cannot be fetched by tag, so the release is found in the list.
release=$(gh api "$REPO_API/releases" | jq -c --arg tag "$TAG" '[.[] | select(.tag_name == $tag)]')
count=$(jq 'length' <<< "$release")
[ "$count" -eq 1 ] || fail "Expected one release for $TAG, but found $count. Delete superfluous drafts on GitHub."
release=$(jq -c '.[0]' <<< "$release")
release_id=$(jq -r '.id' <<< "$release")

echo "=== Checking the files of $TAG ==="
names=$(jq -r '.assets[].name' <<< "$release" | tr -d '\r')
for pattern in '\.deb' '\.rpm' '\.msi' '\.pkg' \
  "-gui-$VERSION\.jar" "-server-$VERSION\.jar" "-runner-$VERSION\.jar" \
  "-booter-$VERSION\.jar" "-recorder-$VERSION\.jar" "-rumble-cli-$VERSION\.jar" "-tankroyale-cli-$VERSION\.jar" \
  "-CSharp-$VERSION\.zip" "-Java-$VERSION\.zip" "-Python-$VERSION\.zip" "-TypeScript-$VERSION\.zip" \
  'SHA256SUMS' 'SHA256SUMS\.asc'; do
  grep -qE -- "$pattern\$" <<< "$names" || fail "Release $TAG has no file that matches '$pattern'."
done

sums_id=$(jq -r '.assets[] | select(.name == "SHA256SUMS") | .id' <<< "$release" | tr -d '\r')
listed=$(gh api -H "Accept: application/octet-stream" "$REPO_API/releases/assets/$sums_id" | tr -d '\r' | sort)
actual=$(jq -r '.assets[]
  | select(.name | test("\\.(jar|zip|deb|rpm|msi|pkg)$"))
  | "\(.digest | sub("^sha256:"; ""))  \(.name)"' <<< "$release" | tr -d '\r' | sort)
diff <(echo "$listed") <(echo "$actual") || fail "SHA256SUMS does not match the files of release $TAG."

if [ "$(jq -r '.draft' <<< "$release" | tr -d '\r')" != "true" ]; then
  echo "Release $TAG is already published. Its status is left as it is."
  exit 0
fi

echo "=== Publishing $TAG as the latest release ==="
gh api -X PATCH "$REPO_API/releases/$release_id" \
  -F draft=false -F prerelease=false -f make_latest=true > /dev/null

# GitHub can need a moment before it answers with the new release.
for _ in 1 2 3 4 5 6; do
  latest=$(gh api "$REPO_API/releases/latest" --jq '.tag_name' | tr -d '\r')
  if [ "$latest" = "$TAG" ]; then
    echo "GitHub shows $TAG as the latest release."
    exit 0
  fi
  sleep "${RETRY_SECONDS:-10}"
done
fail "Release $TAG was published, but GitHub shows $latest as the latest release."
