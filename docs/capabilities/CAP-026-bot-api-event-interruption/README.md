---
id: CAP-026
type: capability
goal: G-001
status: draft
links: [G-001, ADR-003, ADR-004, ADR-038]
title: Interruptible event handlers in the Bot APIs
---

# CAP-026 — Interruptible event handlers in the Bot APIs

Let a bot react to what it sees now instead of finishing what it began for an older event. An event handler can declare itself interruptible before it makes a blocking call, such as moving forward. If another event of the same priority occurs during the call, the handler ends there and the newer event is handled. Classic Robocode defines the behavior, the Java Bot API is the reference, and the .NET, Python and TypeScript Bot APIs behave the same.

A few handlers run when the bot has no turn left to take: when a round or a game ends, and when the connection is lost. A blocking call there ends its handler too, and nothing else. When a round starts there is no turn yet, so a blocking call returns at once.
