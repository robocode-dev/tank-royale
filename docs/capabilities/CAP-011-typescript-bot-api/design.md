---
id: CAP-011-design
type: design
status: draft
links: [CAP-011]
title: Design notes for CAP-011 (typescript-bot-api)
provenance: inferred
reversal-cost: low
---

# CAP-011 design

No capability-local design was extracted at CH-001 — the design lives in the implementation and the architecture corpus (`docs/architecture/`, `docs/decisions/`). Pull design close to the criteria when this capability next changes.

Standard-output capture (TBA-132..TBA-136) follows [IDR-005](../../decisions/IDR-005-typescript-console-capture-boundary.md): `console.log`/`info`/`warn`/`error` are overridden (never the standard-stream pipes), installed once in whichever context runs `bot.run()` (`BaseBotInternals.ConsoleCapture`), and drained into `BotIntent.stdOut`/`stdErr` at the existing intent-send point.

**The package has two forms** (TBA-137), one for `import` and one for `require`, built from the same source. `import.meta` is a syntax error in the second, so the source must not use it. What the Bot API needs from Node.js is loaded with `import` when the bot starts, which works in both forms and on every supported version. The constructor of a bot cannot wait for that, so the JSON file is read when the bot starts. The name of the `ws` library is kept out of the `import`, so that tools that build for the browser do not look for it. `PublishedPackage.test.ts` packs the package and starts bots with it as a bot author does, since the other tests run the source and cannot see a fault in what is built.

**A connection that fails** (TBA-138, TBA-139) reaches the worker as a connection error followed by a disconnection. The worker then ends, which closes its port to the main thread, and Node ends by itself. The process is not stopped by force, as it can hold more than the bot. Its exit code is 1 when the bot never introduced itself to the server. A bot without a name, version or authors closes its connection, because it can never join.

**After its game** the worker takes no more part in games, but stays until the connection ends, so that the bot is told about it (TBA-138). It waits without blocking, because what a worker writes only gets out while it is not blocked.

A droid is recognised by the property `isDroid` (TBA-140), read when the bot connects. `implements Droid` is removed by the compiler, so the other Bot APIs' way of looking at the bot's type is not possible; the abstract property in `Droid` makes the compiler ask for it. A team message is read back from JSON when it arrives, alone as well as in a batch (TBA-141), so nothing changes in what is sent.
