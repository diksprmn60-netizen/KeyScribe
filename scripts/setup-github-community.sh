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

echo "3/5 Provisioning GitHub Project v2 (#${PROJECT_NUMBER:-2} / '${PROJECT_TITLE}')..."
EXISTING_NUM="${PROJECT_NUMBER:-2}"
if ! gh project view "$EXISTING_NUM" --owner "$OWNER" >/dev/null 2>&1; then
  EXISTING_NUM="$(gh project list --owner "$OWNER" --format json --limit 50 \
    | python3 -c 'import sys,json; data=json.load(sys.stdin); items=data.get("projects", data); print(next((str(p["number"]) for p in items if p.get("title")=="'"${PROJECT_TITLE}"'"), ""))' 2>/dev/null || true)"
fi

if [ -z "$EXISTING_NUM" ]; then
  PROJECT_JSON="$(gh project create --owner "$OWNER" --title "${PROJECT_TITLE}" --format json)"
  EXISTING_NUM="$(printf '%s' "$PROJECT_JSON" | python3 -c 'import sys,json; print(json.load(sys.stdin)["number"])')"
  echo "   Created Project #${EXISTING_NUM}"
else
  echo "   Using existing Project #${EXISTING_NUM}"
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
  if command -v python3 >/dev/null 2>&1 && [ -f "$(dirname "$0")/bot_sync_wiki.py" ]; then
    GH_TOKEN="" python3 -c "
import pathlib, sys
sys.path.insert(0, '$(cd "$(dirname "$0")" && pwd)')
from bot_sync_wiki import sync_wiki_directory
sync_wiki_directory(pathlib.Path('.').resolve(), pathlib.Path('$TMP_WIKI/wiki'), '$REPO')
"
  fi
  (
    cd "$TMP_WIKI/wiki"
    if [ -n "$(git status --porcelain)" ]; then
      git add *.md
      git commit -m "docs(wiki): publish KeyScribe testing wiki and auto-synced changelog"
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

echo "5/6 Checking Actions secrets (GOOGLE_SERVICES_JSON & PROJECT_BOT_TOKEN)..."
LOCAL_GS_JSON="$(cd "$(dirname "$0")/.." && pwd)/app/google-services.json"
if [ -s "$LOCAL_GS_JSON" ]; then
  gh secret set GOOGLE_SERVICES_JSON --repo "$REPO" < "$LOCAL_GS_JSON" >/dev/null
  echo "   Uploaded GOOGLE_SERVICES_JSON secret from local app/google-services.json."
else
  echo "   NOTE: Local app/google-services.json not found. Set GOOGLE_SERVICES_JSON in GitHub Actions Secrets before running CI on main."
fi

if [ -n "${PROJECT_BOT_TOKEN:-}" ]; then
  printf '%s' "$PROJECT_BOT_TOKEN" | gh secret set PROJECT_BOT_TOKEN --repo "$REPO" >/dev/null
  echo "   Uploaded PROJECT_BOT_TOKEN secret for automatic Project v2 board column sync."
else
  echo "   TIP: To let the free bot update GitHub Project v2 columns automatically, run:"
  echo "        gh secret set PROJECT_BOT_TOKEN --repo ${REPO}  # paste a PAT with repo+project scopes"
fi

echo "6/6 Done! Quick links:"
echo "   Repo:        https://github.com/${REPO}"
echo "   Secrets:     https://github.com/${REPO}/settings/secrets/actions"
echo "   Discussions: https://github.com/${REPO}/discussions"
echo "   Wiki:        https://github.com/${REPO}/wiki"
echo "   Project #${EXISTING_NUM}: https://github.com/users/${OWNER}/projects/${EXISTING_NUM}"
