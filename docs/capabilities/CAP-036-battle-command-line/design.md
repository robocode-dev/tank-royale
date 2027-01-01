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

The service has to outlive the command that started it, also when the terminal is closed or an agent's tool kills the process group of the command. On Windows a started program is apart already. On Linux the service is started through `setsid`, and where that is missing through `nohup`, which survives a closed terminal but not a killed process group. macOS has no `setsid` command.

The service ends when it has had no battle and no request for ten minutes. The last battle that ended is kept in `last-battle.json`, so the status and the result are answered from the file when no service runs.

A request is let in only when it names `127.0.0.1` or `localhost` with the service's port as its host, has no `Origin` header, and carries the key. A program that runs as the same user can read the key, so it is not kept out.

## The battle

`Battles` owns one battle at a time. For each battle it creates a Battle Runner with an embedded server, so every battle has a server of its own with fresh secrets, and the server is gone when the battle is over. That costs about a second for each battle.

The state of a battle changes to ended, stopped or failed only after its bots and its server have been stopped. A command that sees one of these states can rely on nothing being left.

The server sends scores when a round ends and not during it. The standings in the status are therefore those of the last round that ended.

The booter stops its bots when the service closes its input, which also happens when the service is killed. A thread watches the booter during a battle. If the booter ends, the service stops the bots by their process numbers, stops the battle and marks it as failed.

The booter writes the error lines of all its bots to one stream without saying which bot wrote a line. The problem of a battle that did not start therefore carries the last lines from all the bots.

## The hash of a bot

The hash is the one the Rumble uses for a bot. Files a build or a run leaves behind, such as `bin` and `obj`, are left out, so a bot that has run is not taken for a changed bot.
