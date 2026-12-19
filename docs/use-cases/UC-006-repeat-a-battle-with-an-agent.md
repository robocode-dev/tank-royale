---
id: UC-006
type: use-case
status: draft
links: [G-001, CAP-001, CAP-006, CAP-019]
title: Repeat a battle with an agent and check its explanation
provenance: inferred
reversal-cost: low
---

# Repeat a battle with an agent and check its explanation

## Actors

A bot author and an AI agent authorized to run a private practice match.

## Trigger

The author watches a loss and wants to test whether a change to targeting improves the result.

## Main flow

1. The author saves the opponents, bot versions, battle settings and baseline result.
2. The author provides a revised bot and asks the agent to repeat the setup with that single change.
3. The agent identifies the changed input, reports the outcome and points to the battle evidence supporting its explanation.
4. The author inspects the evidence and runs the comparison independently without the agent.

## Recovery

If a bot fails to launch, the author sees which input failed and can correct it before retrying. If access is denied, the agent reports the refusal and leaves the original session alone.

## Outcome

The author can distinguish a measured difference from a hypothesis about its cause. No ranked result is submitted.
