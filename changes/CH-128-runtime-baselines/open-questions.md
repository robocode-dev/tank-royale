---
id: CH-128-open-questions
type: open-questions
status: resolved
links: [CH-128]
title: Open questions for the Bot API runtime baselines
---

## Recording the workspace identities

Cliewen 0.34.0 can store these workspace identities but exposes no CLI command to register them. The maintainer asked to install a command. The local `clue-workspace-ledger` command uses Cliewen 0.34.0's ledger library to register the two IDs and retire them at digest. `clue validate` passed after registration.
