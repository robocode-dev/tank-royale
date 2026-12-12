---
id: ADR-061
type: decision
status: inferred
links: [ADR-003, ADR-028, ADR-029, ADR-045, C-004]
title: Preserve the official Bot API runtime baselines
author: agent
accepted-by: []
---

# Preserve the official Bot API runtime baselines

## Context

Tank Royale keeps existing bots compatible with released Bot APIs. A library update can break that promise by requiring a newer runtime even when the API and wire protocol stay the same. Stable minimum versions let bot authors continue to use their existing environments.

## Decision

| Official Bot API | Baseline for bot authors |
|------------------|--------------------------|
| Java | The Bot API targets Java 11 and runs on Java 11 or later. |
| C# (.NET) | The Bot API targets `net8.0`. The .NET 8 SDK includes the runtime needed to build and run the sample bots. A compatible newer SDK can build them. A framework-dependent bot targeting `net8.0` still needs the .NET 8 runtime unless its launch configuration allows [roll-forward to a later major version](https://learn.microsoft.com/en-us/dotnet/core/versions/selection#framework-dependent-apps-roll-forward). |
| Python | The Bot API requires Python 3.10 or later. |
| TypeScript | TypeScript 5 or later for authoring. Use Node.js 22 or later for Node execution. In a browser, use event-driven `BaseBot` code with the [native browser runtime adapter](ADR-029-typescript-bot-api-runtime-targets.md). |

These are requirements for bot authors and their bots. Build and test tools for Tank Royale itself may use newer versions. The browser adapter uses the native WebSocket. The blocking `Bot` execution path uses Node.js worker threads. The [browser worker model for blocking bots](ADR-028-typescript-bot-api-threading-model.md) remains a design.

## Consequences

Dependency updates must preserve compatibility at these baselines. When an update raises a minimum, keep a compatible version or choose another dependency. Raising a Bot API baseline requires an explicit decision that accounts for the upgrade existing bot authors would need. See the [architecture overview](../architecture/README.md) for how the official libraries fit into Tank Royale.
