---
id: ADR-065
type: decision
status: inferred
links: [VIS-001, P-009, ADR-007, ADR-014, ADR-021, ADR-023, C-004, CAP-006]
title: Tank Royale gets an official web client with the same rights as the Swing client
author: agent
accepted-by: []
supersedes: [ADR-062, ADR-063]
---

# ADR-065: Tank Royale gets an official web client with the same rights as the Swing client

## Context

The WebSocket protocol was designed so that anyone can write a user interface for Tank Royale, and the [Swing client](ADR-021-java-swing-gui-reference-implementation.md) is a reference implementation and not a privileged one. A web client can show battles in ways Swing cannot easily match, and it can reach a server on another machine. A separate next-generation product would give a solo maintainer two platforms to support, although a new client needs no break with existing bots, the physics or the protocol.

## Decision

Tank Royale gets an official web client, written in TypeScript as a single-page application. It lives in this repository as its own module and is built to static files. There is no separate Robocode 2 product or repository.

The web client connects directly to a server as an observer and controller, over the [same protocol](../capabilities/CAP-006-protocol/README.md) and with the same rights as the Swing client. It does not depend on the Swing client. It starts as a battle view and is meant to grow until it covers what the Swing client does, or more. It may arrange those tasks differently and does not copy the Swing dialogs.

The server may be local or remote. The client accepts both `ws` and `wss` addresses. Encryption for a remote server is provided by a proxy in front of the server, so the protocol and the server stay unchanged.

The static files are packed in the GUI jar at first. When the web client can stand alone, they ship in a jar of their own together with the server, the booter, the recorder and the command line, without Swing. That jar runs on every supported system with Java installed. Installers for each system include Java.

The Swing client remains supported. Its future is decided separately, from what players use.

## Consequences

The [platform scope decision](ADR-023-robocode-tank-royale-platform-scope.md) lists the Swing client as the client of the core platform and places other implementations outside this repository. This decision adds the web client to the core, and other implementations are still developed outside it. Two official clients have to be maintained while both exist.

The promise that [physics stay stable and released bots keep working](../constraints/C-004-stable-physics-and-backward-compatibility.md) applies in full. The [shared secret for observers and controllers](ADR-014-two-tier-authentication.md) means that anyone who can watch a protected battle can also control it. That is acceptable on one machine and has to be settled before a battle is shared with others.
