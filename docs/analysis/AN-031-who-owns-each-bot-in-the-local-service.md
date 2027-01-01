---
id: AN-031
type: analysis
status: active
links: [P-009, ADR-067, AN-029, CAP-001]
carried-by: [ADR-067]
title: Who owns each bot when a local service runs a battle
---

# Who owns each bot when a local service runs a battle

Should the booter coordinate a battle session itself, or should a separate session owner use the booter to launch bots? The maintainer choosing the shape of the [local service for the browser and the command line](../decisions/ADR-067-local-service-owns-battles-for-browser-and-command-line.md) uses the answer.

## Finding

A separate owner with the booter as its child process is the recommended shape. Both shapes kept the independent bot and cleaned up the launched one in every ordinary start, cancellation and finish. They differed when the owner was killed: the separate booter noticed that its owner was gone and stopped the launched bot, while the combined process left the bot running with nobody to stop it.

The separate shape is also how the Battle Runner works today, so the service can be built on it. Two things must be added to what the Battle Runner does:

- It must accept a bot that is already connected, chosen by its address, beside the folders it launches.
- It must recognise its own bots by the process that holds the connection. A bot's name and its arrival after the launch are not enough, because a stranger with the same name was picked in the trial.

In both shapes the battle ran on the server. The service started and stopped programs and sent the server the commands to start and stop the battle.

## Evidence boundary

Prepared environment: Windows 11, Java 17.0.17, Node.js 26.12, Microsoft Edge 159 run headless, and the server, booter and Java sample bots built from `6a3456faa`. Ubuntu 24.04 under WSL 2 called as the other machine. It has its own network address but runs on the same computer.

The [trial code](AN-031-trial/run-trial.mjs) is kept so the trial can be repeated. It is not product code. The [trial service](AN-031-trial/SessionTrial.java) has one session and two launchers: the booter's own process manager inside the service, or the unchanged booter as a child process. Both shapes ran at the same time on servers of their own. The whole trial ran twice with the same result.

Only Java bots were launched, and no teams. Linux and macOS were not tried. The Battle Runner itself was not run; its rule for recognising bots was read in the source and copied in a simpler form.

## Results

Corners was started by the trial as the independent bot, and Fire was launched by the service. A script acted as the agent and a page in Edge as the browser client.

| Situation | Booter coordinates | Separate owner |
|---|---|---|
| The agent starts, the page cancels before the launched bot has connected | Launched bot gone, independent bot still connected | Same |
| The page starts, the agent cancels during play | Launched bot gone, independent bot still connected | Same |
| A second start while a battle runs | Refused | Same |
| The same bot chosen once as connected and once as a folder, played to the end | Two copies and two results, then only the independent copy | Same |
| Asking the service to stop the independent bot | Refused | Same |
| Asking the booter to stop the independent bot | The booter does not know it and leaves it alone | Same |
| A stranger with the launched bot's name connects during startup | Name and arrival pick the stranger, the process picks the right bot, the stranger survives | Same |
| The owner is killed during play | **Launched bot left running** | Launched bot gone |
| The booter is killed during play, the owner lives | Does not apply | **Launched bot left running**, and the service still says that the battle runs |

The independent bot survived every situation. No duplicate appeared unless the same bot was asked for twice.

The agent and the page had the same rights: each could cancel what the other had started.

### Requests from elsewhere

| Request | Answer |
|---|---|
| A page from another address, with a script and with a form | Refused, nothing started |
| A foreign host name that points to this computer | Refused |
| The computer's own network address | No connection, while a server open to all got through |
| The other machine | No connection, while a server open to all got through |
| A foreign page that opens a connection to the game server without the secret | The server answers with its greeting, then closes the connection because the secret is wrong |

The service listened on the loopback address only and checked the host name and origin of every request. The browser sent the foreign requests, so these checks are necessary. Loopback alone does not keep a web page out.

## What this means for the service

- **Start the server with secrets.** The server does not check where a page comes from, as its source shows. A server without secrets, which is the default when it is started by hand, would let any web page the player visits control it. The Battle Runner already makes secrets for the servers it starts.
- **Watch the booter.** If the booter dies, the owner must report it, end the battle and stop the bots whose process numbers it knows.
- **Look up the connection's process on each system.** The trial read it from `netstat` on Windows. Linux and macOS need their own way, which is not tried. It only works for bots on the same computer.
- **Any program on the computer can use the service.** The checks stop web pages and other machines. They do not stop a bot, which is also a local program. Whether that needs a secret of its own is open.

## Rejected

Extending the booter to coordinate the battle gives one process less. It also gives the booter a connection to the server and a web address, which it does not have today, and it loses the cleanup when the owner is killed. Nothing in the trial spoke for it.
