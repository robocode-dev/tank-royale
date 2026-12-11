---
id: CH-128-open-questions
type: open-questions
status: open
links: [CH-128]
title: Open questions for the Bot API runtime baselines
---

## Blocking: recording the workspace identities

The change proposal and tasks are committed, but Cliewen 0.34.0 has no command to reserve the opaque identities required for `CH-128-tasks` and `CH-128-open-questions`. `clue id next` only allocates numeric IDs, and `clue id live` refuses an identity that was not reserved. The current `clue validate` therefore reports both workspace identities missing from the ledger. The accepted Cliewen guidance says not to add these entries by hand; its own goal records this gap and calls for a command.

Should this change make a one-time exception and append the two opaque workspace identities to the ledger by hand, or should implementation pause until Cliewen provides a supported command? No ADR or architecture files have been implemented while this is unresolved.
