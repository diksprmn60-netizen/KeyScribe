#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
VERSION_FILE="$ROOT_DIR/VERSION"
GRADLE_FILE="$ROOT_DIR/app/build.gradle.kts"

if [[ ! -f "$VERSION_FILE" || ! -f "$GRADLE_FILE" ]]; then
  echo "ERROR: VERSION or app/build.gradle.kts is missing." >&2
  exit 1
fi

expected="$(tr -d '[:space:]' < "$VERSION_FILE")"
actual="$(sed -nE 's/^[[:space:]]*versionName[[:space:]]*=[[:space:]]*"([^"]+)".*/\1/p' "$GRADLE_FILE" | head -n1)"

if [[ -z "$expected" || -z "$actual" ]]; then
  echo "ERROR: Could not read VERSION or Gradle versionName." >&2
  exit 1
fi

if [[ "$expected" != "$actual" ]]; then
  echo "ERROR: VERSION ($expected) does not match Gradle versionName ($actual)." >&2
  exit 1
fi

if ! [[ "$expected" =~ ^[0-9]+\.[0-9]+\.[0-9]+([.-][0-9A-Za-z.-]+)?$ ]]; then
  echo "ERROR: VERSION '$expected' is not a supported SemVer-style version." >&2
  exit 1
fi

echo "Version metadata consistent: $expected"
