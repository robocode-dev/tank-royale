---
id: CAP-034
type: capability
goal: G-001
status: draft
links: [G-001, ADR-042, CAP-019]
title: Stale rounds
---

# CAP-034 — Stale rounds

A round where nothing happens must end, so that a tournament or the Rumble does not wait for bots that are passive, stuck or disabled. When no bullet has hit a bot for a number of turns, which the game's rules set and which is 450 by default, every bot loses energy in each turn. If no bot is able to fight any more, and no bullet is in the air, the round ends at once.
