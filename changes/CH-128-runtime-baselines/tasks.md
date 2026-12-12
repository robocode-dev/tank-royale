---
id: CH-128-tasks
type: tasks
status: open
links: [CH-128]
title: Record and align Bot API runtime baselines
---

- [x] Confirm the current baseline in each Bot API guide, package or project metadata, and the CI/build configuration. Preserve `.NET net8.0` and separate TypeScript authoring from Node.js and browser runtimes.
- [x] Add an inferred ADR that records the supported Bot API runtime baselines, explains why dependency updates preserve them, and links to the architecture overview and existing language and runtime decisions.
- [x] Correct the architecture overview and C4 views so their .NET and Python values match the Bot API guides and TypeScript appears with its Node.js and browser runtimes.
- [x] Correct the public .NET tutorial and sample bot examples to use .NET 8.
- [x] Regenerate documentation indexes and run `clue validate`. The Java release target, .NET project files and Python package metadata match the recorded baselines. The npm package declares no Node engine floor. Its guide and build select Node.js 22, and the guide gives TypeScript 5 as the minimum for authoring.
