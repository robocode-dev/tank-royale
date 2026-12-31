# Release

## Release skill

The recommended way to release is the `/release` skill, available in both Copilot CLI and Claude Code. It automates
the full process: pre-flight checks, artifact publishing, GitHub release creation, and documentation upload.

```
/release
```

The skill validates credentials, verifies you are on `main` with no pending changes, and walks through each step with
clear progress reporting. If any step fails, it stops immediately with an error.

For manual publishing or troubleshooting, see the sections below.

---

## Before you start

- **Choose and write the version.** When `VERSION` is already released (its tag `v<VERSION>` exists), pick the new number and change it
  everywhere it is written: `VERSION`, `bot-api/typescript/package.json` and `src/version.ts` (run `./gradlew :bot-api:typescript:syncVersion`),
  both version lines at the top of `bot-api/typescript/package-lock.json`, the install line of `bot-api/typescript/README.md`, the jar names of
  `DEVELOPMENT.md`, and the `e.g.` examples of the two issue forms. Then date the top entry of `CHANGELOG.md`
  (`## [X.Y.Z] - YYYY-MM-DD - Short release title`).
- **Delete build outputs of earlier versions.** Gradle copies and uploads what it finds: delete `*/build/libs/*<old version>*` and the old files
  in `bot-api/python/dist`, and stop a Rumble session program still running from an old jar. Otherwise the GUI build stops on a duplicate
  booter jar and the PyPI upload stops on `400 File already exists`.
- **Let the workflows of `main` be green.** Push first, then wait for Clue, Lint Docs, Deploy Docs and Dependency Submission. A red Clue run
  after a changed test is a stale evidence export: run the tests of the modules in `.clue/evidence/producers.json`, run
  `python .clue/evidence/aggregate.py .clue/evidence/producers.json`, and commit `.clue/evidence.yaml`.
- **Plan the release as a clean machine does.** Run `rm -rf bot-api/python/dist` and then
  `./gradlew create-release --dry-run -PtankRoyaleGitHubToken=dummy`. It only plans, but Gradle plans the whole build first, and a build script
  that needs a build output while planning fails on GitHub's clean machine and not on yours.
- **Test the npmjs token, do not only look for it.** `npm whoami --registry https://registry.npmjs.org` with the token in a temporary
  `--userconfig` file must print the account name. A `401` means the token is expired or revoked.

---

## Credentials setup

All Gradle properties go in your **user-level** `gradle.properties` (never commit real values to the repo):

- Windows: `%USERPROFILE%\.gradle\gradle.properties`
- macOS/Linux: `~/.gradle/gradle.properties`

### Maven Central (Sonatype)

| Property | Description | Where to get it |
|----------|-------------|-----------------|
| `ossrhUsername` | Sonatype OSSRH username | Register at [central.sonatype.com](https://central.sonatype.com/) |
| `ossrhPassword` | Sonatype OSSRH password | Same account |
| `signingKey` | GPG private key (armored, newlines replaced with `\n`) | `gpg --gen-key`, then `gpg --armor --export-secret-keys KEY_ID` |
| `signingPassword` | GPG key passphrase | Chosen during key generation |

Publish your public key to a key server so Maven Central can verify signatures:

```shell
gpg --keyserver keyserver.ubuntu.com --send-keys KEY_ID
```

### NuGet

NuGet publishing uses [Trusted Publishing](https://learn.microsoft.com/en-us/nuget/nuget-org/trusted-publishing)
(OIDC) instead of a stored API key — there is nothing to add to `gradle.properties`. Publishing runs entirely inside
the `publish-nuget.yml` GitHub Actions workflow, which exchanges a short-lived GitHub OIDC token for a temporary
NuGet API key at push time.

One-time setup on [nuget.org](https://www.nuget.org/) → account → **Trusted Publishing** → add a policy:

| Field | Value |
|-------|-------|
| Repository Owner | `robocode-dev` |
| Repository | `tank-royale` |
| Workflow File | `publish-nuget.yml` |
| Environment | `nuget-publish` |

The policy stays in a 7-day "pending activation" state until the first successful publish through it, then becomes
permanent.

### PyPI

Create an API token at [pypi.org](https://pypi.org/) → Account Settings → API Tokens (scope: `robocode-tankroyale-botapi`).

Configure via **one** of these (checked in order):

1. **Gradle property**: `pypiToken=pypi-AgEIcH...` in `~/.gradle/gradle.properties`
2. **Environment variable**: `PYPI_TOKEN=pypi-AgEIcH...`
3. **~/.pypirc file**:
   ```ini
   [distutils]
   index-servers =
       pypi

   [pypi]
   repository: https://upload.pypi.org/legacy/
   username: __token__
   password: pypi-AgEIcH...
   ```

### npmjs

Create an API token at [npmjs.com](https://www.npmjs.com/) → Access Tokens → Generate New Token
(type: **Automation**; scope: `@robocode.dev/tank-royale-bot-api`).

| Property | Description | Where to get it |
|----------|-------------|-----------------|
| `npmjs-api-key` | npmjs Automation token | [npmjs.com](https://www.npmjs.com/) → Access Tokens |

### GitHub CLI

Authenticate with `gh auth login`. If `gh` is not installed, the release skill provides a manual fallback URL.

For the local `create-release` Gradle task, a Personal Access Token is needed instead:

| Property | Description | Where to get it |
|----------|-------------|-----------------|
| `tankRoyaleGitHubToken` | GitHub PAT | [github.com/settings/tokens](https://github.com/settings/tokens) (scopes: `repo`, `workflow`) |

### Complete `~/.gradle/gradle.properties` example

```properties
# Maven Central (Sonatype)
ossrhUsername=your-sonatype-username
ossrhPassword=your-sonatype-password

# GPG signing
signingKey=-----BEGIN PGP PRIVATE KEY BLOCK-----\n\nlQWGBGBq5...\n-----END PGP PRIVATE KEY BLOCK-----
signingPassword=your-gpg-passphrase

# PyPI
pypiToken=pypi-AgEIcH...

# npmjs
npmjs-api-key=npm_abc123...

# GitHub (for local create-release Gradle task)
tankRoyaleGitHubToken=ghp_abc123...
```

---

## Manual publishing commands

### Java (Maven Central)

Publish to staging, close, and release:

```shell
./gradlew publishToSonatype closeAndReleaseSonatypeStagingRepository
```

Or publish to staging only (for manual review before release):

```shell
./gradlew publishToSonatype
```

### .NET (NuGet)

Publishing happens via the `publish-nuget.yml` GitHub Actions workflow (Trusted Publishing) — there is no local push
path. Trigger it directly if needed outside the `/release` skill:

```shell
gh workflow run publish-nuget.yml --ref main -R robocode-dev/tank-royale -f version=«version»
```

The workflow requires manual approval via its `nuget-publish` GitHub Environment before it proceeds.

### Python (PyPI)

Build the wheel, then upload:

```shell
./gradlew :bot-api:python:upload-testpypi   # test first
./gradlew :bot-api:python:upload-pypi       # production
```

### TypeScript (npmjs)

Build and publish:

```shell
./gradlew :bot-api:typescript:npmPublish
```

---

## Verify publication

After publishing, a `verify-publish` workflow checks all four registries automatically.
It runs as four parallel jobs in the Actions UI — each shows a green ✅ or red ❌ badge
as soon as the version becomes available (or times out).

No credentials are needed — all checks use public registry HTTP APIs.

| Job | Registry checked | Retry strategy |
|-----|-----------------|----------------|
| check-nuget | `api.nuget.org` | Every 30s, up to 3 min |
| check-pypi | `pypi.org` | Every 30s, up to 3 min |
| check-npm | `registry.npmjs.org` | Every 30s, up to 3 min |
| check-maven | `repo1.maven.org` | Every 5 min, up to 120 min |

The release skill triggers this automatically after publishing. To run manually:

```shell
gh workflow run verify-publish.yml --ref main -R robocode-dev/tank-royale -f version=0.39.0
```

Or via GitHub → Actions → **Verify Publish** → Run workflow.

---

## GitHub release creation

The `create-release` workflow builds the project artifacts and sample bots and creates a draft release on GitHub with tag `v<version>`. It then calls the packaging workflow, which builds native installers via jpackage for Windows, Linux, and macOS and attaches them to the draft. When every file is there and matches `SHA256SUMS`, the packaging workflow publishes the draft as the latest release. It does not wait for a review.

The release skill triggers this automatically. To run manually:

With GitHub Actions (recommended):

```shell
gh workflow run create-release.yml --ref main -R robocode-dev/tank-royale
```

Locally, which only creates the draft with the JARs and sample bots:

```shell
./gradlew create-release -PtankRoyaleGitHubToken=$YOUR_PAT
```

Locally, and also build the installers on GitHub and publish the release:

```shell
./gradlew create-release \
  -PtankRoyaleGitHubToken=$YOUR_PAT \
  -PtriggerPackageReleaseWorkflow=true
```

The last step, `scripts/release/publish-github-release.sh`, fails when a file is missing, when a file does not match `SHA256SUMS`, or when GitHub does not show the version as the latest release afterwards. The first two leave the release as a draft. You can still edit the notes of a published release.

---

## Troubleshooting

- If packaging fails on a platform, check `build/ci-gradle.log` attached as a workflow artifact.
- Ensure the packaging workflow has permissions: `contents: write` and `actions: read`.
- If packaging fails, the release stays a draft. Fix the cause and run only the failed jobs again with `gh run rerun <id> --failed`. If the fix needs a commit, run `gh workflow run package-release.yml --ref main -f version=<version>` instead. Do not run `create-release` again, because that makes a second draft.
- Ensure you passed `-PtriggerPackageReleaseWorkflow=true` when you create the release locally and want installers created.
- `create-release` fails with `Could not determine the dependencies of task ... The Python Bot API wheel was not built.`: a build script looks
  up a build output while Gradle plans the build. Look files up when the task runs (`from(files(Callable { ... }))` with a check in `doFirst`), and
  reproduce it with an empty `bot-api/python/dist` and `./gradlew create-release --dry-run -PtankRoyaleGitHubToken=dummy`.
- PyPI says `400 File already exists`: `bot-api/python/dist` still holds a file of an earlier version, which the upload tries first. Delete the old
  files and run `:bot-api:python:upload-pypi` again; nothing of the new version was sent.
- npm says `404 ... is not in this registry` when publishing: the token is rejected (publishing answers 404 where `npm whoami` answers 401). Create a
  new token and put it in `npmjs-api-key`.
- `:gui:copyBooterJar` says a file `has already been copied there`: an old `booter-<old version>.jar` sits beside the new one in
  `booter/build/libs`. Delete the build outputs of the old version.
- The NuGet run waits for its `nuget-publish` environment. Approve it from the command line:
  `gh api -X POST repos/robocode-dev/tank-royale/actions/runs/<run id>/pending_deployments -F 'environment_ids[]=<environment id>' -f state=approved -f comment="..."`
  (the ids are in `gh api repos/robocode-dev/tank-royale/actions/runs/<run id>/pending_deployments`).
