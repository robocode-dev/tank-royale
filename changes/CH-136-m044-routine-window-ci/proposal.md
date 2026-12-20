---
id: CH-136
type: change
status: open
links: [P-008, M-044, G-001, G-004]
title: Run the desktop window tests as a routine CI job
---

Turn the desktop window tests into a routine CI job. The job runs the whole window suite once on every pull request to main and every push to main, on hosted Linux under a virtual display. It reports the result per test and keeps the screenshots, session logs and test reports as an artifact when a test fails. It runs without path or branch filters, so it always reports a result and could later become a required check without leaving a pull request waiting for a check that never starts.

The earlier workflow ran the suite ten times in a loop on named change branches. That loop and the branch filters go away. The maintainer chose not to spend a dedicated series of hosted runs on stability evidence: the ten consecutive hosted runs without a retry that come before any required-check recommendation are collected from ordinary pull request and main runs after acceptance, each measured by the time of the test step alone against the plan's five-minute test budget. This change measures the test step on the hosted runs it makes and recommends no required check yet. The deliberate failure that proves the diagnostics stays available as a manual run of the same workflow.

The documentation says how another maintainer reproduces a failed CI run locally, which platforms the suite covers, and which checks remain manual. Windows is covered by local runs only; GitHub's hosted Windows runners are not tried in this change.

This change makes no GitHub ruleset change. Whether the job becomes a required check for pull requests is the maintainer's decision once ten consecutive routine runs have passed, and the contributor guide says so.

This completes the last step of the automated desktop GUI tests plan, so the digest closes that plan.

## Challenge

The assumption most likely to undermine this work is that the suite is as stable in routine runs as in the loop, where one warm Gradle daemon ran ten attempts back to back. Routine runs start cold on a fresh runner every time. The ten-run evidence is therefore collected from separate routine runs, not from a loop, and a single failure without a code change resets the count and is investigated before any required-check recommendation.

A credible alternative is to keep the suite manual and run it before releases only. That avoids CI time but lets a broken Rumble or battle screen reach main unnoticed, which is what the plan exists to prevent.

A job could meet every criterion and still fail the maintainer if its failures were unreadable. The job therefore names the failed test in the run summary and keeps the screenshot and session log that the test itself points to.

This change was proposed before the repository had a vision document. It supports learning through competition (G-001) and participating in the Rumble without administering it (G-004).
