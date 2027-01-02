# GitHub Discussions, Project & Wiki Setup Guide

All templates and Wiki pages are committed inside this repository. Because AI Studio's build sandbox cannot modify your live GitHub repository settings remotely, run the one-command bootstrap script below once you push from AI Studio (or follow the quick Web UI checklist).

---

## Option A: One-Command Setup via GitHub CLI (`gh`)

Make sure `gh` (`>= 2.40`) is authenticated (`gh auth status` + `gh auth refresh -s project,repo`):

```bash
bash scripts/setup-github-community.sh
```

What the script automates:
1. Enables **Issues**, **Wiki**, and **Discussions** on `diksprmn60-netizen/KeyScribe`.
2. Creates standard testing labels (`testing-matrix`, `hardware`, `needs-triage`, `feedback`).
3. Creates a **`KeyScribe Public Testing`** GitHub Project (v2), links it to `diksprmn60-netizen/KeyScribe`, and adds **`Subsystem`** and **`Device Form Factor`** single-select fields alongside the default **Status** board (`Todo` / `In Progress` / `Done` — customize columns in Project settings to `Inbox`, `Needs Repro`, `Confirmed`, `In Progress`, `Fixed in CI`, `Verified on Device`).
4. Pushes all Markdown pages from `docs/wiki/` directly to `https://github.com/diksprmn60-netizen/KeyScribe.wiki.git` *(requires clicking **Wiki -> Create the first page** once in GitHub Web UI if your Wiki repository has never been initialized yet)*.

---

## Option B: Quick GitHub Web UI Checklist

### 1. Enable Discussions & Wiki
Open **Repository -> Settings -> General -> Features**:
- Check **Wikis**
- Check **Issues**
- Check **Discussions** -> click **Set up discussions** (your `.github/DISCUSSION_TEMPLATE/` forms will automatically appear in **New discussion**).

### 2. Recommended Pinned Welcome Discussion Post
Create and pin a Welcome announcement in **Discussions -> Announcements**:

> **Title:** Welcome Public Testers — KeyScribe v1.2.0-debug (Read Limitations & Test Matrix First!)
>
> Thanks for testing KeyScribe! KeyScribe is an experimental AI-assisted Kotlin/Compose Android IME, Desktop Notch HUD, Bluetooth HID / Wi-Fi LAN Wireless Controller, and offline-first Pro Scanner.
>
> - **Download Latest CI Debug APK:** https://github.com/diksprmn60-netizen/KeyScribe/releases/tag/debug-latest *(uninstall prior CI builds first due to ephemeral CI signing)*
> - **Full AI & Hardware Limitations Disclosure:** `docs/DISCLOSURE_AND_LIMITATIONS.md`
> - **How to Help Test:** Pick a Phone, Tablet, Laptop, or Smart TV flow from the Wiki (`Testing-Matrix-and-Feedback`), and drop real screenshots or test notes in **Hardware Compatibility**!

### 3. Configure the GitHub Project Board
Open **Projects -> New project -> Board**, name it **`KeyScribe Public Testing`**, link repository **`diksprmn60-netizen/KeyScribe`**, and configure:
- **Status options:** `Inbox`, `Needs Repro`, `Confirmed`, `In Progress`, `Fixed in CI`, `Verified on Device`
- **Subsystem field:** `IME & Typing`, `Desktop Notch HUD`, `Wireless Controller`, `Pro Scanner & OCR`, `Clipboard`, `Expression Packs`, `AI & Auth`, `CI & Build`
- **Device Form Factor field:** `Phone`, `Tablet (>=600dp)`, `Foldable`, `Laptop / Smart TV Host`

---

## Option C: Automatic Free Bot Sync (Zero Cost via GitHub Actions)

The workflow **`.github/workflows/community-wiki-project-bot.yml`** runs `github-actions[bot]` for free on every push to `main`, release, issue/PR event, and completed `Android CI` run:

1. **Wiki Auto-Sync (Zero extra setup after creating the first Wiki page once):**
   - Copies all `docs/wiki/*.md` pages and auto-generates **`Latest-Updates-and-Changelog.md`** grouped into **Recent Fixes**, **Recent New Features**, and **CI Status** from git commits + `CHANGELOG.md` + `VERSION` + `versionCode`.
2. **Issue & PR Auto-Triage (Zero extra setup):**
   - Labels incoming Issues/PRs by subsystem (`hardware`, `notch-hud`, `scanner-ocr`, `ai-auth`, etc.) and type (`bug`, `enhancement`).
   - Maintains **`[Bot] Live Sync: Latest Fixes, Features & CI Builds`** issue with the latest changelog & `debug-latest` APK link.
   - When commits mention `Fixes #123` / `Closes #123` and `Android CI` succeeds, automatically adds `fixed-in-ci` and comments with the new APK link.
3. **GitHub Project v2 Column Auto-Updates (`PROJECT_BOT_TOKEN` secret):**
   - Because GitHub's built-in `GITHUB_TOKEN` cannot write to user-level Projects v2 boards, create a free Personal Access Token with **`repo`** + **`project`** scope and save it in **Settings -> Secrets and variables -> Actions -> `PROJECT_BOT_TOKEN`** (or pass `PROJECT_BOT_TOKEN=<token> bash scripts/setup-github-community.sh`).
   - Once set, the bot automatically adds Issues/PRs & `[Bot] Live Sync` to **`KeyScribe Public Testing`** and updates **`Status`**, **`Subsystem`**, and **`Form Factor`**.
