#!/usr/bin/env python3
"""
Free GitHub Actions automation script to triage Issues/PRs, comment on fixed issues
when CI builds land, maintain a live `[Bot] Live Sync` release/changelog tracking issue,
and synchronize GitHub Projects v2 (`KeyScribe Public Testing`) Status, Subsystem, and
Form Factor fields automatically.
"""

from __future__ import annotations

import argparse
import json
import os
import re
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any

from bot_sync_wiki import (
    classify_commit_message,
    infer_subsystem_from_paths,
    parse_git_commits,
    read_version_info,
)

ISSUE_REF_PATTERN = re.compile(
    r"(?:fix(?:e[sd])?|close[sd]?|resolve[sd]?)\s+#(\d+)",
    re.IGNORECASE,
)

SUBSYSTEM_TEXT_KEYWORDS: list[tuple[str, str]] = [
    ("Wireless Controller", r"\b(trackpad|joypad|gamepad|numpad|d-pad|dpad|bluetooth hid|wi-?fi lan|smart tv|remoteconsole)\b"),
    ("Desktop Notch HUD", r"\b(notch|dynamic island|floating overlay|nochu|status strip)\b"),
    ("Pro Scanner & OCR", r"\b(scanner|ocr|pdf|docx|redaction|signature stamp|digital ink|camera)\b"),
    ("Clipboard", r"\b(clipboard|quick paste|vault|pinned clips)\b"),
    ("Expression Packs", r"\b(sticker|emoji|emoticon|expression pack|nano banana|gif)\b"),
    ("AI & Auth", r"\b(gemini|hydrogen|helium|firebase|google sign-?in|byok|api key|prediction)\b"),
    ("CI & Build", r"\b(gradle|github actions|workflow|apk|release|ci|robolectric|signing)\b"),
    ("IME & Typing", r"\b(ime|keyboard|t9|swipe|autocorrect|haptic|dictation|voice|layout)\b"),
]

FORM_FACTOR_KEYWORDS: list[tuple[str, str]] = [
    ("Laptop / Smart TV", r"\b(smart tv|android tv|google tv|laptop|windows|mac|linux|receiver|pc)\b"),
    ("Tablet (>=600dp)", r"\b(tablet|split view|navigation rail|landscape|10-inch|11-inch|12-inch)\b"),
    ("Foldable", r"\b(foldable|galaxy fold|pixel fold|hinge|unfolded)\b"),
    ("Phone", r"\b(phone|portrait|handheld)\b"),
]

SUBSYSTEM_LABELS: dict[str, str] = {
    "Wireless Controller": "hardware",
    "Desktop Notch HUD": "notch-hud",
    "Pro Scanner & OCR": "scanner-ocr",
    "Clipboard": "clipboard",
    "Expression Packs": "expression-packs",
    "AI & Auth": "ai-auth",
    "CI & Build": "ci-build",
    "IME & Typing": "ime-typing",
}

TRACKING_ISSUE_MARKER = "<!-- keyscribe-bot-live-sync -->"
TRACKING_ISSUE_TITLE = "[Bot] Live Sync: Latest Fixes, Features & CI Builds"
SEED_MARKER_PREFIX = "<!-- keyscribe-seed:"

SEED_ROADMAP_ITEMS: list[dict[str, str]] = [
    {
        "slug": "ime-quick-macros",
        "title": "[Feature] Quick Text Snippets & Macros (/sig, dynamic variables, in-keyboard panel)",
        "subsystem": "IME & Typing",
        "form_factor": "Phone",
        "status": "Fixed in CI",
        "label": "enhancement",
        "body": "Plain & prefix triggers (`/sig`, `;mail`, `omw`), multi-line expansions up to 1,000 chars, categories, usage tracking, `{{date}}`/`{{time}}`/`{{day}}`/`{{datetime}}`/`{{clipboard}}`, 1-tap Undo, and in-keyboard **Clips | Macros** tab.",
    },
    {
        "slug": "ime-voice-id-en",
        "title": "[Feature] On-Device Voice Dictation (Indonesian & English + downloadable packs)",
        "subsystem": "IME & Typing",
        "form_factor": "Phone",
        "status": "Fixed in CI",
        "label": "enhancement",
        "body": "Built-in offline `id-ID` & `en-US` voice dictation with bilingual spoken commands (`Baris baru`, `Hapus kata`, `Titik`, `Koma`, `Kirim`) and downloadable offline language packs.",
    },
    {
        "slug": "ime-math-solver",
        "title": "[Feature] Offline Messy-Handwriting Math Solver inside keyboard",
        "subsystem": "IME & Typing",
        "form_factor": "Phone",
        "status": "Fixed in CI",
        "label": "enhancement",
        "body": "Local equation ink recognition, glyph normalization, candidate fallback, and direct answer/equation/step insertion.",
    },
    {
        "slug": "ime-trackpad",
        "title": "[Feature] Swipe-Based Precision Trackpad & Selection Mode",
        "subsystem": "IME & Typing",
        "form_factor": "Phone",
        "status": "Fixed in CI",
        "label": "enhancement",
        "body": "Char/Word/Line cursor stepping, selection mode, speed presets, axis locking, and Spacebar scrub.",
    },
    {
        "slug": "scanner-mlkit",
        "title": "[QA] ML Kit Document Scanner & Photo Picker OCR on real cameras",
        "subsystem": "Pro Scanner & OCR",
        "form_factor": "Phone",
        "status": "Inbox",
        "label": "testing-matrix",
        "body": "Verify in-keyboard ML Kit document capture, zero-permission Photo Picker OCR fallback, redaction, and PDF/DOCX export on physical devices.",
    },
    {
        "slug": "clips-smart-history",
        "title": "[Feature] Smart Clipboard History Manager & Quick Paste Prompter",
        "subsystem": "Clipboard",
        "form_factor": "Phone",
        "status": "Fixed in CI",
        "label": "enhancement",
        "body": "Pinned & recent clips, type filters (Link, Email, Phone, Code), inline snippet editor, and privacy suppression in password/incognito fields.",
    },
    {
        "slug": "expr-contextual",
        "title": "[Feature] Context-Aware Emoji, Emoticon & Sticker Predictions (44 Packs)",
        "subsystem": "Expression Packs",
        "form_factor": "Phone",
        "status": "Fixed in CI",
        "label": "enhancement",
        "body": "Live contextual emoji, kaomoji, and Indonesian Nano Banana GIF sticker predictions above QWERTY keys.",
    },
    {
        "slug": "notch-hud",
        "title": "[QA] Floating Desktop Notch HUD cutout offset & overlay permissions",
        "subsystem": "Desktop Notch HUD",
        "form_factor": "Phone",
        "status": "Inbox",
        "label": "testing-matrix",
        "body": "Verify camera-cutout alignment, fling gestures, and `SYSTEM_ALERT_WINDOW` behavior across punch-hole & foldable screens.",
    },
    {
        "slug": "wireless-controller",
        "title": "[QA] Wireless Bluetooth HID & Wi-Fi LAN Controller (Laptop / Smart TV)",
        "subsystem": "Wireless Controller",
        "form_factor": "Laptop / Smart TV",
        "status": "Inbox",
        "label": "testing-matrix",
        "body": "Test Trackpad, Numpad, Smart TV D-Pad, and Dual-Stick Joypad pairing against Windows, macOS, Linux, and Android TV.",
    },
    {
        "slug": "roadmap-encryption-translate",
        "title": "[Roadmap] Offline EN↔ID Translation & Vault App-Level Encryption (KS-007)",
        "subsystem": "AI & Auth",
        "form_factor": "Tablet (>=600dp)",
        "status": "Inbox",
        "label": "feedback",
        "body": "Planned items tracked in `PROGRESS.md`: offline EN↔ID phrase translation and additional Room/Vault encryption.",
    },
]


def infer_subsystem_from_text(text: str) -> str:
    for subsystem, pattern in SUBSYSTEM_TEXT_KEYWORDS:
        if re.search(pattern, text, re.IGNORECASE):
            return subsystem
    return "IME & Typing"


def infer_form_factor_from_text(text: str) -> str:
    for form_factor, pattern in FORM_FACTOR_KEYWORDS:
        if re.search(pattern, text, re.IGNORECASE):
            return form_factor
    return "Phone"


def extract_referenced_issue_numbers(texts: list[str]) -> list[int]:
    found: list[int] = []
    seen: set[int] = set()
    for text in texts:
        for m in ISSUE_REF_PATTERN.finditer(text or ""):
            num = int(m.group(1))
            if num not in seen:
                seen.add(num)
                found.append(num)
    return found


def build_tracking_issue_body(
    repo_slug: str,
    version_name: str,
    version_code: str,
    commits: list[dict[str, str]],
    ci_note: str = "",
) -> str:
    fixes = [c for c in commits if c["category"] == "fix"][:10]
    feats = [c for c in commits if c["category"] == "feat"][:10]

    lines = [
        TRACKING_ISSUE_MARKER,
        f"## KeyScribe Live Sync — `v{version_name}-debug` (`versionCode {version_code}`)",
        "",
        "Automatically updated by KeyScribe's free GitHub Actions bot whenever fixes or features ship to `main`.",
        "",
        f"- **Download Latest APK:** [KeyScribe-debug-latest.apk](https://github.com/{repo_slug}/releases/download/debug-latest/KeyScribe-debug-latest.apk)",
        f"- **Auto-Synced Wiki Changelog:** [Latest Updates & Changelog](https://github.com/{repo_slug}/wiki/Latest-Updates-and-Changelog)",
        f"- **All Releases:** [GitHub Releases](https://github.com/{repo_slug}/releases)",
    ]
    if ci_note:
        lines.append(f"- **Latest CI Status:** {ci_note}")

    lines.extend(["", "### Latest Fixes"])
    if fixes:
        lines.extend(
            f"- `{c['sha']}` **[{c['subsystem']}]** {c['subject']} ({c['date']})"
            for c in fixes
        )
    else:
        lines.append("- _No fix commits in the recent window._")

    lines.extend(["", "### Latest Features & Enhancements"])
    if feats:
        lines.extend(
            f"- `{c['sha']}` **[{c['subsystem']}]** {c['subject']} ({c['date']})"
            for c in feats
        )
    else:
        lines.append("- _No new feature commits in the recent window._")

    lines.append("")
    return "\n".join(lines)


class GitHubApiClient:
    def __init__(self, token: str) -> None:
        self.token = token

    def rest(self, method: str, path: str, payload: dict[str, Any] | None = None) -> Any:
        url = f"https://api.github.com{path}"
        data = json.dumps(payload).encode("utf-8") if payload is not None else None
        req = urllib.request.Request(
            url,
            data=data,
            method=method,
            headers={
                "Accept": "application/vnd.github+json",
                "Authorization": f"Bearer {self.token}",
                "User-Agent": "KeyScribe-Free-Bot/1.0",
                "X-GitHub-Api-Version": "2022-11-28",
                **({"Content-Type": "application/json"} if data is not None else {}),
            },
        )
        with urllib.request.urlopen(req, timeout=20) as resp:
            raw = resp.read().decode("utf-8")
            return json.loads(raw) if raw.strip() else None

    def graphql(self, query: str, variables: dict[str, Any] | None = None) -> dict[str, Any]:
        req = urllib.request.Request(
            "https://api.github.com/graphql",
            data=json.dumps({"query": query, "variables": variables or {}}).encode("utf-8"),
            method="POST",
            headers={
                "Accept": "application/json",
                "Authorization": f"Bearer {self.token}",
                "Content-Type": "application/json",
                "User-Agent": "KeyScribe-Free-Bot/1.0",
            },
        )
        with urllib.request.urlopen(req, timeout=20) as resp:
            parsed = json.loads(resp.read().decode("utf-8"))
            if parsed.get("errors"):
                raise RuntimeError(json.dumps(parsed["errors"]))
            return parsed.get("data", {})


def ensure_label(client: GitHubApiClient, repo_slug: str, name: str, color: str, desc: str) -> None:
    try:
        client.rest(
            "POST",
            f"/repos/{repo_slug}/labels",
            {"name": name, "color": color, "description": desc},
        )
    except urllib.error.HTTPError as err:
        if err.code != 422:  # 422 = already exists
            raise


def find_project_v2(
    project_client: GitHubApiClient,
    owner: str,
    title: str,
    project_number: int | None = None,
) -> dict[str, Any] | None:
    if project_number and project_number > 0:
        by_num_query = """
        query($owner: String!, $number: Int!) {
          user(login: $owner) {
            projectV2(number: $number) {
              id
              title
              number
              fields(first: 30) {
                nodes {
                  ... on ProjectV2SingleSelectField {
                    id
                    name
                    options { id name }
                  }
                }
              }
            }
          }
        }
        """
        try:
            data = project_client.graphql(by_num_query, {"owner": owner, "number": project_number})
            direct = (data.get("user") or {}).get("projectV2")
            if direct:
                return direct
        except Exception as err:
            print(f"::warning::Direct lookup for Project #{project_number} failed: {err}")

    query = """
    query($owner: String!) {
      user(login: $owner) {
        projectsV2(first: 20) {
          nodes {
            id
            title
            number
            fields(first: 30) {
              nodes {
                ... on ProjectV2SingleSelectField {
                  id
                  name
                  options { id name }
                }
              }
            }
          }
        }
      }
    }
    """
    try:
        data = project_client.graphql(query, {"owner": owner})
        nodes = (data.get("user") or {}).get("projectsV2", {}).get("nodes", [])
    except Exception:
        return None

    for proj in nodes:
        if proj and proj.get("title") == title:
            return proj
    return nodes[0] if nodes else None


def pick_best_option_id(field: dict[str, Any] | None, preferred_names: list[str]) -> str | None:
    if not field:
        return None
    options = field.get("options") or []
    by_lower = {opt["name"].strip().lower(): opt["id"] for opt in options if opt.get("name")}
    for cand in preferred_names:
        hit = by_lower.get(cand.strip().lower())
        if hit:
            return hit
    return None


def sync_item_to_project_v2(
    project_client: GitHubApiClient,
    owner: str,
    project_title: str,
    content_node_id: str,
    status_candidates: list[str],
    subsystem: str | None = None,
    form_factor: str | None = None,
    project_number: int | None = None,
) -> bool:
    project = find_project_v2(project_client, owner, project_title, project_number=project_number)
    if not project:
        return False

    project_id = project["id"]
    add_res = project_client.graphql(
        """
        mutation($projectId: ID!, $contentId: ID!) {
          addProjectV2ItemById(input: {projectId: $projectId, contentId: $contentId}) {
            item { id }
          }
        }
        """,
        {"projectId": project_id, "contentId": content_node_id},
    )
    item_id = ((add_res.get("addProjectV2ItemById") or {}).get("item") or {}).get("id")
    if not item_id:
        return False

    fields_by_name = {
        f["name"].strip().lower(): f
        for f in (project.get("fields") or {}).get("nodes", [])
        if f and f.get("name")
    }

    updates: list[tuple[str, str]] = []
    status_field = fields_by_name.get("status")
    status_opt = pick_best_option_id(status_field, status_candidates)
    if status_field and status_opt:
        updates.append((status_field["id"], status_opt))

    if subsystem:
        sub_field = fields_by_name.get("subsystem")
        sub_opt = pick_best_option_id(sub_field, [subsystem])
        if sub_field and sub_opt:
            updates.append((sub_field["id"], sub_opt))

    if form_factor:
        ff_field = fields_by_name.get("form factor") or fields_by_name.get("device form factor")
        ff_opt = pick_best_option_id(ff_field, [form_factor])
        if ff_field and ff_opt:
            updates.append((ff_field["id"], ff_opt))

    update_mutation = """
    mutation($projectId: ID!, $itemId: ID!, $fieldId: ID!, $optionId: String!) {
      updateProjectV2ItemFieldValue(
        input: {
          projectId: $projectId
          itemId: $itemId
          fieldId: $fieldId
          value: { singleSelectOptionId: $optionId }
        }
      ) {
        projectV2Item { id }
      }
    }
    """
    for field_id, option_id in updates:
        project_client.graphql(
            update_mutation,
            {
                "projectId": project_id,
                "itemId": item_id,
                "fieldId": field_id,
                "optionId": option_id,
            },
        )
    return True


def upsert_tracking_issue(
    repo_client: GitHubApiClient,
    project_client: GitHubApiClient | None,
    repo_root: Path,
    repo_slug: str,
    project_title: str,
    ci_note: str,
    project_number: int | None = None,
) -> dict[str, Any] | None:
    owner = repo_slug.split("/", 1)[0]
    version_name, version_code = read_version_info(repo_root)
    commits = parse_git_commits(repo_root, limit=25)
    body = build_tracking_issue_body(repo_slug, version_name, version_code, commits, ci_note)

    ensure_label(repo_client, repo_slug, "release-sync", "0E8A16", "Bot-maintained release and changelog tracker")
    open_issues = repo_client.rest("GET", f"/repos/{repo_slug}/issues?state=open&labels=release-sync&per_page=20")
    existing = next(
        (
            issue
            for issue in (open_issues or [])
            if TRACKING_ISSUE_MARKER in (issue.get("body") or "") or issue.get("title") == TRACKING_ISSUE_TITLE
        ),
        None,
    )

    if existing:
        issue = repo_client.rest(
            "PATCH",
            f"/repos/{repo_slug}/issues/{existing['number']}",
            {"title": TRACKING_ISSUE_TITLE, "body": body},
        )
    else:
        issue = repo_client.rest(
            "POST",
            f"/repos/{repo_slug}/issues",
            {
                "title": TRACKING_ISSUE_TITLE,
                "body": body,
                "labels": ["release-sync"],
            },
        )

    if project_client and issue and issue.get("node_id"):
        latest_sub = commits[0]["subsystem"] if commits else "CI & Build"
        try:
            synced = sync_item_to_project_v2(
                project_client=project_client,
                owner=owner,
                project_title=project_title,
                content_node_id=issue["node_id"],
                status_candidates=["Fixed in CI", "Done"],
                subsystem=latest_sub,
                project_number=project_number,
            )
            print(f"Project v2 (#{project_number or '?'}) tracking card sync: {synced}")
        except Exception as err:
            print(f"::warning::Project v2 sync skipped or partial: {err}")
    elif not project_client:
        print(
            "::warning::PROJECT_BOT_TOKEN secret is not set. GitHub's default GITHUB_TOKEN cannot write to "
            f"user-level Project v2 boards (https://github.com/users/{owner}/projects/{project_number or 2}). "
            "Add a PAT with repo + project scopes as secret PROJECT_BOT_TOKEN to auto-populate the board."
        )
    return issue


def seed_project_board(
    repo_client: GitHubApiClient,
    project_client: GitHubApiClient | None,
    repo_slug: str,
    project_title: str,
    project_number: int | None = None,
) -> int:
    owner = repo_slug.split("/", 1)[0]
    ensure_label(repo_client, repo_slug, "roadmap-seed", "0E8A16", "Bot-seeded KeyScribe tracker card")
    existing_issues = repo_client.rest("GET", f"/repos/{repo_slug}/issues?state=all&labels=roadmap-seed&per_page=100") or []
    by_marker: dict[str, dict[str, Any]] = {}
    for iss in existing_issues:
        body = iss.get("body") or ""
        if SEED_MARKER_PREFIX in body:
            start = body.find(SEED_MARKER_PREFIX) + len(SEED_MARKER_PREFIX)
            end = body.find(" -->", start)
            if end > start:
                by_marker[body[start:end].strip()] = iss

    synced_count = 0
    for seed in SEED_ROADMAP_ITEMS:
        slug = seed["slug"]
        marker = f"{SEED_MARKER_PREFIX}{slug} -->"
        sub_label = SUBSYSTEM_LABELS.get(seed["subsystem"], "ime-typing")
        ensure_label(repo_client, repo_slug, sub_label, "1D76DB", f"Subsystem: {seed['subsystem']}")
        ensure_label(repo_client, repo_slug, seed["label"], "5319E7", f"Tag: {seed['label']}")
        body = (
            f"{marker}\n"
            f"{seed['body']}\n\n"
            f"- **Subsystem:** `{seed['subsystem']}`\n"
            f"- **Primary Form Factor:** `{seed['form_factor']}`\n"
            f"- **Wiki:** https://github.com/{repo_slug}/wiki/KeyScribe-(Android)\n"
            f"- **Project Board:** https://github.com/users/{owner}/projects/{project_number or 2}\n"
        )
        issue = by_marker.get(slug)
        if not issue:
            issue = repo_client.rest(
                "POST",
                f"/repos/{repo_slug}/issues",
                {
                    "title": seed["title"],
                    "body": body,
                    "labels": ["roadmap-seed", sub_label, seed["label"]],
                },
            )
        if project_client and issue and issue.get("node_id"):
            try:
                ok = sync_item_to_project_v2(
                    project_client=project_client,
                    owner=owner,
                    project_title=project_title,
                    content_node_id=issue["node_id"],
                    status_candidates=[seed["status"], "Done", "Todo"],
                    subsystem=seed["subsystem"],
                    form_factor=seed["form_factor"],
                    project_number=project_number,
                )
                if ok:
                    synced_count += 1
            except Exception as err:
                print(f"::warning::Failed syncing seed card '{slug}' to Project #{project_number or 2}: {err}")
    print(f"Seeded {len(SEED_ROADMAP_ITEMS)} tracker issues ({synced_count} synced into Project #{project_number or 2}).")
    return synced_count


def handle_issue_or_pr_event(
    repo_client: GitHubApiClient,
    project_client: GitHubApiClient | None,
    repo_slug: str,
    project_title: str,
    event_path: Path,
    event_name: str,
    project_number: int | None = None,
) -> None:
    if not event_path.is_file():
        return
    payload = json.loads(event_path.read_text(encoding="utf-8"))
    action = payload.get("action", "")
    item = payload.get("issue") or payload.get("pull_request")
    if not item:
        return

    number = item["number"]
    node_id = item.get("node_id")
    title = item.get("title") or ""
    body = item.get("body") or ""
    state = item.get("state") or "open"
    combined = f"{title}\n{body}"

    subsystem = infer_subsystem_from_text(combined)
    form_factor = infer_form_factor_from_text(combined)
    sub_label = SUBSYSTEM_LABELS.get(subsystem, "ime-typing")
    kind = classify_commit_message(title)
    kind_label = "bug" if kind == "fix" else ("enhancement" if kind == "feat" else "feedback")

    ensure_label(repo_client, repo_slug, sub_label, "1D76DB", f"Subsystem: {subsystem}")
    ensure_label(repo_client, repo_slug, kind_label, "5319E7", f"Classified as {kind_label}")

    existing_labels = [lbl["name"] for lbl in (item.get("labels") or []) if lbl.get("name")]
    merged_labels = sorted(set(existing_labels + [sub_label, kind_label]))
    if merged_labels != sorted(set(existing_labels)):
        repo_client.rest(
            "POST",
            f"/repos/{repo_slug}/issues/{number}/labels",
            {"labels": [l for l in [sub_label, kind_label] if l not in existing_labels]},
        )

    is_pr = "pull_request" in payload
    merged = bool(item.get("merged")) if is_pr else False
    if state == "closed":
        status_candidates = ["Fixed in CI", "Done"] if (merged or not is_pr) else ["Done"]
    elif is_pr or action == "labeled":
        status_candidates = ["In Progress", "Todo"]
    else:
        status_candidates = ["Inbox", "Todo"]

    if project_client and node_id:
        owner = repo_slug.split("/", 1)[0]
        try:
            sync_item_to_project_v2(
                project_client=project_client,
                owner=owner,
                project_title=project_title,
                content_node_id=node_id,
                status_candidates=status_candidates,
                subsystem=subsystem,
                form_factor=form_factor,
                project_number=project_number,
            )
        except Exception as err:
            print(f"::warning::Project v2 item sync skipped for #{number}: {err}")


def handle_ci_fixes_notification(
    repo_client: GitHubApiClient,
    project_client: GitHubApiClient | None,
    repo_root: Path,
    repo_slug: str,
    project_title: str,
    ci_note: str,
    project_number: int | None = None,
) -> None:
    commits = parse_git_commits(repo_root, limit=10)
    refs = extract_referenced_issue_numbers([c["subject"] for c in commits])
    if not refs:
        return

    owner = repo_slug.split("/", 1)[0]
    ensure_label(repo_client, repo_slug, "fixed-in-ci", "0E8A16", "Fix merged and verified in Android CI")
    version_name, version_code = read_version_info(repo_root)
    comment_body = (
        f"Fixed in CI (`v{version_name}-debug`, `versionCode {version_code}`).\n\n"
        f"- **Download latest debug APK:** https://github.com/{repo_slug}/releases/tag/debug-latest\n"
        + (f"- **CI Run:** {ci_note}\n" if ci_note else "")
    )
    for num in refs:
        try:
            issue = repo_client.rest("GET", f"/repos/{repo_slug}/issues/{num}")
            existing_comments = repo_client.rest("GET", f"/repos/{repo_slug}/issues/{num}/comments?per_page=20") or []
            marker = f"`v{version_name}-debug`, `versionCode {version_code}`"
            if not any(marker in (c.get("body") or "") for c in existing_comments):
                repo_client.rest("POST", f"/repos/{repo_slug}/issues/{num}/comments", {"body": comment_body})
            repo_client.rest("POST", f"/repos/{repo_slug}/issues/{num}/labels", {"labels": ["fixed-in-ci"]})
            if project_client and issue and issue.get("node_id"):
                sync_item_to_project_v2(
                    project_client=project_client,
                    owner=owner,
                    project_title=project_title,
                    content_node_id=issue["node_id"],
                    status_candidates=["Fixed in CI", "Done"],
                    project_number=project_number,
                )
        except Exception as err:
            print(f"::notice::Could not annotate issue #{num}: {err}")


def main() -> int:
    parser = argparse.ArgumentParser(description="Auto-sync KeyScribe Issues & GitHub Project v2.")
    parser.add_argument("--mode", choices=["push", "ci-success", "event", "seed", "dry-run"], default="push")
    parser.add_argument("--repo-root", default=".")
    parser.add_argument("--repo", default=os.environ.get("GITHUB_REPOSITORY", "diksprmn60-netizen/KeyScribe"))
    parser.add_argument("--project-title", default="KeyScribe Public Testing")
    parser.add_argument(
        "--project-number",
        type=int,
        default=int(os.environ.get("PROJECT_NUMBER", "2") or "2"),
        help="GitHub user Project v2 number (defaults to 2)",
    )
    parser.add_argument("--ci-note", default="")
    args = parser.parse_args()

    repo_root = Path(args.repo_root).resolve()
    if args.mode == "dry-run":
        version_name, version_code = read_version_info(repo_root)
        commits = parse_git_commits(repo_root, limit=15)
        print(build_tracking_issue_body(args.repo, version_name, version_code, commits, args.ci_note))
        print(f"Seed cards configured for Project #{args.project_number}: {len(SEED_ROADMAP_ITEMS)}")
        return 0

    gh_token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN") or ""
    project_token = os.environ.get("PROJECT_BOT_TOKEN") or ""
    if not gh_token:
        print("::warning::GH_TOKEN missing; skipping GitHub issue/project sync.")
        return 0

    repo_client = GitHubApiClient(gh_token)
    project_client = GitHubApiClient(project_token) if project_token.strip() else None

    if args.mode in ("push", "ci-success", "seed"):
        upsert_tracking_issue(
            repo_client=repo_client,
            project_client=project_client,
            repo_root=repo_root,
            repo_slug=args.repo,
            project_title=args.project_title,
            ci_note=args.ci_note,
            project_number=args.project_number,
        )
        if args.mode == "seed":
            seed_project_board(
                repo_client=repo_client,
                project_client=project_client,
                repo_slug=args.repo,
                project_title=args.project_title,
                project_number=args.project_number,
            )
        if args.mode == "ci-success":
            handle_ci_fixes_notification(
                repo_client=repo_client,
                project_client=project_client,
                repo_root=repo_root,
                repo_slug=args.repo,
                project_title=args.project_title,
                ci_note=args.ci_note,
                project_number=args.project_number,
            )
    elif args.mode == "event":
        event_path = Path(os.environ.get("GITHUB_EVENT_PATH", ""))
        event_name = os.environ.get("GITHUB_EVENT_NAME", "")
        handle_issue_or_pr_event(
            repo_client=repo_client,
            project_client=project_client,
            repo_slug=args.repo,
            project_title=args.project_title,
            event_path=event_path,
            event_name=event_name,
            project_number=args.project_number,
        )

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
