---
id: CH-121-tasks
type: tasks
status: open
links: [CH-121]
title: Prepare and run pinned startup checks for development Rumble bots
---

- [x] Record the criterion for immutable active-bot recheck inputs (RBC-042).
- [x] Implement the read-only manifest command in the development bot repository (RBC-042).
- [x] Run focused fixtures and generate a manifest against the development catalog without executing bots (RBC-042).
- [x] Record the criterion for running the isolated recheck and separating outcomes (RBC-043).
- [x] Implement and verify the read-only recheck of individual bots with the pinned image and source commit (RBC-043).
- [x] Record and implement the pinned TwinDuel team startup check (RBC-044).
- [x] Verify the team check against development catalog entries using a compatible local image (RBC-044).
- [x] Retry a failed startup battle once and record both attempts (RBC-045).
- [x] Implement and verify the reversible availability projection for pinned startup rechecks (RBC-046).
- [x] Block catalog candidates after a cluster of startup failures on a newly checked image (RBC-047).
- [x] Route platform failure alerts through the development GitHub workflow (RBC-048).
- [x] Prepare a runner-local build of the compatible image for the hosted development trial.
- [x] Refuse catalog candidates when any entry was skipped (RBC-046).
- [x] Implement the reference-check alert and retain the completed report for inspection (RBC-049, RBC-050).
- [ ] Integrate the reviewed development implementation and record its published evidence.

Development commit `8bc81b3` refuses skipped entries in the catalog candidate command and returns a separate alert for failed individual or TwinDuel reference checks. The workflow retains its completed report on both successful and failed evaluations. Regression tests checked skipped outcomes and the CLI's separate reference diagnostic. The Python suite and actionlint passed. The workflow Bash fixtures verified both alert payloads, ordinary and incomplete outcomes, and the report handoff on a failed evaluation. GitHub has yet to deliver a reference alert or upload the artifact in a hosted run.

On 2026-12-03, the test repository's moderation workflow failed before starting any jobs. GitHub had begun enforcing its default block on `pull_request_target` in public repositories the previous day, and the test repository lacked the workflow-specific rule already configured in production. Test repository [policy 21859](https://github.com/robocode-dev/rumble-bots-test/settings/actions/rules/21859) now permits that event only for `.github/workflows/moderate.yml`. GitHub could not retry the blocked run. Marking [PR #20](https://github.com/robocode-dev/rumble-bots-test/pull/20) ready again triggered a [successful run](https://github.com/robocode-dev/rumble-bots-test/actions/runs/47198609821) on the same commit, and the moderator App set the required status to pending human review.

After the maintainer merged the pull request, the [hosted development recheck](https://github.com/robocode-dev/rumble-bots-test/actions/runs/47202036906) passed on catalog commit `2ca8ef9e17ccc9279c82eb7f2190190da2d030c1` with source commit `67bfbbe684c2e0266556431eec8e8cf046524e8d` and runner-local image `sha256:c229290ea56181030b126668a6e814167698031683af84862a13f673ea7e61b0`. Both reference battles and all 16 entries passed, including three TwinDuel teams. The downloaded [report artifact](https://github.com/robocode-dev/rumble-bots-test/actions/runs/47202036906/artifacts/15773907769) matched the catalog's pinned source and every expected bot name, version and platform. GitHub skipped the alert job on success. Hosted delivery of an alert and report retention after a failed evaluation were not exercised in this run.

Development commit `2d2ce053bafd8f96887c99d50e47b71a469c4bad` lets the workflow build the pinned TwinDuel-compatible client on the runner when no published digest is supplied. The client revision previously passed its GitHub build and all 16 development entries were checked locally with an image built from that revision. `actionlint` and local workflow shell fixtures passed for the runner-local build, incomplete battle verdicts, successful catalog candidates, ordinary errors, invalid digests and platform alerts. The workflow is still absent from the protected default branch of the test repository, so it has not been dispatched.

Development commit `fe5c2164f4e8eb0c3bacac4b00db1823bc7ee9ad` adds the manual GitHub workflow. `actionlint` passed. A local Bash fixture used the actual workflow commands and jq with simulated Git, Docker, recheck and GitHub calls. A cluster produced one issue request with the configured assignee, image, failure counts and run link. A normal candidate and an unrelated failure emitted no alert, and an invalid digest stopped before Docker. The Python suite ran 75 tests with two skips and no failures. The workflow has not yet been run on GitHub, and no issue was opened.

Development commit `f1173b9604e2a7a45e4dd7ae0094eda6ea1b8b4a` stops catalog candidate generation when the platform safeguard triggers. Fixtures cover the 50 percent boundary, a smaller share, the same image, an unknown previous image, and teams, inactive entries and infrastructure failures. The Python suite ran 75 tests with two skips and no failures. A fixture replay against the pinned development catalog used eleven JVM failures and a different previous image. The CLI exited with code 3, emitted no catalog JSON and returned a structured alert with 11 confirmed failures out of 11 active JVM individuals. Hosted alert delivery is pending.

Development commit `8193698f229bc6ce41c31858e5204d03e17d87d4` produces a candidate catalog from a complete, verified-input report. Fixtures exercised same-version recovery, a replacement version, team dependency holds, infrastructure errors, stale inputs and partial reports. The Python suite ran 72 tests with two skips and no failures. A fixture report for the pinned development snapshot marked Corners and CornersCrazy inactive while retaining their entries and source commit. Rumble Data normalized that candidate and counted 14 remaining active entries. No candidate was published.

The development commit `4f1214fee2404dada88928c67c28ef7c5b4c7a09` records each attempt in order. Fixtures exercised two consecutive battle failures, recovery on the second attempt, and an infrastructure error at either attempt. The team retry kept the same roster, reference opponent and image. The Python suite ran 67 tests with two skips and no failures. In a separate local Docker run of RetconTwins on the same development snapshot and Tank Royale 1.5.0 image, the reference and team passed, and the report contained exactly one attempt for the team.

The TwinDuel implementation is at development commit `10bef31c3fcfc17b46fdb14a7a3e0e97a8e77fdf`. The catalog was `d44fc4dc90e2706d21077315e85dea0c19ffe743` and its source commit was `67bfbbe684c2e0266556431eec8e8cf046524e8d`. Docker Desktop on Windows built local image `sha256:9c25e85de738def690402c44aa23f0f7d745055dab84f80470b98bbbb5a21576` from Rumble client `b5cf6a8b009b0736e4c9c3df47e503b7265460a4`, which pins the Tank Royale 1.5.0 release. The 1v1 and TwinDuel reference battles passed, as did all 13 individuals and all three teams. RetconTwins started two copies of the same version. With the older moderation image, the TwinDuel reference battle failed and the report gave RetconTwins no startup verdict. The Python suite ran 64 tests with two skips and no failures. The runs used the pinned development sources and changed no catalog state.

The second development commit, `ad7962197b8eaf5e148272b5b170c0287646a410`, was checked with the pinned development catalog and moderation image in Docker Desktop on Windows. The reference battle and all 13 individual checks passed. The report marked three teams as pending. The complete Python suite ran 60 tests with two skips and no failures. Fixture tests cover a rejected battle, an infrastructure error, a failed reference battle and a source hash mismatch. The report includes outcome codes without raw bot output. The run did not change catalog status, send notifications or use the public Rumble.

The local development branch `m-040-pin-recheck-inputs` is at `ccdef993c68c6763da409f33d51907dfc018bff9`, based on `d44fc4dc90e2706d21077315e85dea0c19ffe743`. Its three focused fixtures passed. The repository suite ran 57 tests with two skips and no failures. The CLI produced a manifest with the same 16 active paths as the pinned development catalog, including three teams. Docker's Linux engine was unavailable locally. No bot was started and no public or development repository state was modified on GitHub.
