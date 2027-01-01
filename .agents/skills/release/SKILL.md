---
description: Release Tank Royale artifacts to Maven Central, NuGet, PyPI, and npmjs, then trigger the GitHub Actions create-release workflow. Use when the user runs /release to publish a new version.
argument-hint: ""
allowed-tools: Read, Bash
version: 1.0.0
authors: Flemming N. Larsen (https://github.com/flemming-n-larsen)
---

# Release

You are executing the Tank Royale release workflow. Follow these phases exactly, in order. **If ANY step fails (non-zero exit code), STOP immediately with an ERROR — never continue to the next step, and never downgrade errors to warnings.**

Announce each step clearly before executing it.

## Version selection

Tank Royale uses [Semantic Versioning 2.0.0](https://semver.org/spec/v2.0.0.html). Use a major bump for incompatible public API changes, a minor bump for backward-compatible new functionality or public API deprecations, and a patch bump for backward-compatible fixes only. Tank Royale counts new user-facing desktop functionality in the minor-version decision.

Compare the full release contents with the latest stable release, even if `VERSION` already contains an unpublished number. If the planned release contents change, check the selected number again before publishing any artifacts.

## Phase 0 — Prepare the version when needed

Read `VERSION` and the latest stable release tag. If that version is already released or the prepared number does not fit the release contents, **ask the maintainer for the version number** using the guidance above. Once agreed, complete these steps and commit them as one change. Push only when the maintainer asks.

1. Write the new number to `VERSION` (one line).
2. Run `./gradlew :bot-api:typescript:syncVersion`, which stamps `bot-api/typescript/package.json` and `src/version.ts`.
3. Set both `"version"` lines at the top of `bot-api/typescript/package-lock.json`, and the `npm install ...@X.Y.Z` line of `bot-api/typescript/README.md`.
4. Replace the old number in the jar names of `DEVELOPMENT.md` and in the `e.g.` examples of `.github/ISSUE_TEMPLATE/bug_report.yml`, `rumble_feedback.yml` and `web_client_feedback.yml`.
5. Make the top entry of `CHANGELOG.md` `## [X.Y.Z] - YYYY-MM-DD - Short release title` (today's date, not `Unreleased`). Group related entries under one component heading with sub-points rather than repeating a prefix such as `Rumble:`.
6. Delete build outputs of the old version (see 1.2a), run the checks of Phase 1, regenerate the evidence export (`python .clue/evidence/aggregate.py .clue/evidence/producers.json` after the tests of the producers' modules) and run `clue validate`.
7. After the push, wait until the workflows of that commit (Clue, Lint Docs, Deploy Docs, Automatic Dependency Submission) are green (1.2b).

---

## Phase 1 — Pre-flight Checks

### 1.1 — Verify branch

Run `git branch --show-current` and confirm the output is exactly `main`.

- If the branch is **not** `main`: print `"❌ ERROR: Release must be run from the 'main' branch. Current branch: <branch>"` and **STOP**.
- If on `main`: print `"✅ Branch: main"` and continue.

### 1.2 — Verify clean working tree and no unpushed commits

Run `git status --porcelain` and check the output.

- If there is **any output** (uncommitted or untracked changes): print `"❌ ERROR: Working tree is not clean. Please commit or stash all changes before releasing."` followed by the output, and **STOP**.
- If the output is empty: print `"✅ Working tree: clean"`.

Then run `git fetch origin main --quiet` followed by `git rev-list HEAD..origin/main --count` and `git rev-list origin/main..HEAD --count`.

- If the local branch is **behind** remote (first count > 0): print `"❌ ERROR: Local 'main' is behind 'origin/main'. Please pull before releasing."` and **STOP**.
- If the local branch is **ahead** of remote (second count > 0): print `"❌ ERROR: Local 'main' has unpushed commits. Please push before releasing."` and **STOP**.
- If both counts are 0: print `"✅ Branch is up to date with origin/main"`.

### 1.2a — Remove build outputs and processes of earlier versions

Gradle copies and uploads whatever it finds in these folders, so leftovers of an earlier version break the release (`copyBooterJar`
fails with "has already been copied there", and the PyPI upload tries the old wheel first and fails with `400 File already exists`).
They are generated and ignored by git, so deleting them is safe:

- every `*/build/libs/*<old version>*` file (find them with `find . -path '*/build/libs/*<old>*' -type f -not -path '*/node_modules/*'`),
- every file in `bot-api/python/dist` that is not of the new version.

Stop a Rumble session program that is still running from an old jar (a tray icon from `rumble contribute`) first: it holds that jar open
(look for `rumble-cli` in `Get-CimInstance Win32_Process`).

### 1.2b — Verify that the workflows of HEAD are green

Run `gh run list -R robocode-dev/tank-royale --branch main --limit 8 --json workflowName,status,conclusion,headSha` and check that every
workflow of the HEAD commit has completed with success.

- A red **Clue** run is most often a stale evidence export after a test file changed: run the tests of the modules in
  `.clue/evidence/producers.json`, then `python .clue/evidence/aggregate.py .clue/evidence/producers.json`, and commit `.clue/evidence.yaml`.
- Do not start publishing while any workflow of HEAD is red or still running.

### 1.3 — Verify repository root

Confirm that `build.gradle.kts`, `gradle.properties`, and `VERSION` exist in the current working directory.

- If any is missing: print `"❌ ERROR: Not at the repository root. Please cd to the Tank Royale repository root."` and **STOP**.

### 1.4 — Read and display version

Read `VERSION` and extract the `X.Y.Z` value. `VERSION` is the authoritative version source used by the Gradle build. Parse the major, minor, and patch components.

Print:
```
📋 Release version: X.Y.Z
   Major: X | Minor: Y | Patch: Z
```

Determine the release type:
- If **patch is 0** → this is a **major/minor release** (documentation will be uploaded)
- If **patch > 0** → this is a **patch release** (documentation upload will be skipped)

Print the release type:
- `"📋 Release type: Major/Minor release (documentation will be uploaded)"` — or —
- `"📋 Release type: Patch release (documentation upload will be skipped)"`

### 1.5 — Verify the dated CHANGELOG.md release entry

Read `CHANGELOG.md` and find the **first** version heading (the topmost line matching `## [X.Y.Z]`). It must use this exact format:

```
## [X.Y.Z] - YYYY-MM-DD - Short release title
```

- If the version in that heading does **not** match the version from `VERSION`, its date is not a valid `YYYY-MM-DD` calendar date, its title is empty, or it contains `Unreleased`: print `"❌ ERROR: CHANGELOG.md must start with a dated release entry for X.Y.Z: ## [X.Y.Z] - YYYY-MM-DD - Short release title. Replace Unreleased before publishing."` and **STOP**.
- If it meets these requirements: print `"✅ CHANGELOG.md has a dated release entry for X.Y.Z"`.

### 1.5a — Check whether the engine behavior version changed

Read `CURRENT_BEHAVIOR_VERSION` from `lib/common/src/main/kotlin/dev/robocode/tankroyale/common/rules/RuleDefaults.kt` at `HEAD` and at the latest release tag (`git describe --tags --abbrev=0`).

- If they are the same, print `"📋 Engine behavior version: N (unchanged)"`.
- If they differ, print `"⚠️ Engine behavior version changed from OLD to NEW: the Rumble's rankings start a new period."` The release entry in `CHANGELOG.md` must say in plain words that the Rumble's live rankings start over with this release while older results are kept. If it does not, print `"❌ ERROR: CHANGELOG.md must tell Rumble contributors that the rankings start a new period with this release."` and **STOP**.

### 1.6 — Detect platform

Determine whether you are running on Windows or Unix/macOS. This affects the Gradle wrapper command:
- **Windows**: use `.\gradlew.bat`
- **Unix/macOS**: use `./gradlew`

Print: `"📋 Platform: Windows"` or `"📋 Platform: Unix/macOS"`

### 1.6a — Plan the release as a clean machine does

`create-release` runs on a GitHub machine where nothing is built yet, and Gradle plans the whole build before it runs a task, so a
build script that needs a build output while planning passes on a developer's computer and fails there (this stopped the 1.5.0
release: the Rumble command line looked up the Python wheel too early). Reproduce it:

```
rm -rf bot-api/python/dist
./gradlew create-release --dry-run -PtankRoyaleGitHubToken=dummy
```

`--dry-run` only plans, so nothing is created. If it fails, print `"❌ ERROR: The release cannot be planned on a clean machine."` and **STOP**:
fix the build script (look things up when the task runs, not while planning) before publishing anything. The smoke test of 1.7 rebuilds the wheel afterwards.

### 1.7 — Build and smoke-test executable jars

Run the Gradle command (use the platform-appropriate wrapper):
```
./gradlew smokeTestRelease
```

This assembles and runs `java -jar <jar> --version` against each of the six executable release jars — booter, server, recorder, gui, the Rumble command line (rumble-cli) and the command line for battles (cli). (`runner` and the Bot API jars are libraries with no `--version` entry point and are intentionally excluded.) This step catches a jar that fails to even start (e.g. a bytecode-shrinking or dependency-version incompatibility) before any credential checks or publish steps run.

- If the command **succeeds**: print `"✅ Executable jars verified: booter, server, recorder, gui, rumble-cli, cli all run --version successfully"`.
- If the command **fails**: print `"❌ ERROR: One or more executable jars failed to run. See Gradle output above for which module failed."` and **STOP**.

### 1.8 — Run the desktop window tests against the released GUI jar

`--version` does not start the application, so 1.7 cannot see a GUI that R8 has broken at run time. Run the same window tests that run on every pull request, but against the final R8-shrunk GUI jar that is released. They open the real window, boot four bots from New Battle on the packaged server and run a battle, and run the About and Rumble journeys. They need a signed-in graphical desktop session, so they cannot run in `create-release` on GitHub, which is why they are a local step:
```
./gradlew :gui-window-tests:releaseWindowTest
```

The output names the jar under test (`GUI under test: ...`); it must be `gui/build/libs/robocode-tankroyale-gui-X.Y.Z.jar`, not the `-all.jar`.

- If the command **succeeds**: print `"✅ Released GUI jar verified: window opens, bots boot and a battle runs"`.
- If the command **fails**: print `"❌ ERROR: The released GUI jar failed the window tests. See gui-window-tests/build/window-test-diagnostics-release/ and the test report."` and **STOP**.
- If no graphical display is available, do not skip it silently: tell the maintainer, who runs it on a desktop or accepts the release without it.

### 1.9 — Build and play the C# sample bots

The build only writes the files of the C# sample bots. Users compile them when they start a bot, so a bot that cannot be built is not found by the steps above (the C# sample bots of 1.7.0 could not be built, because their project files asked for older packages than the Bot API needs). Build them as they are packaged, with the Bot API of this release, and play a round with them:
```
./gradlew :sample-bots:csharp:verifySampleBots
```

This has to pass before anything is published: a version on NuGet cannot be replaced, and the sample bots are packaged after it. The same check runs on GitHub for every push to `main`.

- If the command **succeeds**: print `"✅ C# sample bots verified: all are built, start and play a round"`.
- If the command **fails**: print `"❌ ERROR: The C# sample bots cannot be built or started. See the output above and sample-bots/csharp/build/verify/."` and **STOP**.

---

## Phase 2 — Validate Credentials

Before publishing anything, verify that all required credentials are present. This avoids long builds that fail due to missing secrets. Check **all** credentials and report results together — do not stop at the first failure.

Determine the user Gradle properties file path:
- **Windows**: `%USERPROFILE%\.gradle\gradle.properties`
- **Unix/macOS**: `~/.gradle/gradle.properties`

Read both the **project** `gradle.properties` (in repo root) and the **user** file (above). User-level values override project-level values.

### 2.1 — Maven Central credentials

Look for these four properties (in user gradle.properties, falling back to project gradle.properties):
- `ossrhUsername` — must be present and not empty
- `ossrhPassword` — must be present and not empty
- `signingKey` — must be present, not empty, and not the dummy value `-----BEGIN PGP PRIVATE KEY BLOCK-----...`
- `signingPassword` — must be present and not `dummy`

### 2.2 — NuGet credentials

NuGet publishing uses [Trusted Publishing](https://learn.microsoft.com/en-us/nuget/nuget-org/trusted-publishing) (OIDC) via the `publish-nuget.yml` GitHub Actions workflow — there is no local credential to check. Readiness depends only on `gh` CLI authentication (checked in 2.5) and the `publish-nuget.yml` workflow existing on `main`.

### 2.3 — PyPI credentials

PyPI credentials can come from **any one** of three sources. Check in order:
1. Gradle property `pypiToken` (would be passed via `-PpypiToken=...` or in gradle.properties)
2. Environment variable `PYPI_TOKEN`
3. A `~/.pypirc` file containing a `[pypi]` section

At least one of these must be available.

### 2.4 — npmjs credentials

Look for `npmjs-api-key` in the user gradle.properties (falling back to project gradle.properties).
- Must be present, not empty, and not `dummy`
- A token that is present may still be expired or revoked. Test it without printing it, by asking the registry directly:
  `GET https://registry.npmjs.org/-/whoami` with the header `Authorization: Bearer <token>` (for example with Python's `urllib`, so the
  token never reaches a command line or the output). Do not use `npm whoami --userconfig <file>` for this: on the maintainer's
  computer it answered `401` for a token that the registry accepted (checked 2026-12-21, then published 1.7.0 with that token). HTTP `200`
  with a username means the token is valid. A `401` from the direct request means the token is no longer valid: report
  `❌ npmjs token rejected (401)`, tell the maintainer to create a new token (npmjs.com → Access Tokens, with write access to
  `@robocode.dev/tank-royale-bot-api` and no one-time code needed to publish) and put it in `npmjs-api-key`, and **STOP**.
  The publish itself would only say `404 ... is not in this registry`.
- The `verify-publish` check for npmjs can report `404` for several minutes after a successful publish, because the registry caches the
  missing answer. Ask the registry for the version (`npm view @robocode.dev/tank-royale-bot-api versions`) and run `verify-publish` again
  before treating it as a failed publish.

### 2.5 — GitHub CLI authentication

Run `gh auth status` and check the exit code.
- If it succeeds (exit code 0): the user is authenticated.
- If `gh` is not installed: note it (the release can still proceed with manual fallback in Phase 3).
- If `gh` is installed but not authenticated: flag as missing.

### 2.6 — Report results

Print a credential summary:

```
🔑 Credential check:
  ✅ Maven Central  — ossrhUsername, ossrhPassword, signingKey, signingPassword
  ✅ NuGet          — publish-nuget.yml workflow (Trusted Publishing, no local credential)
  ✅ PyPI           — pypiToken (or PYPI_TOKEN env var, or ~/.pypirc)
  ✅ npmjs          — npmjs-api-key
  ✅ GitHub CLI     — authenticated as <username>
```

If **any** credential is missing or invalid, show ❌ for that line with a description of what's missing, then print:
`"❌ ERROR: Missing credentials. See release.md → Credentials setup for details."` and **STOP**.

---

## Phase 3 — Publish Artifacts

Judge each step by the exit code of the command itself. When a command runs in the background or its output is piped, write
`echo "STEPn_EXIT=$?"` to the log right after the command and read that line: the exit code of a pipe or of a wrapper such as `tail`
says nothing about the build.

### Step 1 of 4 — Publish Java artifacts to Maven Central

Print: `"📦 Step 1/4: Publishing Java artifacts to Maven Central..."`

Run the Gradle command (use the platform-appropriate wrapper):
```
./gradlew publishToSonatype closeAndReleaseSonatypeStagingRepository
```

- If the command **succeeds**: print `"✅ Step 1/4: Java artifacts published to Maven Central"`.
- If the command **fails**: print `"❌ ERROR: Step 1/4 failed — Java publish to Maven Central failed"` and **STOP**.

### Step 2 of 4 — Publish .NET package to NuGet

Print: `"📦 Step 2/4: Publishing .NET package to NuGet..."`

NuGet publishing runs via Trusted Publishing (OIDC) inside the `publish-nuget.yml` GitHub Actions workflow — it cannot be pushed from a local machine. Trigger the workflow and **wait for it to complete** (unlike the fire-and-forget trigger in Phase 3.5, this step must block and check the result, since a NuGet failure must STOP the release):

```
gh workflow run publish-nuget.yml --ref main -R robocode-dev/tank-royale -f version=X.Y.Z
```

Then poll for the run this dispatch created and wait for it to finish, e.g.:
```
gh run list --workflow=publish-nuget.yml -R robocode-dev/tank-royale --limit 1 --json databaseId --jq ".[0].databaseId"
gh run watch <databaseId> -R robocode-dev/tank-royale --exit-status
```

Note: the workflow waits for approval of its `nuget-publish` GitHub Environment. The maintainer has told the agent to approve release gates
itself, so do not send them to the Actions page. Get the environment id with
`gh api repos/robocode-dev/tank-royale/actions/runs/<databaseId>/pending_deployments --jq '.[] | "\(.environment.id) \(.environment.name)"'`
and approve it with
`gh api -X POST repos/robocode-dev/tank-royale/actions/runs/<databaseId>/pending_deployments -F 'environment_ids[]=<id>' -f state=approved -f comment="Approved during the release"`.
(Some `--jq` filters print an odd `expected an object` message for the answer; check the run's status instead.) Approve only gates of the release being run.

- If `gh run watch --exit-status` **succeeds**: print `"✅ Step 2/4: .NET package published to NuGet"`.
- If it **fails** (non-zero exit): print `"❌ ERROR: Step 2/4 failed — .NET publish to NuGet failed"` and **STOP**.

### Step 3 of 4 — Publish Python package to PyPI

(`bot-api/python/dist` must hold only the new version's files, see 1.2a. If the upload says `400 File already exists`, it tried an old file: delete the old files and run the step again; nothing of the new version was sent.)

Print: `"📦 Step 3/4: Publishing Python package to PyPI..."`

Run the Gradle command (use the platform-appropriate wrapper):
```
./gradlew :bot-api:python:upload-pypi
```

- If the command **succeeds**: print `"✅ Step 3/4: Python package published to PyPI"`.
- If the command **fails**: print `"❌ ERROR: Step 3/4 failed — Python publish to PyPI failed"` and **STOP**.

### Step 4 of 4 — Publish TypeScript package to npmjs

(The task prints `+ @robocode.dev/tank-royale-bot-api@X.Y.Z` when it worked. `npm view` can show the old version for a minute because of caching; the verify-publish workflow checks the registry.)

Print: `"📦 Step 4/4: Publishing TypeScript package to npmjs..."`

Run the Gradle command (use the platform-appropriate wrapper):
```
./gradlew :bot-api:typescript:npmPublish
```

- If the command **succeeds**: print `"✅ Step 4/4: TypeScript package published to npmjs"`.
- If the command **fails**: print `"❌ ERROR: Step 4/4 failed — TypeScript publish to npmjs failed"` and **STOP**.

---

## Phase 3.5 — Trigger Publish Verification

Print: `"🔍 Step 3.5: Triggering verify-publish workflow to monitor artifact availability..."`

Read the version from `VERSION` file (same value used in Phase 1).

If `gh` is available, run:
```
gh workflow run verify-publish.yml --ref main -R robocode-dev/tank-royale -f version=X.Y.Z
```

- If the command **succeeds**: print:
  ```
  ✅ Step 3.5: verify-publish workflow triggered — monitor registry availability at:
     https://github.com/robocode-dev/tank-royale/actions/workflows/verify-publish.yml
  ```
- If the command **fails**: print a warning but **do not stop** — this step is informational only:
  ```
  ⚠️ Step 3.5: Could not trigger verify-publish workflow. You can trigger it manually at:
     https://github.com/robocode-dev/tank-royale/actions/workflows/verify-publish.yml
  ```

If `gh` is **not** available: print the manual URL as a warning and continue.

Note: The workflow runs in the background on GitHub — you do not wait for it here. It shows four parallel jobs (NuGet, PyPI, npmjs, Maven Central) as green/red badges in the Actions UI.

---

## Phase 4 — Create GitHub Release

Print: `"🚀 Step 4: Triggering create-release GitHub Actions workflow on main..."`

First check if the `gh` CLI is available by running `gh --version`.

If `gh` is available, run:
```
gh workflow run create-release.yml --ref main -R robocode-dev/tank-royale
```

- If the command **succeeds**: print `"✅ Step 4: create-release workflow triggered successfully"`, then follow the run (`gh run view <id> --json status,conclusion,jobs`) until it completes, because dispatching only starts it. It creates the draft release and calls the packaging workflow, which adds the installers, checks the files and publishes the draft as the latest release. If the packaging part fails, the draft already exists: follow the packaging entry under Troubleshooting in `release.md` instead of dispatching `create-release` again. If an earlier part fails, read `gh run view <id> --log-failed`, fix the cause, push the fix when the maintainer says so, and dispatch it again. A failed run creates no draft, the artifacts of the earlier steps stay published, and the tag then points at the commit of the fix, which is fine when only build scripts changed.
- If the command **fails**: print `"❌ ERROR: Step 4 failed — could not trigger create-release workflow"` and **STOP**.

If `gh` is **not** available:
- Print `"⚠️ GitHub CLI (gh) is not installed. Please trigger the workflow manually:"`
- Print `"   https://github.com/robocode-dev/tank-royale/actions/workflows/create-release.yml"`
- Print `"   Click 'Run workflow' → select 'main' branch → click 'Run workflow'"`
- Continue to the next step (this is the only step that allows a manual fallback).

---

## Phase 5 — Generate Documentation (Conditional)

Check the patch version from Phase 1.

### If patch is 0 (major/minor release):

Print: `"📚 Step 5: Generating documentation for verification (major/minor release — patch is 0)..."`

Run the Gradle command (use the platform-appropriate wrapper):
```
./gradlew upload-docs
```

- If the command **fails**: print `"❌ ERROR: Step 5 failed — documentation generation failed"` and **STOP**.

`upload-docs` creates a local Pages artifact under `build/pages` for verification. It never writes generated output under the Cliewen corpus in `/docs`. The generated site is intentionally not tracked; `.github/workflows/deploy-docs.yml` builds and publishes it from accepted `main`.

- Do **not** stage, commit, or push generated documentation from this workflow.
- If the command succeeds: report that documentation was generated successfully and that `deploy-docs` will build and publish it from `main`.

### If patch > 0 (patch release):

Print: `"ℹ️ Step 5: Skipping documentation upload (patch release — patch version is Z, not 0)"`

---

## Phase 6 — Release Summary

Print a summary of the release:

```
========================================
🎉 Release X.Y.Z — Complete!
========================================

Published artifacts:
  ✅ Maven Central  — Java artifacts
  ✅ NuGet          — .NET package
  ✅ PyPI           — Python package
  ✅ npmjs          — TypeScript package

GitHub release:
  ✅ create-release workflow triggered (or manual fallback)

Publish verification:
  ✅ verify-publish workflow running — https://github.com/robocode-dev/tank-royale/actions/workflows/verify-publish.yml
     (NuGet, PyPI, and npmjs: ~seconds to minutes | Maven Central: up to 2 hours)

Documentation:
  ✅ Generated locally; deploy-docs publishes from main (or ℹ️ Skipped for patch release)

Next steps:
  1. Monitor the create-release workflow: https://github.com/robocode-dev/tank-royale/actions/workflows/create-release.yml
  2. Once the workflow completes, the release is published as the latest. The workflow has checked its files, including the installers for Windows, Linux and macOS.
  3. Decide whether the Rumble must move, as in .agents/instructions/rumble-rollout.md:
     only when the engine behavior version changed, a change the container needs is in the
     release, or the maintainer says so (then: rumble-client image, moderation image, engine
     pins, test Rumble first). Otherwise say that no rollout is needed. Do not release
     rumble-client or move pins just because Tank Royale was released: versions matter to people
========================================
```

---

## Error Handling — Rules

These rules are **non-negotiable** and override any other behavior:

1. **Every command** executed must have its exit code checked
2. **Non-zero exit code = ERROR** — print the error and STOP immediately
3. **Never continue** to the next step after a failure
4. **Never downgrade** an error to a warning
5. **Always print which step failed** with its step number and description
6. **Partial releases are expected** — if step 2 fails, step 1 artifacts are already published. This is normal and acceptable. Do not attempt rollback.
