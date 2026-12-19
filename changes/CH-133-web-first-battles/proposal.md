---
id: CH-133
type: change
status: open
links: [G-001, AN-029]
title: Propose the Tank Royale 2.0 vision and battle plan
---

# Propose the Tank Royale 2.0 vision and battle plan

Reopened before acceptance at the maintainer's request. The proposed direction combines web-first play, AI-first access and a public API while retaining independent offline use. Revise the pending plan to test a learner's handoff to an agent and compare implementation languages per component. AI assistance may reduce writing effort while increasing review and toolchain costs. Compare a small change and repair on the JVM and one alternative. Keep the existing implementation if the alternative adds cost without demonstrated benefit. Current reference and repository boundaries stand until separately reviewed.

This plan-less change creates a draft plan for learners to run and understand a battle in a browser and repeat it through automation. It carries the existing [battle control analysis](../../docs/analysis/AN-029-battle-api-and-hosted-bots.md). The accepted programming game goal supplies direction in the absence of a vision document.

The largest uncertainty is whether shared control can safely handle participants launched by different owners. Compare an extended Booter with a separate session coordinator in the smallest browser battle. Keep a desktop-led viewer as an alternative if cancellation loses a player's bot or web control needs a second engine. A demo could pass while a learner cannot tell why a bot failed to start, so include recovery in the plan.

Scope ends at planning. It changes no behaviour, security policy, component ownership, version or release commitment.
