---
id: CAP-027
type: capability
goal: G-001
status: draft
links: [G-001, P-009, ADR-065, ADR-066]
title: Web client
---

# CAP-027 — Web client

Let a player watch a live battle in 3D in the browser. The player opens the page from the Swing client, and the page follows the battle on the server the Swing client uses. The battle can be seen from above, from the side and from behind one bot, and it looks and sounds as [decided for the web client](../../decisions/ADR-066-web-battle-view-renders-in-3d.md).

The battle is shown in one place at a time. While the browser shows it, the Swing client neither draws it nor plays its sounds, and the player can take it back with one click. Everything else in the Swing client works as before.

The web client cannot yet show recorded battles, a bot's console or debug graphics, and it cannot control a battle. The [plan](../../plans/P-009-web-client-and-command-line.md) says what comes next.
