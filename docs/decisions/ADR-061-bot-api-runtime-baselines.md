---
id: ADR-061
type: decision
status: inferred
links: [ADR-003, ADR-029, ADR-045, C-004]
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
| C# (.NET) | The Bot API targets `net8.0`. Use .NET 8 to run compiled bots, or a later runtime when the bot allows roll forward. Use the .NET 8 SDK or a compatible later SDK to build and run bots from source. |
| Python | The Bot API requires Python 3.10 or later. |
| TypeScript | TypeScript 5 or later for authoring. The JavaScript package runs on Node.js 22 or later, or in a browser that meets the [browser runtime requirements](ADR-029-typescript-bot-api-runtime-targets.md). |

These are requirements for bot authors and their bots. Build and test tools for Tank Royale itself may use newer versions. The TypeScript compiler is an authoring tool. Browser bots use the browser runtime and its WebSocket and worker facilities.

## Consequences

Dependency updates must preserve compatibility at these baselines. When an update raises a minimum, keep a compatible version or choose another dependency. Raising a Bot API baseline requires an explicit decision that accounts for the upgrade existing bot authors would need. See the [architecture overview](../architecture/README.md) for how the official libraries fit into Tank Royale.
