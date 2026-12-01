# Rolling a Tank Royale release out to the Rumble

<!-- KEYWORDS: release, Rumble, rumble-client, container image, behavior version, engine pin, engine.json, moderation image, test Rumble, rollout -->

The Rumble runs in four repositories besides this one, and each pins a version of Tank Royale. After a release of Tank Royale, decide whether the Rumble has to move. **Version numbers matter to people, so a new Tank Royale release is no reason by itself to release `rumble-client` (a new version and image) or to move the moderation image.** Move them only when

- the engine behavior version (`CURRENT_BEHAVIOR_VERSION`) changed, or
- the release changes what a Rumble battle does and the container needs it (an engine, Battle Runner or Booter fix that decides the outcome or the start of a battle), or
- the maintainer says so.

Otherwise leave every pin where it is and say in the release summary that the Rumble needs no rollout. The next client release moves `TANK_ROYALE_COMMIT` to the newest Tank Royale commit then. When a rollout is due, follow the order below. The release skill ends by pointing here.

## Where the pins are

| Repository | Pin | What it decides |
|---|---|---|
| `rumble-client` | `TANK_ROYALE_COMMIT` | The Tank Royale code the container client is built on, and so the engine behavior version its battles run with. |
| `rumble-client` | its own version tag | The container image `ghcr.io/robocode-dev/rumble-client:<version>` that the publish workflow builds and pushes. |
| `rumble-bots` and `rumble-bots-test` | `IMAGE` in `moderation/assess.py` and the `docker pull` in `.github/workflows/moderate.yml` | The image, by its `sha256` digest, in which moderation runs every submitted bot for one round. It also fixes the language runtimes a bot is tested on. |
| `rumble-data` and `rumble-data-test` | `behaviorVersion` (and an optional `clientImage`) in `engine.json` | The engine behavior version the Rumble accepts results from. The desktop program and `rumble contribute` refuse a session when theirs differs, and the result workflow refuses records of another version. |

The engine behavior version of this repository is `CURRENT_BEHAVIOR_VERSION` in `lib/common/src/main/kotlin/dev/robocode/tankroyale/common/rules/RuleDefaults.kt`. It changes only when a change can alter the outcome of a battle (the behavior version decision, ADR-042).

## Order

Always the test Rumble first, and the public Rumble only after the test Rumble has passed the trial below. Each Rumble repository is changed and pushed only with the maintainer's word for that repository.

1. **rumble-client.** Set `TANK_ROYALE_COMMIT` to the commit of the release tag. Raise the client's version, let its Build workflow pass (it builds the image and runs the container check with battles in all four languages), and tag the version so the Publish workflow pushes the image. Note the image's `sha256` digest from the workflow run.
2. **Moderation in the test Rumble.** In `rumble-bots-test`, point `IMAGE` and the `docker pull` at the new digest.
3. **The test Rumble's engine pin.** In `rumble-data-test`, set `behaviorVersion` in `engine.json` to the release's `CURRENT_BEHAVIOR_VERSION`.
4. **Trial against the test Rumble** (below). Stop on any failure; the public Rumble is not touched.
5. **Moderation in the public Rumble.** In `rumble-bots`, point `IMAGE` and the `docker pull` at the same digest.
6. **The public Rumble's engine pin.** In `rumble-data`, set `behaviorVersion` to the same value, and only now. A public pin ahead of the published image stops every container contributor; a pin behind the desktop program stops every desktop contributor.

## Trial against the test Rumble

Run each with the released desktop program, or a build of the release tag, with `RUMBLE_ENVIRONMENT=test` (see the development guide's settings for development). Record what was run and the issue numbers of the receipts.

- **Sign in and register** on GitHub account: the program shows the client ID.
- **Contribute battles**: a session of one or two battles started from the screen, whose results the test Rumble accepts by its receipt on the result issue.
- **The command line**: `rumble contribute` for one battle, accepted the same way.
- **The container**: one battle with the new image through `docker/rumble.sh run` (or `rumble.ps1`), accepted the same way.
- **Download bots**: the catalog's bots are downloaded and their hashes match.
- **Submit or update bot**: a new version of a test bot sent from the screen, which moderation runs in the new image and merges, and which then appears in the test catalog. Mind the one-published-version-per-UTC-day rule: use a bot that got no version today.
- **My bots** and **Results and queue** show the sent bot and the sent batches.

## When the behavior version changed

A new behavior version starts a new period of the rankings: the live leaderboard counts only results of the pinned version, so it starts over, while older results stay in the data and in the month snapshots. Say so in the release's changelog entry, in plain words, so contributors are not surprised. Move the public pin (step 6) together with the release announcement, never before the image of step 1 is published.
