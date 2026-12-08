#!/usr/bin/env bash
set -euo pipefail

TOML="gradle/libs.versions.toml"
CHANGELOG="CHANGELOG.md"

if [[ ! -f "$TOML" ]]; then
  echo "Error: $TOML not found. Run from repository root." >&2
  exit 1
fi

CURRENT_CODE=$(grep -E '^appVersionCode\s*=' "$TOML" | sed -E 's/.*"([^"]+)".*/\1/')
CURRENT_NAME=$(grep -E '^appVersionName\s*=' "$TOML" | sed -E 's/.*"([^"]+)".*/\1/')

NEW_CODE=$((CURRENT_CODE + 1))

IFS='.' read -r MAJOR MINOR PATCH <<< "$CURRENT_NAME"
PATCH=$((PATCH + 1))
NEW_NAME="${MAJOR}.${MINOR}.${PATCH}"

sed -i.bak -E "s/^appVersionCode\s*=\s*\"${CURRENT_CODE}\"/appVersionCode = \"${NEW_CODE}\"/" "$TOML"
sed -i.bak -E "s/^appVersionName\s*=\s*\"${CURRENT_NAME}\"/appVersionName = \"${NEW_NAME}\"/" "$TOML"
rm -f "${TOML}.bak"

TODAY=$(date +%Y-%m-%d)
if [[ -f "$CHANGELOG" ]]; then
  sed -i.bak "s/^## \[Unreleased\]/## [Unreleased]\n\n## [${NEW_NAME}] - ${TODAY}/" "$CHANGELOG"
  rm -f "${CHANGELOG}.bak"
fi

echo "Bumped ZEUS version:"
echo "  appVersionCode: ${CURRENT_CODE} -> ${NEW_CODE}"
echo "  appVersionName: ${CURRENT_NAME} -> ${NEW_NAME}"
echo ""
echo "Next git commands:"
echo "  git add gradle/libs.versions.toml CHANGELOG.md"
echo "  git commit -m \"chore(release): bump ZEUS to v${NEW_NAME} (${NEW_CODE})\""
echo "  git push origin main"
