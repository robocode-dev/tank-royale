---
id: UC-004
type: use-case
status: draft
links: [G-004, CAP-012, CAP-014, CAP-015, CAP-016]
title: Repeat and reset development Rumble tests without affecting public participants
provenance: inferred
reversal-cost: low
---

# Repeat and reset development Rumble tests without affecting public participants

## Actors

The maintainer or developer, local test tooling, the development catalog/result workflows, and an outside test account.

## Trigger

A code, workflow or documentation change needs reproducible cross-component verification.

## Main flow

1. Run the documented local integration command with an isolated fixture workspace; inspect its concise report and redacted diagnostics.
2. When actual GitHub behavior needs verification, select the clearly marked development Rumble and prepare its known fixtures and account prerequisites.
3. Exercise the relevant author, contributor, withdrawal or dashboard journey; collect versions, environment identities, receipts and observations automatically.
4. Preview and reset only the development resources when needed, creating a fresh test generation and leaving public resources untouched.
5. If a separate public Beta check is needed, record its environment and preparation. Prefer existing catalog entries. If temporary entries are necessary, persist a run manifest with their planned identities before any public mutation. Record any resulting versions, withdraw them and verify their absence from active rankings and matchmaking. Preserve accepted facts and snapshots.

## Outcome

Development tests can be repeated with isolated data and the [documented fixture command](../../DEVELOPMENT.md#rumble-fixture-check), which writes a redacted report for the delivered flows. Public installation permissions are checked in the public Beta when evidence of those permissions is needed.

## Failure and recovery

A public destination, mismatched environment, or ambiguous reset target is rejected before mutation. Resetting test state cannot import old queued results into the new generation. Missing GitHub permissions or publication failures are reported with retained evidence rather than repaired using a maintainer identity and declared successful.

Resume cleanup after an interrupted public check using the run manifest. If withdrawal is temporarily unavailable, report the pending cleanup and retain the manifest for retry. Resets apply only to development state.
