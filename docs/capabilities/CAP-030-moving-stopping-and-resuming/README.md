---
id: CAP-030
type: capability
goal: G-001
status: draft
links: [G-001, ADR-008, ADR-038]
title: Moving, stopping and resuming
---

# CAP-030 — Moving, stopping and resuming

A bot moves by asking for a speed or for a distance. The server changes its speed a little each turn, and the Bot APIs tell the bot how much is left of the distance. A bot can stop everything it does, stand still, and later take up what it was doing.
