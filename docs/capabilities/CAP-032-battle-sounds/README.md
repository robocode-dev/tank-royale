---
id: CAP-032
type: capability
goal: G-001
status: draft
links: [G-001, ADR-066, CAP-027]
title: Battle sounds
---

# CAP-032 — Battle sounds

Let a player hear the battle without installing anything. Six events have a sound: a bot fires, a bullet hits a bot, two bullets hit each other, a bot hits a wall, two bots hit each other, and a bot is destroyed. The Swing client and the [web client](../CAP-027-web-client/README.md) use the same files and are equally loud at the same volume.

The player can turn the sound off and set the volume in the Swing client, and the page starts with the same setting. The Swing client plays the player's own WAV files instead of the built-in ones where there are any.
