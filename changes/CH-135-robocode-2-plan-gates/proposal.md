---
id: CH-135
type: change
status: open
links: [P-009, VIS-001, AN-029, ADR-021, ADR-023, CAP-025]
title: Reframe Robocode 2 as a web-only generation that reuses what works
---

# Reframe Robocode 2 as a web-only generation that reuses what works

Reopened before acceptance at the maintainer's request. The first version of this change repaired four gaps a review found in the draft [Robocode 2 battle plan](../../docs/plans/P-009-web-first-battles.md). Before accepting it, the maintainer changed the frame the plan was written in, so the vision is rewritten first and the plan follows it. The four repairs are kept where they still apply.

## Direction given by the maintainer

The maintainer stated in a Claude Code conversation on 2026-12-20 and 2026-12-21 that every user interface of Robocode 2 runs in the web, with no more Java AWT or Swing, that Robocode 2 may do what it wants, that it should use the things that work, that the existing protocols may be reused and stay compatible with Tank Royale without that being a requirement, and that it would be good if the Robocode API bridge also works on Robocode 2.

## What changes and why

1. **The [draft vision](../../docs/vision.md) is rewritten.** It called existing bots and battle physics the compatibility baseline and left the Swing reference client in force. It now describes a web-only generation that carries over the battle physics and the bot-facing protocol because they work, treats compatibility as a preference with a recorded cost when it is given up, and leaves the promise of stable physics and working bots with Tank Royale 1.x. It proceeds under no earlier accepted vision, because the existing one is itself a draft.
2. **A decision records the two choices that shape later work:** the web as the only user interface of Robocode 2, and reuse by choice instead of by obligation. The [Swing reference client decision](../../docs/decisions/ADR-021-java-swing-gui-reference-implementation.md) keeps describing Tank Royale 1.x.
3. **The plan follows.** The decision about where the browser client lives becomes a decision about where Robocode 2 lives and what it carries over. The ownership trial may design a new control interface and is no longer held to the existing protocol, whose observers and controllers share one secret. The language comparison asks whether the existing engine can run in the browser with identical physics, because that decides whether a newcomer needs to install anything. Two milestones are added: the browser covers the journeys people rely on in the desktop client, and existing bots and a classic robot through the [bridge](../../docs/capabilities/CAP-025-classic-robots-through-the-api-bridge/README.md) play unchanged or the cost of the difference is recorded.

The four earlier repairs survive as follows. The shared secret is still named as the gap the trial must close. The local command line tool still does not wait for the language comparison, which still records its hypothesis and threshold before measuring. The decision gate remains, with a wider subject. Browser play is still proven offline before a temporary remote service repeats it.

## Challenge

The assumption most likely to undermine this direction is that keeping the bot-facing protocol and the physics costs little while everything on the control side changes. If session ownership or isolated execution needs a different bot handshake, existing bots and the bridge stop working unchanged and the reuse turns into a migration. A credible alternative is to keep Robocode 2 fully protocol compatible and limit it to a new client, which gives up the freedom to fix control. The cheapest test is to run existing sample bots and one classic robot through the bridge against the first trial's control design, before a public battle API is documented. If they cannot play unchanged, the maintainer decides between an adapter and a break with the cost in front of them.

A plan that met every criterion could still fail the person it is for if the web client works while a newcomer must install a Java runtime and start a service by hand before the first battle. The offline milestone therefore records every setup step a newcomer needs, and the engine-in-browser comparison is judged on whether it removes them.

## Not decided here

Where Robocode 2 lives, what happens to the Swing client's unfinished Rumble work and its automated desktop tests in Tank Royale 1.x, and whether the engine moves to the browser stay open. The plan carries the first as a milestone and the vision lists the others. No release number, repository, rewrite or retirement is authorized.

## Base and identity

The accepted integration tip is the local acceptance merge of the previous plan change, `47fadeede`, on the local branch `flemming-n-larsen/view-robocode-2-plan`. This clone has no local `main` branch, and that merge is not on `origin/main`. The change, decision and milestone identities were reserved through the Git allocator on `origin`.
