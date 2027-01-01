---
id: ADR-067
type: decision
status: verified
links: [VIS-001, P-009, ADR-065, CAP-001, AN-029, AN-031]
title: A local service owns battles for the browser and the command line
author: agent
accepted-by: Flemming N. Larsen (2027-01-01, Claude Code conversation)
---

# ADR-067: A local service owns battles for the browser and the command line

## Context

A browser cannot start a server or bot programs, search bot folders or save recordings on the player's machine. An agent that works through a command line needs to start a battle, ask about it and stop it with separate commands, and a command that has ended cannot keep a battle alive. The [battle control analysis](../analysis/AN-029-battle-api-and-hosted-bots.md) found the same need for a lasting owner of a battle session. The [Battle Runner](../capabilities/CAP-001-battle-runner/README.md) and the booter already start servers and bots.

## Decision

A local service starts the server and the bots, finds bot folders, stores recordings and owns the battles it starts. It is built on the existing Battle Runner and booter. The service is a program of its own and runs the booter as a child process that starts and stops the bots, as the Battle Runner does. The booter does not coordinate battles. In a [trial of both shapes](../analysis/AN-031-who-owns-each-bot-in-the-local-service.md), only this one stopped the launched bots when the owner of the battle was killed. The web client and a new command line use the same operations of the service.

The command line gives structured JSON output and stable exit codes, so scripts and agents can use it without reading a screen. An MCP tool may later be added on top of the same operations.

The service does not carry the live battle. Clients still connect directly to the server to watch and control it. The service is not needed to watch a battle on a server that is already running.

Because the service starts programs, it accepts connections from the same machine only, and it refuses requests from web pages it did not serve itself.

## Consequences

The service must know which bots it started, so that ending a battle stops those and leaves bots started by others running. A name is not enough to know them by, because a bot somebody else started can have the same name. How the service knows its own bots is not decided. It must also notice when the booter ends, and then stop the bots it started. A remote server can start bots only where such a service runs beside it, and opening the service to other machines needs a separate decision. The existing GUI command line, which presses buttons in the Swing client, remains a test tool.
