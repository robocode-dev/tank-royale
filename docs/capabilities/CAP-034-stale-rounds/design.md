---
id: CAP-034-design
type: design
status: draft
links: [CAP-034]
title: Design notes for CAP-034 (stale rounds)
---

# CAP-034 design

`TurnProcessor` counts the turns for the whole arena and not for each bot. The count starts again when a bullet hits a bot. Only that counts, because a bot that moves, rams or misses can keep going for ever without deciding the round. When the count is above the limit, `INACTIVITY_DAMAGE` is taken from every bot in the turn, also from one that is fighting but does not hit. The turn of a hit is itself the first of the new count, so the loss starts one turn sooner after a hit than from the start of a round.

Two bots with the same energy reach 0 in the same turn and are disabled there, because a bot is only destroyed below 0. The round then ends at once, and neither of them has survived the other. With different energy, the weakest is destroyed first and the others score for surviving it.

Classic Robocode takes 0.1 per turn. Tank Royale takes 1, so that a round between idle bots with 100 energy ends 100 turns after the limit and not 1000.

`INACTIVITY_ZAP` in the Bot APIs is the same number as `INACTIVITY_DAMAGE` on the server. They are separate constants, so change them together. The [shared Bot API case TR-API-VAL-005](../../../bot-api/tests/TEST-REGISTRY.md) holds the Bot APIs to one number, and `StaleRoundTest` proves the server's part.
