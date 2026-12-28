# Development Setup

Practical guide for getting a working build environment for Robocode Tank Royale.

## Setup

`.claude/commands` and `.claude/skills` are Git symlinks that point into `.agents/`. On Linux and macOS this works automatically after cloning.

On Windows, do this **once before cloning** (or before your first `git checkout`):

1. Enable Developer Mode: Settings → System → For developers → Developer Mode → On
2. `git config --global core.symlinks true`

Without Developer Mode, Git materialises symlinks as plain text stub files instead of real filesystem links.

---

## Prerequisites

The build requires the following tools:

| Tool | Version | Purpose |
|------|---------|---------|
| JDK | 17+ | Build tool (Gradle) |
| JDK | 11 | Java/JVM Bot API toolchain |
| .NET SDK | 8.0 | .NET Bot API |
| Python | 3.x + venv | Python Bot API |
| DocFX | 2.78.4 | .NET API docs |
> End users only need Java 11+. The extra tooling is required for building all modules.

---

## Option A: Linux dev container

Use [Docker](https://docs.docker.com/get-docker/) or [Podman 5 or later](https://podman.io/) to run the Linux dev container. In [VS Code](https://code.visualstudio.com/), install the [Dev Containers extension](https://marketplace.visualstudio.com/items?itemName=ms-vscode-remote.remote-containers). If you use Podman, set `dev.containers.dockerPath` to `podman` in your VS Code settings. See [VS Code's Podman setup](https://code.visualstudio.com/remote/advancedcontainers/docker-options#_podman).

Keep the checkout on a Linux filesystem. The build sets Unix file permissions when it stages files for the TypeScript package.

1. Open the repo folder in VS Code.
2. When prompted, click **Reopen in Container** (or run `Dev Containers: Reopen in Container` from the command palette).
3. VS Code builds the image and runs `scripts/setup.sh` automatically — all tools are installed inside the container.

Everything runs as `devuser` with passwordless `sudo`, so no interaction is needed.

---

## Option B — Plain Ubuntu/Debian host

> **Note:** `scripts/setup.sh` targets Linux (Ubuntu/Debian) and is the same script used inside the
> dev container. **Linux/Ubuntu is the preferred build platform.** Building on Windows is possible,
> but requires manually installing each tool listed in the prerequisites table — no automated script
> is provided for Windows.


Run the setup script once from the repo root:

```bash
chmod +x scripts/setup.sh
./scripts/setup.sh
```

The script is **idempotent** — re-running it skips tools that are already present.

What it installs (if missing):

- **.NET 8.0 SDK** — via `apt` (`dotnet-sdk-8.0`), placed on the system PATH automatically
- **Java 17 + Java 11** — via Eclipse Temurin / Adoptium apt repository
- **Python 3 + venv** — via apt, version-specific package detected automatically
- **DocFX 2.78.4** — as a `dotnet` user tool

Environment variables (`DOTNET_ROOT`, `JAVA_HOME`, `PATH`) are appended to `~/.bashrc` and `~/.profile` so they persist across sessions. **Reload your shell after the first run:**

```bash
source ~/.bashrc
```

---

## Building

All build commands are run from the repo root via the Gradle wrapper.

```bash
# Full build of all modules
./gradlew build

# Build without running tests
./gradlew build -x test

# Clean everything first
./gradlew clean build

# Build a specific subproject
./gradlew :bot-api:java:build
./gradlew :bot-api:dotnet:build
./gradlew :bot-api:python:build

# Run the offline Rumble fixture checks and write a redacted result and report
./gradlew rumbleFixtureCheck
```

The first build downloads Gradle and all dependencies automatically.

### Sounds

The sounds of a battle are in [`/sounds`](sounds/README.md), together with the Python script that makes them. The build packs them in the GUI jar but does not run the script, so commit new sound files together with a change of the script.

### GUI CLI and window tests

The [GUI CLI](gui-cli/README.md) starts the desktop application with a temporary profile. The [window tests](gui-window-tests/README.md) use it to check the About dialog, run a short local battle, and download a Rumble bot and start and stop a contribution session against a local stand-in for GitHub. Run the commands below from the repository root.

Install the Java and .NET SDKs and Python with venv from the [prerequisites](#prerequisites). Gradle uses JDK 11 to compile and JDK 17 for the test JVM. The hosted Linux job runs Gradle itself on JDK 21. The GUI build also packages the Bot APIs, so it needs .NET 8 and Python even when you're only working on Swing. Gradle downloads Node.js for the TypeScript build.

#### Windows

Use PowerShell in a signed-in Windows desktop session. Set `JAVA_HOME` to the JDK that runs Gradle and put its `bin` directory and the .NET and Python commands on `PATH`. Check the shell with `java -version`, `dotnet --list-sdks`, and `python --version`.

Build and start the CLI.

```powershell
.\gradlew.bat :gui-cli:installDist
.\gui-cli\build\install\gui-cli\bin\gui-cli.bat
```

In the CLI, enter `inspect` after the readiness message. Enter `stop` to close the session. Keep the Tank Royale window in the foreground when using `click`, which moves the system pointer.

Run the window test separately.

```powershell
.\gradlew.bat :gui-window-tests:windowTest
```

Before a release, run the same tests against the final R8-shrunk GUI jar that is published, because its smoke test only runs `--version`.

```powershell
.\gradlew.bat :gui-window-tests:releaseWindowTest
```

#### Linux and WSL2

On Ubuntu or Debian, follow the [Linux setup](#option-b--plain-ubuntudebian-host). Run from a terminal in a graphical session with an X11 display, including XWayland on Wayland. On Windows 11 with WSL2, install the build tools inside the Linux distribution and use the Linux commands. WSLg can display the window on the Windows desktop. If Java reports that it cannot connect to X11, check that WSLg is running or use Xvfb for the window test. See [Microsoft's WSL GUI setup and troubleshooting](https://learn.microsoft.com/en-us/windows/wsl/tutorials/gui-apps).

```bash
./gradlew :gui-cli:installDist
./gui-cli/build/install/gui-cli/bin/gui-cli
```

Use `./gradlew :gui-window-tests:windowTest` on a graphical desktop. On Ubuntu without a desktop, install the packages used by the hosted runner and start the test under Xvfb.

```bash
sudo apt-get update
sudo apt-get install -y xvfb xauth libxtst6
xvfb-run -a ./gradlew :gui-window-tests:windowTest
```

To run a CLI session on the virtual display, use `xvfb-run -a ./gui-cli/build/install/gui-cli/bin/gui-cli` after building the launcher. Inspect the window through the CLI's JSON responses or save a PNG with `screenshot ABSOLUTE_PATH`.

#### Dev container

The dev container includes Xvfb. Open a terminal in the container and run the CLI or the window test with the virtual display commands above. This setup keeps the Swing window inside the container. To see the window on your desktop and use the mouse yourself, run the launcher from a Windows, Linux, or WSLg terminal.

When a change adds or updates a language runtime, framework, or build tool, check whether a fresh dev container can run the affected tasks. Keep OS packages in [the Dockerfile](.devcontainer/Dockerfile) and check [the shared Linux setup script](scripts/setup.sh) for SDK changes that also apply outside the container. Rebuild the dev container after changing either file. Use [Dev Containers: Rebuild Container in VS Code](https://code.visualstudio.com/docs/devcontainers/create-dev-container#_rebuild) or start a fresh workspace with [the Dev Container CLI](https://code.visualstudio.com/docs/devcontainers/devcontainer-cli).

For changes that affect GUI development, build the CLI and check that the About dialog appears and disappears in the `inspect` responses. The window test also checks the local battle results and TwinDuel roster controls. These commands build the .NET package that ships with the GUI and leave its test suite to the .NET checks. The window test reuses the GUI JAR built by the first command.

```bash
./gradlew :gui-cli:installDist -x :bot-api:dotnet:test
printf '%s\n' 'activate menu.help' 'activate item.about' inspect 'activate about.ok' inspect stop |
  xvfb-run -a ./gui-cli/build/install/gui-cli/bin/gui-cli
xvfb-run -a ./gradlew :gui-window-tests:windowTest -x :gui:fatJar
```

Run `xvfb-run -a ./gradlew build` for the regular build in the container. The GUI module's regular test suite also needs a display because an event test initializes Swing.

#### In CI

The [GUI window test workflow](.github/workflows/gui-window-test.yml) runs the whole window suite once on hosted Ubuntu under Xvfb for every pull request to main and every push to main. Its job is named `GUI window tests`. The run summary lists each test with its result and the seconds of the test step alone, which the suite keeps within five minutes; building the GUI and the sample bots before it is not counted. When a test fails, the `gui-window-test-diagnostics` artifact holds the screenshot, the session logs and the Gradle test report. Start the workflow by hand with `check-diagnostics` ticked to make the About test fail on purpose and check that these diagnostics appear.

The job is not a required check. Before it is recommended as one for pull requests to main, ten consecutive runs of the job on pull requests or main must pass without a retry, each with a test step within the five-minute budget; a failure without a related code change resets the count and is investigated first.

To reproduce a failed run, download the artifact from the run page and read the failure message in the test report first: it names the diagnostics folder and, for the Rumble tests, the requests the local GitHub stand-in received. Then check out the run's commit and run the same command on Ubuntu or WSL2, or `.\gradlew.bat :gui-window-tests:windowTest` on a Windows desktop. Add `--tests "*RumbleWindowTest"` or another class name to run one test class.

```bash
./gradlew :gui:fatJar -x :bot-api:dotnet:test
xvfb-run -a ./gradlew :gui-window-tests:windowTest -x :gui:fatJar -x :bot-api:dotnet:test
```

CI covers Linux only. Windows is covered by running the suite locally on a Windows desktop, and macOS is not covered. The suite does not check installing the native packages, how the arena and its bots are drawn, signing in to GitHub, submitting a bot, or a contribution session that runs real battles, and these remain manual checks before a release.

### Rumble fixture check

`./gradlew rumbleFixtureCheck` runs the offline checks of the Rumble modules (`lib:rumble-protocol`, `rumble`, `lib:rumble` and `lib:bot-project`) and the Python checks in `scripts/rumble`, groups them into named cases, and writes two files below `build/rumble-fixture/`: `result.json`, which a program can read, and `report.md`, which a person can read. Both have tokens, the home folder, the user name and absolute paths removed automatically. The command needs no network, never runs a live check, writes nothing outside the build folder, and refuses to start when `-Drumble.live=true` is given. It collects every failure before it fails, and a case that ran no checks counts as failed. A green run says nothing about the sign-in App on a real fork, public installation permissions or a real account; the report says so every time. Python 3 must be on the path (`python` on Windows, `python3` elsewhere).

### Settings for development

These environment variables and Java system properties change how the programs behave while you develop and test them. A released program needs none of them.

| Setting | Read by | What it does |
|---|---|---|
| `RUMBLE_ENVIRONMENT` (variable) | the desktop program and the `rumble` command line | Names the Rumble to use: `public` (the default when it is not set) or `test`, the development Rumble. The command line's `-e` option overrides it. An unknown name is reported, never replaced. Use `test` for every trial that signs in, submits a bot or sends results. |
| `rumble.jar` (system property) | the desktop program | The full path of a locally built session program (`rumble-cli/build/libs/robocode-tankroyale-rumble-cli-<version>.jar`, from `./gradlew :rumble-cli:fatJar`). The desktop program then uses that jar for contribution sessions and fetches nothing. Without it, the desktop program fetches the released session program of its own version. |
| `rumble.github` (system property) | the desktop program and the `rumble` command line | A local test server, such as `http://127.0.0.1:8080`, that then answers the Rumble's requests to GitHub's API below `/api`, to repository files below `/raw` and to repository archives below `/codeload`. Only a literal loopback address is accepted, not a name such as `localhost`; any other value is ignored with a warning. A signed-in token is never sent to it. The Classic Robots bridge keeps using GitHub. The window tests use it to run the Rumble screens without the network. |
| `ROBOCODE_DEBUG` (variable) | the Bot APIs (Java, .NET, Python, TypeScript) | `true` or `false` overrides whether a bot tells the server in its handshake that a debugger is attached. The server takes it as information only. Without it the Bot API detects a debugger itself. |
| `ROBOCODE_TURN_TIMING_DIAGNOSTICS` (variable) | bots started by the Battle Runner | Set to `true` by the Battle Runner for the bots it starts when its turn timing diagnostics are on; the team message stress sample bots read it. |
| `rumble.live` (system property) | `./gradlew :lib:rumble:test` and `./gradlew rumbleFixtureCheck` | `-Drumble.live=true` runs the Rumble library's live test, which reads the public Rumble, and `-Drumble.live.send=true` sends one real result batch to the test Rumble with your saved sign-in; the fixture check refuses to start with it, because it never runs a live check. |
| `winConsole` (Gradle property) | `./gradlew :gui:jpackageWin` | `-PwinConsole=true` builds a Windows installer whose program opens a console window, for diagnostics. |

The Rumble's bot launchers, in the bot repository, read their own variables: `RUMBLE_PYTHON` names the Python to run a Python bot with, and a session and the booter set it to the Python environment they prepare; `RUMBLE_JAVA_CACHE` and `RUMBLE_NODE_CACHE` name the folders where the Java and TypeScript launchers keep the Bot API and the packages they fetch, in the temporary folder by default.

Examples:

```bash
# The desktop program from a local build, against the development Rumble, with a locally built session program
RUMBLE_ENVIRONMENT=test java -Drumble.jar="$PWD/rumble-cli/build/libs/robocode-tankroyale-rumble-cli-1.7.0.jar" \
  -jar gui/build/libs/robocode-tankroyale-gui-1.7.0-all.jar

# The command line against the development Rumble
java -jar rumble-cli/build/libs/robocode-tankroyale-rumble-cli-1.7.0.jar session status -e test
```

```bat
rem An installed desktop program on Windows: its launcher takes Java settings through JAVA_TOOL_OPTIONS
set RUMBLE_ENVIRONMENT=test
set JAVA_TOOL_OPTIONS=-Drumble.jar=C:\path\to\robocode-tankroyale-rumble-cli-1.7.0.jar
"C:\Program Files\robocode-tank-royale-gui\robocode-tank-royale-gui.exe"
```

The Rumble menu is always shown; the earlier developer switch `RUMBLE_MENU` (and `rumble.menu`) is no longer read.

---

## Agent-assisted development

This repo supports AI coding agents via the [`AGENTS.md`](AGENTS.md) convention
(tested with Claude Code, Codex, GitHub Copilot, and OpenCode). `CLAUDE.md`
simply re-exports `AGENTS.md`.

### Instruction files

`AGENTS.md` maps each task type to the instruction file the agent should load
before working. Files live in [`.agents/instructions/`](.agents/instructions/):

| Task | Instruction file |
|------|------------------|
| Architecture, ADRs | `architecture.md` |
| Debugging, timing, race conditions | `debugging.md` (+ `docs/DEBUGGING-GUIDE.md`) |
| Bot API (Java / Python / .NET) | `cross-platform.md` + `core-principles.md` |
| Testing, builds, Gradle | `testing-and-build.md` |
| Documentation | `documentation.md` |
| Changelog, release notes | `changelog.md` |
| Code style, naming | `coding-conventions.md` |
| File encoding, UTF-8 | `standards.md` |
| General (default) | `core-principles.md` |

### Skills (slash commands)

Skills live under [`.agents/skills/`](.agents/skills/). On Claude Code they are
exposed as slash commands via the `.claude/commands` and `.claude/skills`
symlinks (see [Setup](#setup) for Windows symlink prerequisites):

| Command | Purpose |
|---------|---------|
| `/release` | Release to Maven Central, NuGet, PyPI, npmjs |
| `/update-deps` | Check and upgrade dependency versions |
| `/deploy-sample-bots [dir]` | Build and deploy sample-bot zips |
| `/structurizr` | Generate C4 SVGs from DSL workspaces |

### Change workflow (Cliewen)

If you contribute from outside, you do not need this workflow. See [Contributions from outside](AGENTS.md#contributions-from-outside).

The permanent truth about the system lives in the [`docs/`](docs/README.md) corpus, which follows the [Cliewen](https://github.com/cliewen/cliewen) conventions. A change to what has been accepted runs the change loop in the `clue-delta` skill: a local branch, a proposal in `/changes/`, the implementation, the digest into the corpus, a review, and local acceptance by the maintainer with `clue accept`. Other work is direct and needs none of this. The `/changes/` workspace never reaches `main`, and `clue validate` checks the corpus. [`AGENTS.md`](AGENTS.md#routes) has the full rules.

### Repo rules for agents

These are for the maintainer's agents. The agents of contributors from outside follow [their own section](AGENTS.md#contributions-from-outside) about pushing and pull requests.

- Only the maintainer accepts a tracked change, and an agent never accepts or merges its own. An agent pushes only when the maintainer asks for that specific push, and a direct commit pushed to `main` carries an `Authorized-Push:` trailer. See the [human integration constraint](docs/constraints/C-002-review-boundary.md).
- After every file modification, run `./gradlew clean build`; stop and fix on
  non-zero exit.
