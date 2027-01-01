---
id: CAP-036
type: capability
goal: G-001
status: draft
links: [G-001, P-009, ADR-067, CAP-001, CAP-027]
title: Battle command line
---

# CAP-036 — Battle command line

Let a person, a script or an agent run battles with commands that each end at once: start a battle between the bots in some folders, ask how it goes, stop it, and fetch its result. Every command answers with one JSON document and a stable exit code, so nothing has to be read off a screen.

A [local service](../../decisions/ADR-067-local-service-owns-battles-for-browser-and-command-line.md) owns the battle, because a command that has ended cannot. The first command starts the service in the background, and it ends by itself when it has had nothing to do for some minutes. The battle itself always runs on a Tank Royale server, which the service starts together with the bots.

The result says what ran: each bot's folder and a hash of its files, which for a team includes the files of its members, the Tank Royale version, the engine behavior version and the complete battle setup. An experiment can therefore be repeated and compared.

One battle runs at a time. Only bot folders can take part. A bot that somebody else has connected is never chosen and never stopped.

The command line is experimental. Its commands and answers can change in a later release.
