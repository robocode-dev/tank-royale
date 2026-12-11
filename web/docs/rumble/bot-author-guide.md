# Submit a bot to the Rumble

You submit and update bots from **Rumble > Submit or update bot** in the desktop program. The screen guides you through six steps, and nothing is sent until you say so.

If you have not written a bot yet, start with the [Tank Royale tutorial](../tutorial/getting-started.md). Test your bot against sample bots with the normal [GUI battle setup](../articles/gui-battle-setup.md) first. Local battles are private practice and never affect the rankings.

## Rules for ranked bots

Ranked bots must meet these rules. **Submit or update bot** checks the ones a program can check before anything is sent.

- Use the official Tank Royale Bot API for Java, C#, Python, or TypeScript.
- Run directly from source through the normal Tank Royale booter scripts.
- Depend only on the official Bot API, the runtime dependencies declared by that API, and the platform's standard library. TypeScript's official API requires its declared `ws` runtime peer; the starter includes it and a committed npm lockfile. Other bot libraries remain disallowed.
- Include no compiled programs, archives, generated dependency directories, custom protocol clients, process launchers, or raw socket code.
- If your bot is derived from an existing catalog entry, make a substantial independent contribution to its battle strategy. Moderators may reject a derivative that retains substantially the same strategy without such a contribution, even if its source has been extensively rewritten, reorganized or translated to another language. Cosmetic changes and small parameter adjustments do not qualify when the underlying strategy remains substantially unchanged. Licensed code reuse does not automatically qualify a bot for a separate ranking entry; similar behavior alone is insufficient grounds for rejection of an independently developed bot. See [how moderators assess near-duplicates and reconsider decisions](moderator-guide.md#assess-a-reported-near-duplicate).
- Declare one of the permitted licenses: [MIT](https://choosealicense.com/licenses/mit/), [Apache-2.0](https://choosealicense.com/licenses/apache-2.0/), [BSD-3-Clause](https://choosealicense.com/licenses/bsd-3-clause/), or [GPL-3.0-or-later](https://spdx.org/licenses/GPL-3.0-or-later.html). [Choose a License](https://choosealicense.com/licenses/) gives plain-language summaries and compares common permissions and conditions; [SPDX](https://spdx.org/licenses/) lists the canonical identifiers and license texts.

The [`rumble-bots` contribution guide](https://github.com/robocode-dev/rumble-bots/blob/main/CONTRIBUTING.md) describes submission format, licensing and automated checks.

## Why your source code is public

Every bot in the Rumble is published as source code that every other Robocoder can read. There are five reasons:

- **Safety.** Rumble bots run on community members' computers. Readable source code lets moderators inspect submissions for potentially harmful behavior before those bots are distributed. Source review helps reduce the risk, but it cannot guarantee that a bot is safe; isolation during execution remains important.
- **Originality.** Moderators read the code to judge that a new bot adds something of its own and is not a copy of another Rumble bot. Techniques that are common knowledge, such as those in the [Book of Robocode](https://book.robocode.dev/), are free for everyone to use. What counts is whether the bot as a whole brings something original. The [moderator guide](moderator-guide.md#assess-a-reported-near-duplicate) explains how a reported copy is judged.
- **Nothing gets lost.** All bots live in one place on GitHub, with every published version kept. In the classic RoboRumble and LiteRumble a bot disappears when its download link stops working; here it stays available.
- **Credit for being first.** When you are first with a new technique, it is yours, and the Rumble proves it: the catalog and its history show that your bot was published before anyone else's. If others then copy your technique, you know it is a good one. That is what moves the competition forward, since everyone must bring something new and better to beat the bots already there.
- **Learning and practice.** Anyone can download the Rumble's bots from [**Download bots**](download-bots.md) in the Rumble menu, read them, and test their own bots against them, then see how they all rank on the [live dashboard](https://robocode-dev.github.io/rumble-data/).

This also means competitors can read your strategy and may reuse your code under its license. Consider whether you are comfortable publishing your implementation before submitting a bot.

## Prepare your bot folder

A ranked bot is one folder with its configuration file, a launcher for Unix and one for Windows, and its source:

```text
<BotName>/
├── <BotName>.json
├── <BotName>.sh
├── <BotName>.cmd
└── src/
    └── source files
```

The folder name, the configuration file name and the bot's `name` must match exactly. The configuration file needs a `license` field. The [starter templates](https://github.com/robocode-dev/rumble-bots/tree/main/templates) show a working folder for Java, C#, Python and TypeScript, and the [`rumble-bots` contribution guide](https://github.com/robocode-dev/rumble-bots/blob/main/CONTRIBUTING.md) describes the format in full.

## Step 1: Choose the project

Choose the folder of your bot or team. The folder is only read.

<ThemeImage
  dark-src="/images/gui/dark/rumble-submit-choose.png"
  light-src="/images/gui/light/rumble-submit-choose.png"
  alt="Step 1, choose the project"
/>

The screen shows the bot it found. Press **Check**.

<ThemeImage
  dark-src="/images/gui/dark/rumble-submit-found.png"
  light-src="/images/gui/light/rumble-submit-found.png"
  alt="Step 1 with the bot that was found"
/>

## Step 2: Check the project

If something is wrong, the screen lists each problem with the file, the details and a suggested change. Fix the files and press **Fix and check again**.

<ThemeImage
  dark-src="/images/gui/dark/rumble-submit-problems.png"
  light-src="/images/gui/light/rumble-submit-problems.png"
  alt="The check lists problems and how to fix them"
/>

When the folder passes, press **Review**.

<ThemeImage
  dark-src="/images/gui/dark/rumble-submit-checked.png"
  light-src="/images/gui/light/rumble-submit-checked.png"
  alt="Step 2, the folder passes the checks"
/>

## Step 3: Review what will be published

You see the name, version, language, license and every file that will be published. **Everything in these files becomes public the moment the bot is sent**, and it stays in the history even if the pull request is closed. Tick both boxes to confirm that you understand this and that you have the right to publish the bot, then press **Next**.

<ThemeImage
  dark-src="/images/gui/dark/rumble-submit-review.png"
  light-src="/images/gui/light/rumble-submit-review.png"
  alt="Step 3, review what will be published"
/>

## Step 4: Your copy on GitHub

You send bots from your own copy (a fork) of the Rumble's bot repository. If you have none, press **Open GitHub's page for your copy**, press **Fork** there and come back. The screen finds the copy by itself.

<ThemeImage
  dark-src="/images/gui/dark/rumble-submit-copy.png"
  light-src="/images/gui/light/rumble-submit-copy.png"
  alt="Step 4, your copy on GitHub"
/>

The Rumble also needs its sign-in app to be installed on your copy. The screen opens GitHub's page for this. Choose **Only select repositories** with only your copy. The app is refused when it is installed on all of your repositories.

## Step 5: Send

**Send the bot** opens one pull request from your copy with exactly the files you reviewed. If a pull request for the bot is already waiting, the button reads **Update the pull request**.

## Step 6: Follow the pull request

The screen shows the submission's status. The checks run your bot for one round in an isolated container. First submissions and updates can both merge automatically if they pass the checks and meet GitHub's merge requirements. The App calls in moderators when a submission needs their judgment. If the App requests changes, read the reason, fix the problem, and send the bot again. See [how moderation works](moderator-guide.md).

When the pull request is merged, the bot is added to the catalog. Each new version starts with zero ranked battles. Once your version appears in the Rumble, we encourage you to [contribute battles and prioritize your bot](#help-your-bot-get-ranked) so you can get results sooner.

## Follow your bots

**Rumble > My bots** lists your bots with their version, language and where they stand. **Open** shows a bot, **Update** starts a new version, and a box lets you also see retired bots and closed submissions.

<ThemeImage
  dark-src="/images/gui/dark/rumble-my-bots.png"
  light-src="/images/gui/light/rumble-my-bots.png"
  alt="My bots"
/>

## Submit a TwinDuel team

A TwinDuel team is its own catalog entry. Start from the [JSON-only team template](https://github.com/robocode-dev/rumble-bots/blob/main/templates/team/StarterTeam/StarterTeam.json). Its `teamMembers` field contains exactly two member slots, each identifying an active bot by its full `name version` identity, including an explicit version:

```json
{
  "name": "MyTwinTeam",
  "version": "1.0.0",
  "authors": ["Your name"],
  "license": "Apache-2.0",
  "teamMembers": ["MyFirstBot 1.0.0", "MySecondBot 1.0.0"]
}
```

Put the team under one of the recognized platform folders. Its directory contains only `<TeamName>.json`; it has no source or boot scripts of its own. Both slots may name the same bot for a true twin team. The slots may also name bots written with different Bot API languages, in which case the catalog publishes the team platform as `Mixed`. A team cannot contain another team, and every member must be an active individual bot.

Member versions are part of the published team identity. To use a different member version, update its `teamMembers` entry explicitly. Bump the team's own `version` whenever you change a member bot or its version.

## Ownership, versions, and slots

The first merged PR for a bot or team name reserves that name for your GitHub account. Only that account, or another account registered to the same owner, may submit later versions.

Published source versions are immutable. When the source changes, increase the version in the bot configuration and submit it again. The latest version becomes active; the previous identity and matchups containing it leave the current ranking, while immutable month-end snapshots remain available. See [What happens when a bot gets a new version](rankings.md#what-happens-when-a-bot-gets-a-new-version).

Each owner may have five active catalog entries by default. An individual bot or a TwinDuel team each uses one slot. Updating an existing entry to a new version does not consume another slot.

### One published version per day

People moderate the Rumble's bots, so a bot gets at most one published version per UTC day. Until your version is published, you can send it again as often as you like: the new version replaces the waiting one in the same pull request, and only the last one is moderated. Once a version is published, a pull request for another version of that bot on the same UTC day is refused. The refusal says from when it is checked again, when you close and reopen the pull request or push to it.

Make sure the version is good enough before you send it. Train it against other Rumble bots first, which you can get with [Download bots](download-bots.md), and fix its bugs before you send it.

## From the command line

The `rumble` command line does the same without the desktop program. Download `robocode-tankroyale-rumble-cli-<version>.jar` from the [Tank Royale release](https://github.com/robocode-dev/tank-royale/releases) and run it with `java -jar`.

```shell
rumble bot check <folder>             # check offline, writes nothing
rumble bot send <folder> --dry-run    # everything except sending
rumble bot send <folder> --certify-license
rumble bot status <folder>
```

`--certify-license` states that you, the author, have the right to publish the bot, and that its source becomes public. Sign in first with `rumble login`. Run `rumble bot send --help` for all options.

## Help your bot get ranked

Rankings depend on battles run by volunteers. If nobody runs a ranked battle involving your bot, it will have no results. Other contributors can run those battles, and you can help by contributing computing time yourself.

Once your version appears in the Rumble, open **Rumble > Contribute battles**, choose **Prefer my chosen bots**, select your bot, and start a session. The client runs ranked battles and sends the results. Follow the [battle contribution guide](client-guide.md) for setup and the container option.

Results appear on the dashboard after they are accepted and the rankings are published. See [when the dashboard updates](rankings.md#when-the-dashboard-updates).
