---
id: CH-129
type: change
status: open
title: Pin Cliewen validation to a numbered release tag
---

This plan-less change uses the same numbered Cliewen release for the reusable workflow and its CLI. The maintainer chose the release tag so the repository follows the reference written by Cliewen migration.

The main assumption is that Cliewen keeps release tags stable. A full commit SHA would prevent a moved tag from changing CI. Compare the release tag with the current SHA before switching. If they differ, stop and investigate. A matching tag proves today's revision, but an upstream tag move could still change validation without a Tank Royale commit.
