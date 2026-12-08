---
id: AN-027
type: analysis
status: active
links: [ADR-060, CAP-006]
title: A 300 ms first-turn timeout removes the turn-1 skips of heavy Classic robots run through the bridge
---

# A 300 ms first-turn timeout removes the turn-1 skips of heavy Classic robots run through the bridge

## Question

Does the [first-turn timeout](../decisions/ADR-060-first-turn-timeout.md) at its 300 ms default stop heavy robots from skipping the first turn of a round, or must the default be raised? The Robocode API bridge measured the problem first (its analysis AN-727, "First-turn warm-up with heavy rumble robots"): DrussGT, Diamond, Dookious and Firestarter skipped turn 1 of round 1 in every battle, and ScalarR skipped a run of turns from turn 1 to between turn 4 and turn 8. This analysis repeats the real-conditions arm of that measurement against a build of the change that introduced the first-turn timeout.

## Method

The run took place on 2026-12-07 on the same machine and in the same way as the bridge's arm A: Windows 11 with 16 logical processors and no other work, OpenJDK 25.0.1 for every process, and the bridge's own harness with its skipped-turn capture. Each of `jk.mega.DrussGT_3.1.7`, `voidious.Diamond_1.8.22`, `voidious.Dookious_1.573c`, `aaa.r.ScalarR_0.005h.053`, `cb.fire.Firestarter_2.0f` and `jam.RaikoMX_0.32` from the read-only LiteRumble collection played five self-battles of ten rounds at maximum speed with the classic preset (turn timeout 30 ms).

Only the build pair changed. The runner and Java Bot API were built from that change's branch at the distinct version `1.6.1-ch126-local`, and the bridge was rebuilt against that Bot API with `-PtankRoyaleBotApiVersion=1.6.1-ch126-local`. The run used the runner's defaults, so the game setup carried the preset's 300 ms first-turn timeout.

Before measuring, the two arms were checked to differ: the server inside the local runner has `GameSetup.turnTimeoutFor`, and the server inside the released 1.6.0 runner that the bridge measured with does not. The bridge jar embeds the local Bot API.

## Findings

| Robot | Released 1.6.0 (bridge arm A) | With the first-turn timeout of 300 ms |
|---|---|---|
| DrussGT | turn 1 of round 1 skipped in all 5 battles | no skips |
| Diamond | turn 1 of round 1 skipped in all 5 battles | no skip in turn 1; 4 skips around turns 312 to 348 of round 9 in two battles |
| Dookious | turn 1 of round 1 skipped in every battle that reported | no skips, all 5 battles reported |
| ScalarR | turns 1 to 4–8 of round 1 skipped in all 5 battles, plus later clusters | no skips |
| Firestarter | turn 1 of round 1 skipped in all 5 battles | no skips |
| RaikoMX | no turn-1 skips; a few skips near turn 480–497 of round 1 in two battles | no turn-1 skips; 11 skips between turns 556 and 599 of round 3 in one battle |

Not one robot skipped turn 1 of any round, and ScalarR's run of skipped turns after turn 1 is gone as well: the 300 ms turn gave its cold start and its own garbage collection time to finish, so it was ready for turn 2. All 30 battles completed and reported their skipped turns.

The skips that remain fall in the middle of long rounds, hundreds of turns after the start. They are of the kind the bridge already saw with the released version (RaikoMX near turn 480) and are outside the first-turn timeout, which only lengthens turn 1.

## Conclusion

The 300 ms default is enough for the heavy robots measured, and it does not need to be raised. The bridge's late skips in the middle of rounds are a separate question.

## Limits

Only Windows, one JDK, the Java Bot API through the bridge, and five battles per robot were measured. The .NET, Python and TypeScript Bot APIs were not measured. The later skips are too few to compare between the two runs; they say nothing about whether the first-turn timeout affects them.
