---
id: CH-128-tasks
type: tasks
status: open
links: [CH-128]
title: Record and align Bot API runtime baselines
---

- [ ] Confirm the current baseline in each Bot API guide, package or project metadata, and the CI/build configuration; preserve `.NET net8.0` and separate TypeScript authoring from Node.js and browser runtimes.
- [ ] Add an inferred ADR that records the supported Bot API runtime baselines, explains why dependency updates preserve them, and links to the architecture overview and existing language/runtime decisions.
- [ ] Correct the architecture overview and C4 views so their .NET and Python values match the Bot API guides and TypeScript/Node.js is represented.
- [ ] Correct the public .NET tutorial and sample bot examples to use .NET 8.
- [ ] Regenerate documentation indexes and run `clue validate`; record any source that cannot support the stated baselines as an open question before closing the change.
