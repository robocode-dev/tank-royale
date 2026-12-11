---
id: CH-128
type: change
status: open
links: []
title: Record the supported Bot API runtime baselines
---

# Record the supported Bot API runtime baselines

## Why

Tank Royale supports official Bot APIs in Java, C#, Python, and TypeScript, but their runtime and authoring requirements are spread across public API guides and architecture documents. A dependency update can therefore appear routine while quietly raising the runtime a bot author needs. The project needs one durable decision that tells maintainers which user-facing baselines dependency updates must preserve.

This proposal proceeds without a repository vision document. It serves no plan and is plan-less follow-up work.

## What changes

Add an architecture decision record for the existing Bot API baselines: Java 11 or later, the .NET Bot API targeting `net8.0`, Python 3.10 or later, and TypeScript 5 or later for authoring bots with Node.js 22 LTS or later for Node execution. The TypeScript API continues to support browsers through its existing runtime abstraction; a Node.js requirement does not apply to browser bots. The decision distinguishes the user-facing runtime or target from the SDK and tools used to build and test Tank Royale itself.

The .NET target remains `net8.0`. Updating a library, SDK, CI image, or dependency does not by itself raise that target or any other Bot API baseline. A future increase requires a separate maintainer decision that weighs compatibility for existing bot authors.

Correct the architecture views that currently say .NET 6+ or Python 3.8+, add the missing TypeScript runtime row, and link the baseline decision from the architecture overview. The Bot API guides already state the current Java, .NET, Python, TypeScript, and Node.js requirements, so this change does not add decision identifiers to public-facing documentation or duplicate the ADR there.

## Challenge

The assumption most likely to undermine this decision is that the versions in the API guides, package metadata, build configuration, and CI all describe the same compatibility promise. A decision that labels a toolchain version as a user runtime minimum could cause maintainers to reject safe dependency updates or require users to install a newer runtime than their bots need.

The credible alternative is to leave each requirement as a local fact in its API guide and let package metadata define support. That is cheaper now, but it does not tell maintainers whether an ordinary dependency update may raise a runtime floor, and it has already allowed architecture views to drift from the API guides.

The cheapest useful check is to compare each published API requirement with its target framework or language metadata and the CI job that exercises the minimum. If those sources show that an API cannot be built or used at the documented baseline, revise the proposal before recording the decision. For .NET, preserve the `net8.0` target even when newer SDKs are used to build it.

An implementation could satisfy the document by listing all the right versions and still fail a bot author if the table confused the TypeScript compiler with the Node.js runtime, applied Node.js requirements to browser bots, or implied that `.NET net8.0` bots cannot run on later compatible runtimes. The decision and architecture summary must distinguish those cases explicitly.

## Allocation

Change identity CH-128 was allocated through the repository's Git coordination remote. This work stays on a local branch; no push or hosted pull request is requested.
