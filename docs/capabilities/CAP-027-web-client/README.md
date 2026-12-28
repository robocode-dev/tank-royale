---
id: CAP-027
type: capability
goal: G-001
status: draft
links: [G-001, P-009, ADR-065, ADR-066]
title: Web client
---

# CAP-027 — Web client

Let a player watch live and recorded battles in 3D in the browser. The player opens the page from the Swing client, and the page follows the battle on the server the Swing client uses. The battle can be seen from above, from the side and from behind one bot, and it looks and sounds as [decided for the web client](../../decisions/ADR-066-web-battle-view-renders-in-3d.md).

The battle is shown in one place at a time. While the browser shows it, the Swing client neither draws it nor plays its sounds, and the player can take it back with one click. Everything else in the Swing client works as before, except that the page controls a recording it shows.

A recording that is played in the Swing client moves to the page in the same way and goes on from the same turn. The player can also open a recording on the page and play it, with a timeline over all its rounds. The page then reads the file itself, so neither a server nor the Swing client is needed.

The player can open the consoles of up to three bots beside the battle. Each one shows what the bot writes, the events that concern it and its properties, in a live battle from when the page last connected to the server and in a recording up to the turn that is shown.

The web client is experimental, which the page and the Swing client's menu say. Both have a link to a form on GitHub where players tell which client they prefer and what they miss. The page can change or be removed until the maintainer has decided from the answers whether to go on.

The web client cannot yet show a bot's debug graphics, and it cannot control a live battle. The [plan](../../plans/P-009-web-first-battles.md) says what comes next.
