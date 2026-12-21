---
id: ADR-063
type: decision
status: inferred
links: [VIS-001, P-009, ADR-062, ADR-023, ADR-021]
title: Robocode 2 lives in its own repository
author: agent
accepted-by: []
---

# ADR-063: Robocode 2 lives in its own repository

## Context

The [decision on the web-only interface and reuse by choice](ADR-062-robocode-2-web-only-interface-and-reuse-by-choice.md) frees Robocode 2 from Tank Royale's contracts, while Tank Royale 1.x keeps its promise that [physics stay stable and released bots keep working](../constraints/C-004-stable-physics-and-backward-compatibility.md). Code for both generations in one repository would put every change made for Robocode 2 under that promise. The [platform scope decision](ADR-023-robocode-tank-royale-platform-scope.md) already places alternative implementations outside this repository.

## Decision

Robocode 2 lives in its own repository. Its name is chosen when the repository is created.

This repository remains the home of Tank Royale 1.x. The limit to web user interfaces applies to Robocode 2 only, and Tank Royale 1.x keeps the [Swing reference client](ADR-021-java-swing-gui-reference-implementation.md). The platform scope decision stands unchanged.

The vision, plan, use case and decisions about Robocode 2 stay in this repository until the new repository exists and then move there. At that point this repository's vision is rewritten to describe Tank Royale 1.x.

## Consequences

Robocode 2 either copies what it reuses from Tank Royale or depends on modules this repository publishes. Where it depends on them, a change needed by Robocode 2 is made here under the 1.x promise. Two repositories add documentation, release and issue work for a single maintainer.