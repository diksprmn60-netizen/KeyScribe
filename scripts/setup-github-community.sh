#!/usr/bin/env bash
set -euo pipefail

REPO="${1:-diksprmn60-netizen/KeyScribe}"
OWNER="${REPO%%/*}"
PROJECT_TITLE="KeyScribe Public Testing"
WIKI_SRC_DIR="$(cd "$(dirname "$0")/.." && pwd)/docs/wiki"

echo "=== KeyScribe GitHub Community & Wiki Bootstrap ==="
echo "Target repository: ${REPO}"

if ! command -v gh >/dev/null 2>&1; then
  echo "ERROR: GitHub CLI (gh) is required. Install from https://cli.github.com/" >&2
  exit 1
fi

if ! gh auth status >/dev/null 2>&1; then
  echo "ERROR: gh is not authenticated. Run: gh auth login -s repo,project" >&2
  exit 1
fi

echo "1/5 Enabling Issues, Wiki, and Discussions via GitHub API..."
gh api -X PATCH "repos/${REPO}" \
  -f has_issues=true \
  -f has_wiki=true \
  -f has_discussions=true \
  >/dev/null

echo "2/5 Creating testing & triage labels..."
ensure_label() {
  local name="$1" color="$2" desc="$3"
  gh label create "$name" --repo "$REPO" --color "$color" --description "$desc" --force >/dev/null
}
ensure_label "testing-matrix" "0E8A16" "Device & host compatibility matrix report"
ensure_label "hardware" "1D76DB" "Bluetooth HID, Wi-Fi LAN, or physical hardware feedback"
ensure_label "needs-triage" "FBCA04" "Incoming public tester report awaiting triage"
ensure_label "feedback" "5319E7" "General tester UX and ergonomics feedback"

echo "3/5 Provisioning GitHub Project v2: '${PROJECT_TITLE}'..."
EXISTING_NUM="$(gh project list --owner "$OWNER" --format json --limit 50 \
  | python3 -c 'import sys,json; data=json.load(sys.stdin); items=data.get("projects", data); print(next((str(p["number"]) for p in items if p.get("title")=="'"${PROJECT_TITLE}"'"), ""))' 2>/dev/null || true)"

if [ -z "$EXISTING_NUM" ]; then
  PROJECT_JSON="$(gh project create --owner "$OWNER" --title "${PROJECT_TITLE}" --format json)"
  EXISTING_NUM="$(printf '%s' "$PROJECT_JSON" | python3 -c 'import sys,json; print(json.load(sys.stdin)["number"])')"
  echo "   Created Project #${EXISTING_NUM}"
else
  echo "   Found existing Project #${EXISTING_NUM}"
fi

gh project link "$EXISTING_NUM" --owner "$OWNER" --repo "$REPO" >/dev/null || true

create_single_select() {
  local field_name="$1" options="$2"
  gh project field-create "$EXISTING_NUM" --owner "$OWNER" \
    --name "$field_name" \
    --data-type SINGLE_SELECT \
    --single-select-options "$options" >/dev/null 2>&1 || true
}

create_single_select "Subsystem" "IME & Typing,Desktop Notch HUD,Wireless Controller,Pro Scanner & OCR,Clipboard,Expression Packs,AI & Auth,CI & Build"
create_single_select "Form Factor" "Phone,Tablet (>=600dp),Foldable,Laptop / Smart TV"

echo "4/5 Syncing Wiki Markdown pages from docs/wiki/..."
TMP_WIKI="$(mktemp -d)"
trap 'rm -rf "$TMP_WIKI"' EXIT

if git clone "https://github.com/${REPO}.wiki.git" "$TMP_WIKI/wiki" >/dev/null 2>&1; then
  cp "${WIKI_SRC_DIR}"/*.md "$TMP_WIKI/wiki/"
  (
    cd "$TMP_WIKI/wiki"
    if [ -n "$(git status --porcelain)" ]; then
      git add *.md
      git commit -m "docs(wiki): publish KeyScribe testing wiki and feature guides"
      git push origin HEAD
      echo "   Wiki pushed successfully!"
    else
      echo "   Wiki is already up to date."
    fi
  )
else
  echo "   NOTE: GitHub has not initialized ${REPO}.wiki.git yet."
  echo "   Open https://github.com/${REPO}/wiki -> click 'Create the first page' -> Save, then re-run this script."
fi

echo "5/5 Done! Quick links:"
echo "   Repo:        https://github.com/${REPO}"
echo "   Discussions: https://github.com/${REPO}/discussions"
echo "   Wiki:        https://github.com/${REPO}/wiki"
echo "   Project #${EXISTING_NUM}: https://github.com/users/${OWNER}/projects/${EXISTING_NUM}"
