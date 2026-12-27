---
id: CAP-031
type: capability
goal: G-001
status: draft
links: [G-001, ADR-014]
title: Secrets of the local server
---

# CAP-031 — Secrets of the local server

Let a player who starts battles on their own computer decide who else may join. When the player has turned on the [secrets of the local server](../../decisions/ADR-014-two-tier-authentication.md), the Server Options of the Swing client show them, so that they can be given to others, and can replace them if the wrong person has seen one.

There are two secrets. The bot secret lets bots join. The controller secret also gives control of the battles, so it is for fewer people. The secrets of a remote server belong to that server and are not part of this.
