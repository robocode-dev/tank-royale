# Running Battles from the Command Line

::: warning Experimental
The command line is new in version 1.9.0. Its commands and answers can change in a later release.
:::

With `robocode-tankroyale-cli` you start a battle, follow it, stop it and fetch its result with commands that each end at once. Every command answers with one JSON document and an exit code, so a script or an AI agent can use it without reading a screen.

You need Java 11 or newer. Download `robocode-tankroyale-cli-x.y.z.jar` from the [releases](https://github.com/robocode-dev/tank-royale/releases). The jar contains the server and the booter, so nothing else is needed besides your bots.

The examples below use `cli` for `java -jar robocode-tankroyale-cli-x.y.z.jar`.

## The commands

| Command | What it does |
|---|---|
| `cli battle start <bot folder> <bot folder> ...` | Starts a battle between the bots in the folders. It answers when the battle has started or could not start. |
| `cli battle status` | Tells the state of the battle, its round and turn, who takes part and the standings. |
| `cli battle stop` | Ends the battle and stops its bots. |
| `cli battle result` | Gives the result of the last battle. With `--wait` it answers when the battle has ended. |

A bot folder is the same kind of folder the GUI and the [booter](booter.md) use, for example one of the sample bots. Name one folder for each bot or team.

One battle runs at a time. The battle goes on after `battle start` has ended, also when you close the terminal.

### Starting a battle

```
cli battle start --game-type 1v1 --rounds 10 bots/Corners bots/Fire
```

| Option | Meaning |
|---|---|
| `--game-type` | `classic` (the default), `melee`, `1v1`, `twinduel` or `custom` |
| `--rounds` | The number of rounds |
| `--tps` | Turns per second, 1 or more. Without it, or with -1, the battle runs as fast as it can. Use 30 to watch it. |
| `--connect-timeout` | How many seconds to wait for the bots to connect. The default is 30. |
| `--arena-width`, `--arena-height`, `--gun-cooling-rate`, `--max-inactivity-turns`, `--turn-timeout-micros`, `--first-turn-timeout-micros`, `--ready-timeout-micros`, `--min-participants`, `--max-participants` | Change one setting of the game type |

If a bot does not connect, the answer names it under `problem` and has the last lines the bots wrote as errors. The bots that did start are stopped.

### Following a battle

`cli battle status` answers like this, shortened here:

```json
{
    "schemaVersion": 1,
    "command": "battle status",
    "outcome": "status",
    "battle": {
        "state": "running",
        "round": 3,
        "rounds": 10,
        "turn": 212,
        "participants": [
            { "name": "Corners", "version": "1.0", "folder": "/home/me/bots/Corners", "hash": "sha256:52e8...", "team": false }
        ],
        "standings": {
            "afterRound": 2,
            "rows": [
                { "rank": 1, "name": "Corners", "version": "1.0", "totalScore": 451 }
            ]
        },
        "watch": { "url": "http://127.0.0.1:50123/?version=1.9.0#..." }
    }
}
```

The jar contains a JSON Schema of the answers, [`battle-answer.schema.json`](https://github.com/robocode-dev/tank-royale/blob/main/cli/src/main/resources/battle-answer.schema.json), which describes every member.

The state is `starting`, `running`, `ended`, `stopped` or `failed`. The standings are those from the end of the last round, because the server counts the scores when a round ends. They are empty during the first round.

### Fetching the result

```
cli battle result --wait
```

The result has the rank and scores of every participant under `results`. It also says what ran, so that you can repeat and compare a battle:

- each bot's name, version, folder and a hash of the files in the folder
- the Tank Royale version and the version of the game rules
- the complete battle setup

The hash changes when a file of the bot changes. For a team it also covers the files of its members. Files that a build leaves behind, such as `bin` and `obj`, are not part of it.

Without `--wait` the command answers at once, with exit code 4 if the battle still runs. `--timeout <seconds>` limits how long `--wait` waits.

## Watching the battle in a browser

While a battle runs, `battle status` gives an address under `watch`. Open it in a browser on the same computer to see the battle in 3D in the [web client](gui-battle-view.md#watching-in-the-browser). Start the battle with `--tps 30` to see it at normal speed.

The address ends with a key. Only a page that has the key is told which server the battle runs on. Keep the address to yourself: whoever has it can also control that battle until it is over. Every battle gets a new address.

## Exit codes

| Code | Meaning |
|---|---|
| 0 | Done |
| 1 | Failed. The answer says why. `battle result` also ends with 1 for a battle that was stopped or failed. |
| 2 | Refused or bad input, for example a second `battle start` while a battle runs |
| 4 | Not finished. Run the same command again. |

## How it works

A command that has ended cannot keep a battle going. `battle start` therefore starts a small service in the background, which starts a Tank Royale server and the bots and owns the battle. The other commands talk to the service. The battle itself always runs on the server.

- The service ends by itself when it has had no battle and no command for ten minutes. The result of the last battle is kept in a file, so `battle result` still works.
- Every battle gets a server of its own with new secrets. The server and the bots are stopped when the battle is over, also when the service is killed.
- The service listens on your own computer only. It needs a key that it writes to a file in your [user data folder](user-data-locations.md), under `cli`. Web pages and other computers cannot use it.
- Set the environment variable `TANK_ROYALE_CLI_HOME` to use another folder, for example to run two battles at the same time with a service each.

On macOS, and on a Linux system without the `setsid` command, the service survives a closed terminal. It does not survive a tool that kills the whole process group of the command that started it.

## What it cannot do yet

- Only bots in folders can take part. A bot that you have started yourself and that is already connected to a server cannot be chosen.
- A battle cannot be paused or stepped from the command line.
- The service always starts its own server. It cannot use a server that already runs.
