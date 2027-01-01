---
id: ADR-008
type: decision
author: Flemming N. Larsen
status: verified
links: []
title: Server-Authoritative Deterministic Physics
accepted-by: []
---

# ADR-008: Server-Authoritative Deterministic Physics

**Legacy source acceptance:** Flemming N. Larsen (2026-02-14, pre-Cliewen MADR acceptance).

## Context

Tank Royale is a competitive programming game where fairness and reproducibility are essential.

**Problem:** Where should physics run, and how to ensure deterministic outcomes?

---

## Decision

All physics run **exclusively on the server** using a **fixed 13-step update order** per turn:

1. Fire and cool down guns
2. Update bullet positions
3. Check bullet hits on bots, and then on other bullets
4. Check bullet-wall collisions
5. Execute bot intents (turn and move)
6. Check bot-wall collisions
7. Check bot-bot collisions
8. Constrain bot positions
9. Check inactivity
10. Check disabled bots
11. Check defeated bots
12. Check and handle scans
13. Check round/game over

Bullets move before the bots, as in Classic Robocode, and a hit is told in the turn the bullet's step reaches the target. Only what is within the first step can be hit in the turn of the shot. [CAP-035](../capabilities/CAP-035-bullets-in-flight/README.md) has the criteria.

Uses **double-precision floating-point** with epsilon comparison (`1E-6`) for near-equality checks.

---

## Rationale

- ✅ Deterministic — same inputs always produce same outputs
- ✅ Fair — no bot can manipulate physics locally
- ✅ Reproducible — enables meaningful battle recordings and replays
- ✅ Fixed update order prevents order-dependent bugs
- ❌ Bots cannot predict exact physics outcomes client-side
- ❌ Double-precision (not fixed-point) means cross-platform edge cases theoretically possible

---

## References

- [ModelUpdater.kt](/server/src/main/kotlin/dev/robocode/tankroyale/server/core/ModelUpdater.kt)
- [math.kt](/server/src/main/kotlin/dev/robocode/tankroyale/server/model/math.kt)
- [ADR-011: Real-Time Game Loop Architecture](./ADR-011-realtime-game-loop-architecture.md)
