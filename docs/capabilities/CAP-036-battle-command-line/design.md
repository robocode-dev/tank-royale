---
id: CAP-036-design
type: design
status: draft
links: [CAP-036]
title: Design notes for CAP-036 (battle command line)
---

# CAP-036 design

The module `cli` builds one jar that holds the commands and the service. The jar carries the Battle Runner, and with it the server and the booter.

## The service

`battle start` looks for a running service and starts one when there is none: the same jar with the hidden command `service`. The service listens on `127.0.0.1` on a free port and writes its port, a random key and its process number to `service.json` in the folder `cli` of the player's Tank Royale folder. The other commands read that file. A lock on `service.lock` keeps a second service out. `TANK_ROYALE_CLI_HOME` names another folder, which the tests use to stay apart.

The service has to outlive the command that started it, also when the terminal is closed or an agent's tool kills the process group of the command. On Windows the service is started with `javaw`, which has no console, so a closed console window does not reach it. In a trial on Windows 11 the service still ran after the console host of the window the command was run in had been killed. A person closing the window by hand has not been tried. On Linux the service is started through `setsid`, and where that is missing through `nohup`, which survives a closed terminal but not a killed process group. macOS has no `setsid` command.

The service ends when it has had no battle and no request for ten minutes. The last battle that ended is kept in `last-battle.json`, so the status and the result are answered from the file when no service runs.

A request is let in only when it names `127.0.0.1` or `localhost` with the service's port as its host, has no `Origin` header, and carries the key. A program that runs as the same user can read the key, so it is not kept out.

## The answers

`battle-answer.schema.json` in the jar describes the one document every command writes. The tests check every answer of a real command against it, with a small checker of their own, because the project has no library for JSON Schema. The schema allows no member it does not describe, so a new member has to be added to it.

## The battle

`Battles` owns one battle at a time. For each battle it creates a Battle Runner with an embedded server, so every battle has a server of its own with fresh secrets, and the server is gone when the battle is over. That costs about a second for each battle.

The state of a battle changes to ended, stopped or failed only after its bots and its server have been stopped. A command that sees one of these states can rely on nothing being left.

The server sends scores when a round ends and not during it. The standings in the status are therefore those of the last round that ended.

The Battle Runner sends the turns per second of the setup to the server when the battle has started. The server does not take the speed from the setup by itself.

The booter stops its bots when the service closes its input, which also happens when the service is killed. The server does the same, because the Battle Runner starts it with `-Drobocode.exitWhenInputCloses=true`. A server that is started any other way keeps running when its input closes, since a server that is started by hand or in a container often has no input at all. A thread watches the booter during a battle. If the booter ends, the service stops the bots by their process numbers, stops the battle and marks it as failed.

The booter writes the error lines of all its bots to one stream without saying which bot wrote a line. The problem of a battle that did not start therefore carries the last lines from all the bots.

## Watching in a browser

The service hands out the [web client](../CAP-027-web-client/README.md), which the jar carries, and speaks the part of the Swing client's page protocol that a live battle needs: `GET /session` tells the page the server of the running battle and its secret, and `POST /show` always lets the page show the battle. The [design of the web client](../CAP-027-web-client/design.md) describes the protocol. Recordings are not offered.

Every battle has a key of its own for the page, which is after the `#` in the address that the status gives while the battle runs. It is another key than the one of the commands, because an address is easily copied. The address of one battle opens nothing when that battle is over, and the page of one battle is told nothing of the next. The requests of the commands are refused when they come from a web page, also from this one, so the page cannot use the service to start or stop a battle. The page is given the secret of the battle's server, though, and the server has one secret for watching and controlling. Whoever has the address of the page can therefore control that one battle on its server, which also listens on the network and not only on this computer. That lasts until the battle is over, when its server is gone.

`scripts/check-command-line.mjs` in `web-ui/client` starts a battle with the built jar and opens the address in a real browser.

## The hash of a bot

The hash is the one the Rumble uses for a bot. For a team it also covers the folders of its members, each under the name of its folder, because the team's own folder holds little more than their names. Files a build or a run leaves behind, such as `bin` and `obj`, are left out, so a bot that has run is not taken for a changed bot.
