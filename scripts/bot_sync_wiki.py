#!/usr/bin/env python3
"""
Free GitHub Actions bot helper to keep KeyScribe's GitHub Wiki synchronized
automatically whenever code fixes, features, or releases are pushed to main.
"""

from __future__ import annotations

import argparse
import os
import re
import shutil
import subprocess
import tempfile
from datetime import datetime, timezone
from pathlib import Path
from typing import Iterable


SUBSYSTEM_PATH_RULES: list[tuple[str, str]] = [
    ("com/example/remote", "Wireless Controller"),
    ("com/example/ime/Notch", "Desktop Notch HUD"),
    ("FloatingOverlayService", "Desktop Notch HUD"),
    ("com/example/scanner", "Pro Scanner & OCR"),
    ("Clipboard", "Clipboard"),
    ("com/example/expression", "Expression Packs"),
    ("com/example/ai", "AI & Auth"),
    (".github/workflows", "CI & Build"),
    ("scripts/", "CI & Build"),
    ("gradle", "CI & Build"),
    ("com/example/ime", "IME & Typing"),
    ("com/example/text", "IME & Typing"),
]

FIX_PATTERN = re.compile(
    r"^(?:fix|bugfix|hotfix|patch|resolve|repair)(?:\([^)]+\))?[:! ]|\b(?:fix(?:ed|es|ing)?|bug|crash|error|broken|regression)\b",
    re.IGNORECASE,
)
FEAT_PATTERN = re.compile(
    r"^(?:feat|feature|add|implement|introduce|support|upgrade)(?:\([^)]+\))?[:! ]|\b(?:add(?:ed|s|ing)?|implement(?:ed)?|new feature|support(?:s|ed)?|showcase|guide)\b",
    re.IGNORECASE,
)


def read_version_info(repo_root: Path) -> tuple[str, str]:
    version_file = repo_root / "VERSION"
    version_name = version_file.read_text(encoding="utf-8").strip() if version_file.is_file() else "1.3.0"

    gradle_file = repo_root / "app" / "build.gradle.kts"
    version_code = "?"
    if gradle_file.is_file():
        content = gradle_file.read_text(encoding="utf-8")
        m = re.search(r"^\s*versionCode\s*=\s*(\d+)", content, re.MULTILINE)
        if m:
            version_code = m.group(1)
    return version_name, version_code


def infer_subsystem_from_paths(paths: Iterable[str]) -> str:
    counts: dict[str, int] = {}
    for raw_path in paths:
        norm = raw_path.replace("\\", "/")
        for needle, label in SUBSYSTEM_PATH_RULES:
            if needle in norm:
                counts[label] = counts.get(label, 0) + 1
                break
    if not counts:
        return "IME & Typing"
    return max(counts.items(), key=lambda kv: kv[1])[0]


def classify_commit_message(subject: str) -> str:
    clean = subject.strip()
    if FIX_PATTERN.search(clean):
        return "fix"
    if FEAT_PATTERN.search(clean):
        return "feat"
    return "other"


def parse_git_commits(repo_root: Path, limit: int = 25) -> list[dict[str, str]]:
    cmd = [
        "git",
        "-C",
        str(repo_root),
        "log",
        f"-n{limit}",
        "--date=short",
        "--pretty=format:%h\t%ad\t%an\t%s",
    ]
    res = subprocess.run(cmd, capture_output=True, text=True, check=False)
    if res.returncode != 0 or not res.stdout.strip():
        return []

    commits: list[dict[str, str]] = []
    for line in res.stdout.splitlines():
        parts = line.split("\t", 3)
        if len(parts) < 4:
            continue
        sha, date_str, author, subject = parts
        files_res = subprocess.run(
            ["git", "-C", str(repo_root), "diff-tree", "--no-commit-id", "--name-only", "-r", sha],
            capture_output=True,
            text=True,
            check=False,
        )
        changed = [f for f in files_res.stdout.splitlines() if f.strip()]
        commits.append(
            {
                "sha": sha,
                "date": date_str,
                "author": author,
                "subject": subject.strip(),
                "category": classify_commit_message(subject),
                "subsystem": infer_subsystem_from_paths(changed),
            }
        )
    return commits


def extract_changelog_unreleased(changelog_text: str) -> str:
    m = re.search(r"## \[Unreleased\]\s*(.*?)(?=\n## \[|\Z)", changelog_text, re.DOTALL)
    if not m:
        return ""
    return m.group(1).strip()


def build_latest_updates_markdown(
    repo_slug: str,
    version_name: str,
    version_code: str,
    commits: list[dict[str, str]],
    changelog_unreleased: str,
    ci_status_note: str = "",
) -> str:
    now_utc = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M UTC")
    fixes = [c for c in commits if c["category"] == "fix"]
    feats = [c for c in commits if c["category"] == "feat"]
    others = [c for c in commits if c["category"] == "other"]

    def format_rows(items: list[dict[str, str]]) -> str:
        if not items:
            return "- _No recent commits in this category._\n"
        lines = []
        for item in items[:15]:
            lines.append(
                f"- `{item['sha']}` **[{item['subsystem']}]** {item['subject']} _({item['date']})_"
            )
        return "\n".join(lines) + "\n"

    lines = [
        "# Latest Updates, Fixes & Features (Auto-Synced)",
        "",
        "> This page is automatically updated by KeyScribe's free GitHub Actions bot whenever fixes, features, or releases land on `main`.",
        "",
        "## Current Build Snapshot",
        "",
        f"- **Product Version (`VERSION`):** `{version_name}` (`{version_name}-debug`)",
        f"- **Android `versionCode`:** `{version_code}`",
        f"- **Latest Debug APK (`debug-latest`):** [Download KeyScribe-debug-latest.apk](https://github.com/{repo_slug}/releases/download/debug-latest/KeyScribe-debug-latest.apk)",
        f"- **Published Packages:** [GitHub Packages](https://github.com/{repo_slug}/packages)",
        f"- **Project Board (#2):** [KeyScribe Public Testing](https://github.com/users/{repo_slug.split('/')[0]}/projects/2)",
        f"- **In-App Auto-Updater:** Users receive an automatic update prompt & notification in **Guide** / **Settings -> Storage & Updates** whenever a newer `versionCode` or release tag is published.",
        f"- **Last Bot Sync:** `{now_utc}`",
    ]
    if ci_status_note:
        lines.append(f"- **CI Verification:** {ci_status_note}")

    lines.extend(
        [
            "",
            "---",
            "",
            "## Recent Fixes",
            "",
            format_rows(fixes).rstrip(),
            "",
            "## Recent New Features & Upgrades",
            "",
            format_rows(feats).rstrip(),
            "",
            "## Maintenance, CI & Documentation",
            "",
            format_rows(others).rstrip(),
        ]
    )

    if changelog_unreleased:
        lines.extend(
            [
                "",
                "---",
                "",
                "## Unreleased Notes (from `CHANGELOG.md`)",
                "",
                changelog_unreleased,
            ]
        )

    lines.append("")
    return "\n".join(lines)


def sync_wiki_directory(
    repo_root: Path,
    wiki_target_dir: Path,
    repo_slug: str,
    ci_status_note: str = "",
) -> list[Path]:
    wiki_src_dir = repo_root / "docs" / "wiki"
    written: list[Path] = []
    if wiki_src_dir.is_dir():
        for md in sorted(wiki_src_dir.glob("*.md")):
            dest = wiki_target_dir / md.name
            shutil.copy2(md, dest)
            written.append(dest)

    version_name, version_code = read_version_info(repo_root)
    commits = parse_git_commits(repo_root, limit=25)
    changelog_path = repo_root / "CHANGELOG.md"
    changelog_unreleased = (
        extract_changelog_unreleased(changelog_path.read_text(encoding="utf-8"))
        if changelog_path.is_file()
        else ""
    )

    latest_md = build_latest_updates_markdown(
        repo_slug=repo_slug,
        version_name=version_name,
        version_code=version_code,
        commits=commits,
        changelog_unreleased=changelog_unreleased,
        ci_status_note=ci_status_note,
    )
    latest_dest = wiki_target_dir / "Latest-Updates-and-Changelog.md"
    latest_dest.write_text(latest_md, encoding="utf-8")
    written.append(latest_dest)

    android_page = wiki_target_dir / "KeyScribe-(Android).md"
    if android_page.is_file():
        marker = "<!-- keyscribe-wiki-auto-snapshot -->"
        base_text = android_page.read_text(encoding="utf-8")
        if marker in base_text:
            base_text = base_text.split(marker, 1)[0].rstrip()
        snapshot_lines = [
            "",
            "",
            marker,
            "---",
            "",
            "## Live Auto-Synced Build Snapshot",
            "",
            f"- **Version:** `{version_name}-debug` (`versionCode {version_code}`)",
            f"- **Download APK:** [KeyScribe-debug-latest.apk](https://github.com/{repo_slug}/releases/download/debug-latest/KeyScribe-debug-latest.apk)",
            f"- **Packages:** https://github.com/{repo_slug}/packages",
            f"- **Project #2:** https://github.com/users/{repo_slug.split('/')[0]}/projects/2",
        ]
        if ci_status_note:
            snapshot_lines.append(f"- **CI Status:** {ci_status_note}")
        snapshot_lines.append(
            f"- **Synced:** `{datetime.now(timezone.utc).strftime('%Y-%m-%d %H:%M UTC')}`"
        )
        android_page.write_text(base_text + "\n".join(snapshot_lines) + "\n", encoding="utf-8")
    return written


def push_to_github_wiki(
    repo_root: Path,
    repo_slug: str,
    token: str,
    ci_status_note: str = "",
    dry_run: bool = False,
) -> int:
    if dry_run:
        with tempfile.TemporaryDirectory() as tmp:
            written = sync_wiki_directory(repo_root, Path(tmp), repo_slug, ci_status_note)
            print(f"[dry-run] Generated {len(written)} wiki pages in {tmp}")
            for path in written:
                print(f" - {path.name}")
        return 0

    if not token:
        print("::warning::GH_TOKEN is missing; cannot push updates to GitHub Wiki.")
        return 0

    wiki_url = f"https://x-access-token:{token}@github.com/{repo_slug}.wiki.git"
    with tempfile.TemporaryDirectory() as tmp:
        clone_dir = Path(tmp) / "wiki"
        clone_res = subprocess.run(
            ["git", "clone", wiki_url, str(clone_dir)],
            capture_output=True,
            text=True,
            check=False,
        )
        if clone_res.returncode != 0:
            err_msg = (clone_res.stderr or clone_res.stdout or "").strip()
            print(
                f"::warning::Failed to clone GitHub Wiki {repo_slug}.wiki.git ({err_msg or 'unknown error'}). "
                f"Ensure Wiki is enabled in Settings -> General -> Features, at least one page exists at "
                f"https://github.com/{repo_slug}/wiki, and Actions has Read/Write workflow permissions."
            )
            return 0

        sync_wiki_directory(repo_root, clone_dir, repo_slug, ci_status_note)
        status = subprocess.run(
            ["git", "-C", str(clone_dir), "status", "--porcelain"],
            capture_output=True,
            text=True,
            check=True,
        )
        if not status.stdout.strip():
            print("GitHub Wiki is already up to date.")
            return 0

        subprocess.run(
            ["git", "-C", str(clone_dir), "config", "user.name", "github-actions[bot]"],
            check=True,
        )
        subprocess.run(
            [
                "git",
                "-C",
                str(clone_dir),
                "config",
                "user.email",
                "41898282+github-actions[bot]@users.noreply.github.com",
            ],
            check=True,
        )
        subprocess.run(["git", "-C", str(clone_dir), "add", "*.md"], check=True)
        version_name, version_code = read_version_info(repo_root)
        subprocess.run(
            [
                "git",
                "-C",
                str(clone_dir),
                "commit",
                "-m",
                f"docs(wiki): auto-sync KeyScribe v{version_name} (code {version_code}) updates",
            ],
            check=True,
        )
        subprocess.run(["git", "-C", str(clone_dir), "push", "origin", "HEAD"], check=True)
        print(f"Successfully synced KeyScribe Wiki for v{version_name} (code {version_code}).")
        return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="Auto-sync KeyScribe GitHub Wiki pages.")
    parser.add_argument("--repo-root", default=".", help="Path to repository root")
    parser.add_argument(
        "--repo",
        default=os.environ.get("GITHUB_REPOSITORY", "diksprmn60-netizen/KeyScribe"),
        help="GitHub owner/repo slug",
    )
    parser.add_argument("--ci-note", default="", help="Optional CI run summary text")
    parser.add_argument("--dry-run", action="store_true", help="Render files locally without pushing")
    args = parser.parse_args()

    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN") or ""
    return push_to_github_wiki(
        repo_root=Path(args.repo_root).resolve(),
        repo_slug=args.repo,
        token=token,
        ci_status_note=args.ci_note,
        dry_run=args.dry_run,
    )


if __name__ == "__main__":
    raise SystemExit(main())
