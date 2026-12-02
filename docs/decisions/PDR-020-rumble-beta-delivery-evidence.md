---
id: PDR-020
type: decision
status: inferred
links: [G-004, P-007]
title: Close Rumble Beta milestones with evidence of the delivered flows
author: agent
accepted-by: []
supersedes: [PDR-015, PDR-019]
---

# Close Rumble Beta milestones with evidence of the delivered flows

## Context

The public Beta introduced the desktop Rumble menu while the campaign still carried an end-to-end Windows walkthrough and other criteria from its earlier delivery plan. The shipped flows have release evidence, targeted trials and fixture results with different scopes.

## Decision

Use the [Rumble participation plan](../plans/P-007-rumble-participation.md) to record the delivered Beta flows and the evidence for each. The recorded Windows desktop trials and the separate public CLI sign-in, registration and result receipt satisfy the revised Beta verification milestone. Treat a full outside-account Windows walkthrough as a separate outcome that needs its own evidence if proposed again.

Keep the existing public Rumble repositories and rankings URL, preserve accepted results and snapshots, and use the resettable development Rumble for experiments that create temporary catalog entries. Describe available behavior accurately in the Beta guidance and invite participant feedback.

## Consequences

Evidence names the client, environment and scope of each trial. The finished Beta milestones describe the shipped scope, and the plan continues to track scheduled catalog rechecks.
