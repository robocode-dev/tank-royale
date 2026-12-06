---
id: CH-124-tasks
type: tasks
status: open
links: [CH-124]
title: Verify and activate public Rumble startup checks
---

- [x] Record the report-only public rollout criterion before changing workflow behavior (RBC-054).
- [x] Prepare the report-only public workflow and run its shell against the public catalog locally (RBC-054).
- [x] Deploy the report-only workflow and verify it on GitHub (RBC-054).
- [x] Prepare and test public availability publication and owner notices locally (RBC-055 and RBC-056).
- [x] Query the effective GitHub rule and verify strict branch freshness before enabling publication.
- [x] Verify dispatch and scheduled checks in development, replay the public dispatch, and verify safeguards locally and normal operation on public main.
- [x] Run a development owner notice with a long bot stack trace and verify the excerpt and downloadable sanitized report.
- [-] Prove image freshness through merge (RBC-055). The separate GHCR image pointer has no GitHub merge fence. The criterion remains draft and the design documents the interval.

A local read-only run used the development recheck implementation to verify public catalog commit `4438e35d1ac82e0aef3b8f4aec3e17e2b1bc2ff7` with Rumble client 0.5.1 at `sha256:720e73dac0b8e95265c474ba61ce741fb0203c8a7371ae349b16192e96793447`. Both reference checks and all 12 active entries passed. The public catalog still had blob `7a1dc15e15de34b03a211bbb926f54e28b1ed445` after the run. The public workflow itself remains to be implemented and verified.

The public catalog candidate `7140e6b` runs the previously verified checker from a pinned test repository revision. Its monthly path resolved the current GHCR image and passed both references and all 12 public catalog entries locally. Fixtures rejected malformed digests, missing or duplicate verdicts, reference failures and failed bot checks. Completed reports are retained even when the outcome fails. Client candidate `3749aea` requests the public report with the exact published digest. Its shell fixtures verified the target, digest validation and missing-credential failure.

After [public catalog PR #42](https://github.com/robocode-dev/rumble-bots/pull/42) merged, the [hosted manual check](https://github.com/robocode-dev/rumble-bots/actions/runs/47665361884) resolved client 0.5.1 and retained a report for catalog commit `7343669ae8eacc9fcfb887315e5e316b5a625005`. Both reference checks and all 12 active entries passed, and the published catalog blob stayed unchanged. Verification of the public monthly schedule and direct client release dispatch remains open.

The client workflow was integrated as `99445d0` and enabled with a separate Actions credential for the public repository. A [manual replay with that credential and the existing 0.5.1 digest](https://github.com/robocode-dev/rumble-bots/actions/runs/47667130118) passed both reference checks and all 12 active entries. The retained report pinned the supplied digest, and the catalog blob was unchanged. This exercised the dispatch operation without publishing another image. The release job itself remains to be observed.

Public catalog candidate `0b487d4` prepares reversible startup holds, subsequent checks of held entries, and one owner issue per bot version. The 113-test suite passed with two skips. A fixture replay against the 17-entry public snapshot passed Rumble Data catalog normalization during a hold and restored the original catalog exactly after recovery. GitHub currently reports that the bot moderation rule permits an out-of-date branch. The candidate requires the stricter rule and explicit configuration before it can publish an availability update or send owner notices. Platform-wide failure blocks publication and appears in the failed workflow log. A separate public maintainer issue has yet to be verified. No public catalog entry or owner issue was changed.

The public ruleset now requires the moderation check and a branch up to date with main, with no bypass for the moderation Apps. GitHub's effective branch rules were checked before setting the availability variable to true. The [first public run after activation](https://github.com/robocode-dev/rumble-bots/actions/runs/47670020950) passed both reference checks and all 12 entries. The publication job computed no changes, the catalog blob was identical, and the owner job created no issue. A live stale-branch merge attempt has not been made.

Public catalog candidate `2e6087a` sends a separate issue to the Rumble moderators when a platform failure blocks publication. Local tests replay the platform-failure diagnostic and verify the issue request with a mocked GitHub API. The previously deployed [development alert](https://github.com/robocode-dev/rumble-bots-test/issues/23) verified delivery on GitHub. Public integration remains pending.

The [public verification after the moderator alert merged](https://github.com/robocode-dev/rumble-bots/actions/runs/47672389223) passed both reference checks and all 12 entries. The catalog was unchanged, the owner job created no issue, and the platform alert job was skipped. The [development owner issue](https://github.com/robocode-dev/rumble-bots-test/issues/31) had no bot stack trace. Local tests verify sanitization, the 100-line excerpt and the report link. The hosted trace path still needs evidence. The review also found that the public client image can change after the final digest check and before GitHub merges the availability PR. The branch freshness rule protects the catalog revision. It cannot protect the separate GHCR image pointer.

The [development owner issue](https://github.com/robocode-dev/rumble-bots-test/issues/39) displayed the first 100 sanitized lines. Its linked report preserved all 103 sanitized lines. Both omitted the fixture path and secret marker. The recovery run restored the original catalog blob and both entries are active.
