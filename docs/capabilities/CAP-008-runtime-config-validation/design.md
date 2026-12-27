---
id: CAP-008-design
type: design
status: draft
links: [CAP-008]
title: Design notes for CAP-008 (runtime-config-validation)
provenance: inferred
reversal-cost: low
---

# CAP-008 design

No capability-local design was extracted at CH-001 — the design lives in the implementation and the architecture corpus (`docs/architecture/`, `docs/decisions/`). Pull design close to the criteria when this capability next changes.

**The reason of a failed connection** (RCV-003) is part of the message itself, because a bot author sees the message first and a stack trace can hide it. Java, .NET and Python throw a `BotException` with the original error as its cause, and take the text from the innermost error. Java has no text for a server that does not answer, so the Bot API gives one. A TypeScript bot connects without waiting, so there the reason is in its connection error. The secret is never part of the address, and must not be added to any of these messages.
