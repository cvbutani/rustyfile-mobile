#!/usr/bin/env bash
# Bumps VERSION_NAME / VERSION_CODE in version.properties and creates the release tag.
# Intended to run in the bump-v1 GitHub Actions workflow on a clean checkout of main.
set -euo pipefail

BUMP="${BUMP:-build}"
VERSION_FILE="${VERSION_FILE:-version.properties}"

case "$BUMP" in
  build|patch|minor|major) ;;
  *)
    echo "::error::Invalid bump type '$BUMP' (expected build, patch, minor or major)"
    exit 1
    ;;
esac

if [[ ! -f "$VERSION_FILE" ]]; then
  echo "::error::$VERSION_FILE not found"
  exit 1
fi

read_prop() {
  local key="$1"
  local value
  value="$(sed -n "s/^${key}=//p" "$VERSION_FILE" | tr -d '\r' | tail -n 1 | xargs)"
  if [[ -z "$value" ]]; then
    echo "::error::$key is missing from $VERSION_FILE"
    exit 1
  fi
  printf '%s' "$value"
}

VERSION_NAME="$(read_prop VERSION_NAME)"
VERSION_CODE="$(read_prop VERSION_CODE)"

if [[ ! "$VERSION_NAME" =~ ^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$ ]]; then
  echo "::error::VERSION_NAME '$VERSION_NAME' is not MAJOR.MINOR.PATCH"
  exit 1
fi

if [[ ! "$VERSION_CODE" =~ ^[1-9][0-9]*$ ]]; then
  echo "::error::VERSION_CODE '$VERSION_CODE' is not a positive integer"
  exit 1
fi

IFS='.' read -r MAJOR MINOR PATCH <<< "$VERSION_NAME"

case "$BUMP" in
  build)
    ;;
  patch)
    PATCH=$((PATCH + 1))
    ;;
  minor)
    MINOR=$((MINOR + 1))
    PATCH=0
    ;;
  major)
    MAJOR=$((MAJOR + 1))
    MINOR=0
    PATCH=0
    ;;
esac

NEW_NAME="${MAJOR}.${MINOR}.${PATCH}"
NEW_CODE=$((VERSION_CODE + 1))
TAG="v${NEW_NAME}-${NEW_CODE}"

if git rev-parse -q --verify "refs/tags/$TAG" > /dev/null; then
  echo "::error::Tag $TAG already exists"
  exit 1
fi

tmp_file="$(mktemp)"
trap 'rm -f "$tmp_file"' EXIT

while IFS= read -r line || [[ -n "$line" ]]; do
  case "$line" in
    VERSION_NAME=*) printf 'VERSION_NAME=%s\n' "$NEW_NAME" ;;
    VERSION_CODE=*) printf 'VERSION_CODE=%s\n' "$NEW_CODE" ;;
    *) printf '%s\n' "$line" ;;
  esac
done < "$VERSION_FILE" > "$tmp_file"

mv "$tmp_file" "$VERSION_FILE"
trap - EXIT

git config user.name "github-actions[bot]"
git config user.email "41898282+github-actions[bot]@users.noreply.github.com"

git add "$VERSION_FILE"
if git diff --cached --quiet; then
  echo "::error::Bumping $BUMP did not change $VERSION_FILE"
  exit 1
fi

git commit -m "chore(release): ${TAG}"
git tag -a "$TAG" -m "Release ${TAG}"

{
  echo "tag=${TAG}"
  echo "version_name=${NEW_NAME}"
  echo "version_code=${NEW_CODE}"
} >> "${GITHUB_OUTPUT:?GITHUB_OUTPUT is required}"

echo "Bumped version: ${VERSION_NAME} (${VERSION_CODE}) -> ${NEW_NAME} (${NEW_CODE}); tag ${TAG}"
