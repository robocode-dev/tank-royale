---
id: PDR-022
type: decision
status: verified
links: [C-002, PDR-018]
title: Contributions from outside start with an agreement and arrive as pull requests from a fork
author: agent
accepted-by: Flemming N. Larsen (2026-12-28, Claude Code conversation)
---

# Contributions from outside start with an agreement and arrive as pull requests from a fork

## Context

People from outside may use AI tools for their contributions, and the tools must follow `AGENTS.md`. That file forbade every push and pull request the maintainer had not asked for, began with a program an outsider may not have, and prescribed a change loop that needs rights in this repository. An outsider could not follow it and contribute.

The maintainer also no longer accepts large pull requests for features. The right thing must be built, the maintainer must want it, and it must fit the architecture and have good tests.

## Decision

- Anything beyond a bug fix with a test, documentation or another small change that does not change what the program does for its users starts with a description. The maintainer decides whether it is wanted, and in what form, before code is written. Large pull requests without such an agreement are closed.
- Contributors and their agents may publish to their own fork and open a pull request from it, without the maintainer's instruction. They never push to this repository and never merge.
- They need no Cliewen tool, reserve no identities, run no tracked change and change no accepted decision, criterion or constraint. The maintainer takes such parts through the ordinary loop.
- `AGENTS.md` has a section for them, and `CONTRIBUTING.md` explains the same to people.

## Rationale

A pull request from a fork is an offer and accepts nothing, so [local acceptance by the maintainer](PDR-018-local-human-acceptance.md) is untouched. A separate instruction file for outsiders was rejected, because tools look for `AGENTS.md` and two files can come to disagree. Leaving the contradiction was rejected, because it teaches people and agents that the rules can be ignored.

## Consequences

Nobody can check from here that a contributor's tool reads the file, so the rule about large pull requests stands on its own. Outsiders have fewer rights in this repository than the maintainer's agents, so an agent gains no way into `main` by calling itself one. It could publish unfinished work to a fork, so the section never applies in the maintainer's checkout or with the maintainer's credentials. Live carriers are `AGENTS.md`, `CONTRIBUTING.md`, the [human integration constraint](../constraints/C-002-review-boundary.md), the core principles for agents, `DEVELOPMENT.md`, the Copilot instructions and the pull request template.
