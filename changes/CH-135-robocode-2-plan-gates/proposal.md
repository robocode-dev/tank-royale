---
id: CH-135
type: change
status: open
links: [P-009, VIS-001, AN-029, ADR-023]
title: Make the Robocode 2 plan testable where its first review found gaps
---

# Make the Robocode 2 plan testable where its first review found gaps

This change revises the draft [Robocode 2 battle plan](../../docs/plans/P-009-web-first-battles.md) in four places where a review on 2026-12-20 found that a milestone could not be passed, blocked work it could not inform, or left a promise of the [draft vision](../../docs/vision.md) untested. It changes plan text only. No behaviour, protocol, security policy, component ownership, version or release commitment changes.

## What changes and why

1. **The first trial names the permission gap it will meet.** The trial uses the existing protocol and must show that a caller who may only watch cannot cancel a battle. The server admits observers and controllers with the same secret, in the [observer and controller handshakes](../../server/src/main/kotlin/dev/robocode/tankroyale/server/connection/ClientWebSocketsHandler.kt), so the existing protocol alone cannot refuse a watcher who connects as a controller. The exit criterion now treats that as a known gap to record, and asks each ownership design to show the refusal with the smallest separation it needs and to say whether that separation belongs in the protocol or in front of the server.
2. **The language comparison leaves the path of the local command line tool.** That tool wraps the existing JVM battle runner, so the comparison cannot change its language. It now depends only on the ownership trial. The comparison runs beside it and must record its hypothesis, the named alternative and the result that would justify a migration before the first measurement, because one task done by one maintainer gives anecdotal numbers that are easy to read favourably afterwards.
3. **A decision on where the browser client lives becomes a milestone.** The [platform scope decision](../../docs/decisions/ADR-023-robocode-tank-royale-platform-scope.md) sends alternative clients to other repositories, and the plan already says to review ownership before adopting one here, but no milestone owned that review. Browser play now waits for an accepted decision on repository, owner, support cost and the effect on the scope decision and the Swing reference client.
4. **Browser play is proven offline before any remote service.** The vision promises play without a hosted account, internet connection or AI provider, yet the browser milestone only exercised a remote service that nobody was named to operate. The milestone now runs on one machine with the network disconnected. A separate milestone repeats it on a temporary service the maintainer runs for the trial, with operator, cost and teardown recorded.

The plan gains two milestones and its dependency order changes, so automation follows offline browser play and the isolation work follows the remote trial.

## Challenge

The assumption most likely to undermine this revision is that the ownership trial can show a watcher being refused without first settling the design it is meant to compare. If separating watching from controlling needs a protocol change in both designs, the trial's comparison narrows to where the change goes. A credible alternative is to add a separate observer secret to the server first as its own small change and run the trial afterwards. The cheapest test is the trial itself, starting with the refusal check. If neither design can refuse a watcher without a breaking protocol change, the plan returns for revision before the command line tool or the browser client is built.

A plan that met every revised criterion could still fail the learner if offline browser play passes on the maintainer's machine with a setup a newcomer cannot reproduce. The offline milestone therefore keeps the learner's recovery from a broken bot, without operator help, as part of its exit.

## Base and identity

The accepted integration tip is the local acceptance merge of the previous plan change, `47fadeede`, which sits on the local branch `flemming-n-larsen/view-robocode-2-plan`. This clone has no local `main` branch, and that merge is not on `origin/main`. This change branches from that merge. The change identity and the two milestone identities were reserved through the Git allocator on `origin`.
