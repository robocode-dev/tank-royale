---
id: CAP-028
type: capability
goal: G-001
status: draft
links: [G-001, ADR-003, ADR-008, ADR-042]
title: Firing the gun
---

# CAP-028 — Firing the gun

A bot asks for a shot with a firepower, and pays for the shot it gets. The firepower is limited to between 0.1 and 3 in one way everywhere: in the server and in the Java, .NET, Python and TypeScript Bot APIs. The time to the next shot follows Classic Robocode, where the gun also cools in the turn it fires.
