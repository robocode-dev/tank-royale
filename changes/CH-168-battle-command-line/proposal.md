---
id: CH-168
type: change
status: open
links: [P-009, M-046, G-001, ADR-067, AN-031, CAP-001]
title: Run battles from the command line
---

Today a battle is started from the Swing client or from a program written against the Battle Runner. A script or an agent has neither: it needs commands that start a battle, ask how it goes, stop it and fetch the result, each of which ends at once. This change adds that command line and the local service behind it. It is the step of the [web client and command line plan](../../docs/plans/P-009-web-first-battles.md) that runs battles from the command line.

The battle always runs on a Tank Royale server. The service only starts the server and the bots and sends the server its commands.

## What the player gets

A new program with four commands. Every command answers with one JSON document and a stable exit code.

| Command | What it does |
|---|---|
| `battle start` | Takes bot folders and a game type, with the same settings as the Battle Runner. It answers when the battle has started or could not start. |
| `battle status` | Tells whether a battle is starting, running, ended, stopped or failed, which round and turn it has reached, who takes part, the standings, and the address for watching it in a browser. |
| `battle stop` | Ends the battle and stops the bots the service started. |
| `battle result` | Gives the result of the last battle. With `--wait` it answers when the battle has ended. |

- **Standings while it runs.** `battle status` has each participant's rank and scores as they were when the last round ended, in the same form as the result. The server sends the scores at the end of each round and not during it, so the standings are empty in the first round. There is no command of its own for them.
- **One battle at a time.** A second `battle start` is refused while a battle runs.
- **What ran is in the result.** For each bot the result has its name, version, folder and a hash of the folder's files. It also has the Tank Royale version, the engine behavior version and the complete battle setup.
- **A failure says why.** When a bot does not connect, the answer names the bot and carries the last lines the bots wrote as errors, so a learner can see what is wrong without help.
- **Exit codes** follow the Rumble command line: 0 done, 1 failed, 2 refused, 4 not finished.
- **Watching.** The service hands out the web client, so the address from `battle status` shows the running battle in a browser.

## How it works

The shape is the one [the maintainer approved](../../docs/decisions/ADR-067-local-service-owns-battles-for-browser-and-command-line.md) after the [trial of who owns each bot](../../docs/analysis/AN-031-who-owns-each-bot-in-the-local-service.md).

- `battle start` starts the service in the background when none runs. The service is a program of its own, built on the Battle Runner, and runs the booter as a child process. The other commands find it through a file in the player's Tank Royale folder with its port and a random key.
- The service starts its own server with secrets it makes itself. It listens on this computer only, refuses requests that do not name it as their host or that come from a foreign web page, and requires the key.
- A command that is interrupted leaves the battle alone, because the service owns it. If the service is killed, the booter stops the bots. If the booter dies, the service ends the battle as failed and stops the bots it knows. The server that the Battle Runner starts is told to end when its input closes, so it also ends when the service is killed. A server that is started any other way stays as before.
- Three faults in the Battle Runner were found on the way and are corrected, because the command line depends on them: the speed of a setup was never sent to the server, the server outlived a killed owner, and a bot without a bot file was left out of a battle with a bot that has one.
- The result is also written to a file, so it can be fetched after the service has ended. The service ends by itself when it has had no battle for some minutes.

## Name and release

The module is `cli` and builds `robocode-tankroyale-cli-<version>.jar`. It ships in release 1.9.0, marked as experimental like the web client, with a page on the website. The maintainer decided both on 2027-01-01.

## Not in this change

- **Bots that are already connected.** Only folders can take part. A bot somebody else started is never chosen and never stopped. The decision leaves open how the service knows its own bots, so a bot with the same name that connects while the service waits can be taken for the launched one, as the trial showed. That is recorded as a known limit. Choosing a connected bot comes with starting battles from the browser, as the maintainer agreed.
- Pause, resume, stepping and speed. They come with the web client.
- An existing or remote server. The service always starts its own.
- Starting a battle from the browser, and the tool for agents, which are later steps of the plan.

## How it is checked

- Tests that run the real commands as separate processes against a real server and the Java sample bots: start, status, stop and result, a second start, a bot that fails to start, and each exit code.
- Tests that kill the service and the booter during a battle and look for bots that are left.
- Tests of the refusals: a wrong key, a foreign host name and a foreign origin.
- The result is checked against a schema, and the hash of a bot folder changes when a file in it changes.
- The tests run on Windows here and on Linux and macOS in the hosted checks. Watching in a browser is tried with the browser check the web client already has.

## What could go wrong

- **Assumption most likely to fail:** that a service started by a command keeps running after the command and its terminal are gone, on Windows, Linux and macOS, without anything being installed. It was tried first, on 2027-01-01. On Windows the service outlived the command, its console and a killed process tree. On Linux it only did so when it was started through `setsid`. macOS is not tried and has no `setsid` command, so the way to start the service there is found in the hosted checks. If there is none, the service on macOS ends when the process group of the caller is killed, and the guide says so.
- **Alternative:** no background service. `battle start` keeps running as the owner until the battle ends, and the other commands talk to it. That is simpler and leaves nothing behind, but the caller must keep a command running, which an agent that works in separate commands cannot do well. The approved decision asks for an owner that outlives the command.
- **It could pass every check and still fail a learner** if the JSON is complete but a person cannot see why a battle did not start. The failure answer therefore carries the bot's own error lines, and a test reads them for a bot that is broken on purpose.
