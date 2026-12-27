---
id: CAP-029
type: capability
goal: G-001
status: draft
links: [G-001, ADR-003, ADR-008, ADR-042, ADR-068]
title: Turning the body, gun and radar
---

# CAP-029 — Turning the body, gun and radar

The body carries the gun, and the gun carries the radar. Each has a motor with a highest turn rate, and turns by what it is carried plus what its motor turns. A bot can make the gun and radar independent of the parts below them. Their motors then turn against those parts, and this uses up what they can turn. The Bot APIs tell a bot how much is left of a turn it has asked for, without counting what a part was carried.
