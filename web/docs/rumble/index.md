# Tank Royale Rumble

Writing a bot is one thing. Finding out how good it really is takes a lot of battles against a lot of opponents.

Tank Royale Rumble is the community-run ranked competition for Robocode Tank Royale. It follows the tradition of RoboRumble and LiteRumble from classic Robocode: submit your bot, let it fight across the shared ladder, study the results, and come back with a better one. **Get in the game! Build the best, destroy the rest!**

## Play ranked from the GUI

You play ranked directly from the Tank Royale desktop program. The **Rumble** menu takes you through everything: sign in with GitHub, submit your bot, download other bots to practise against, run ranked battles on your computer, and follow your results.

<ThemeImage
  dark-src="/images/gui/dark/rumble-menu.png"
  light-src="/images/gui/light/rumble-menu.png"
  alt="The Rumble menu in the Tank Royale GUI"
/>

Start with [the Rumble in the GUI](gui.md). [Get the latest release](../articles/installation.md) if you do not have it yet.

> **Public Beta.** The Rumble is open to everyone and its rankings are real, but it is still being finished. If something is confusing or broken, please [tell us in the Rumble feedback form](https://github.com/robocode-dev/tank-royale/issues/new?template=rumble_feedback.yml). Never paste a GitHub token, a sign-in code, the `signin.bin` file or any other secret there.

## Choose how you want to participate

| I want to... | Start here |
|--------------|------------|
| Sign in and see what the menu offers | [The Rumble in the GUI](gui.md) |
| Enter my bot in the rankings | [Submit a bot](bot-author-guide.md) |
| Practise against other people's bots | [Download bots](download-bots.md) |
| Donate computer time and run ranked battles | [Contribute battles](client-guide.md) |
| See which bots are winning | [Open the live dashboard](https://robocode-dev.github.io/rumble-data/) |
| Understand APS and ranking history | [Read how rankings work](rankings.md) |
| Help review submissions and keep the competition fair | [Moderate the Rumble](moderator-guide.md) |

You can submit a bot without running battles, and you can run battles without owning a bot.

## The Rumble loop

1. Build a bot with one of the official Tank Royale Bot APIs.
2. Submit its source code to the reviewed, public Rumble bot catalog. [Why source code is public](bot-author-guide.md#why-your-source-code-is-public).
3. Community members run ranked battles on their own computers, and the results are sent to the Rumble.
4. The dashboard combines the accepted results into rankings.
5. Learn from the results, improve your bot, and submit a new version.

The rankings depend on contributed battles. Submitting a bot does not start battles on a central server, so volunteers must run sessions to produce new results. [Contribute battles](client-guide.md) to help your bot, and everyone else's, get ranked.

## Ranked game types

Each game type has its own leaderboard.

| Game type | What fights | Rounds | Battlefield |
|-----------|-------------|--------|-------------|
| **1v1** | Two individual bots | 35 | 800 x 600 |
| **TwinDuel** | Two teams with two bots on each team | 75 | 800 x 800 |
| **Melee** | Ten individual bots at once | 35 | 1000 x 1000 |

TwinDuel is the classic twin-team format, not a general team category. Mini, micro, nano, and other code-size classes from classic Robocode are not part of the Tank Royale Rumble because source-size limits do not compare cleanly across Java, C#, Python, and TypeScript.

## How the system works

The Rumble has three public GitHub repositories:

- [`rumble-bots`](https://github.com/robocode-dev/rumble-bots) is the reviewed, source-only bot catalog.
- [`rumble-client`](https://github.com/robocode-dev/rumble-client) is the container client for running battles kept away from your files.
- [`rumble-data`](https://github.com/robocode-dev/rumble-data) accepts results, calculates the rankings, and publishes the dashboard.

There is no central battle server. The desktop program, the `rumble` command line and the container client download the same pinned bot catalog and game settings, run battles locally, and send completed results through GitHub issues. Automation validates each result before it becomes part of the ranking data. The raw accepted results remain in Git, so the leaderboard can be rebuilt and checked by anyone.

### Catalog

The catalog is the list of bots and TwinDuel teams allowed in ranked battles. Every entry has an owner, a version, and a hash of its reviewed source. A new source version is a new ranked identity; only the latest active version appears on the current leaderboard.

### Matchups and samples

A matchup is a set of opponents that fought each other. One completed battle is one sample of that matchup. The client prefers new and under-sampled matchups, which helps new bots receive a meaningful rank and keeps older rankings fresh.

### Rankings and APS

The main ranking number is APS, or Average Percentage Score. Rumble first averages repeated battles within each exact participant matchup, then gives every distinct matchup equal weight in the final average. [Read the ranking guide](rankings.md) for the precise formula, an uneven-sample example, and the eligibility rules.

A new active bot version starts at APS 0 with no battle samples. Its superseded version and every matchup containing that old identity stop affecting the current ranking. When a game-observable engine change starts a new behavior version, the current leaderboard likewise uses only results from the new epoch. Immutable month-end snapshots preserve earlier published rankings.

## When rankings update

An incoming result submission starts the ingestion workflow as soon as GitHub applies its `result-submission` label. A scheduled sweep also runs at 17 and 47 minutes past every UTC hour in case an event was delayed. Accepted results regenerate the leaderboard, and changed ranking data explicitly requests a dashboard deployment. An hourly Pages reconciliation repairs a missed deployment without republishing an unchanged site.

The bot catalog is checked at 23 minutes past every UTC hour. An unchanged catalog stops without aggregation or a catalog-driven deployment; a month-end snapshot can still make that run publish history. A newly merged bot or version normally reaches the dashboard after a changed check, then waits for clients to produce its first ranked battles. The dashboard timestamp reports when ranking data changed, not when automation last ran.
