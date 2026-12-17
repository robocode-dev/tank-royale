---
id: PDR-021
type: decision
status: inferred
links: [P-001]
title: Pin Cliewen validation to a numbered release tag
author: agent
accepted-by: []
---

# Pin Cliewen validation to a numbered release tag

## Context

Cliewen migration writes a numbered release tag for its reusable workflow. Maintaining a separate commit pin requires editing the migration output after each upgrade.

## Decision

Use the numbered Cliewen release tag in the validation caller and select the same release for the CLI binary. When replacing a SHA pin for the same version, check that the tag resolves to that commit.

## Consequences

The caller follows the reference written by migration. If Cliewen moves a release tag, the workflow can change without a Tank Royale commit.
