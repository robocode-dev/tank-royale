---
id: CH-136-tasks
type: tasks
status: open
links: [CH-136]
title: Tasks for the routine window test CI job
---

# Tasks

- [x] Replace the window test workflow with a routine job that runs the suite once on every pull request to main and every push to main, without path or branch filters, and publishes a test summary and the failure diagnostics.
- [x] Keep the deliberate failure check as a manual run of the same workflow.
- [x] Document how to reproduce a failed CI run locally, the platform coverage and the remaining manual checks.
- [x] Measure the test step of the routine job on hosted runs against the five-minute budget. On commit `00690e5d7`, four manually started runs of the routine job passed, with test steps of 31, 25, 29 and 26 seconds; the last run took under four minutes in all with a warm Gradle cache. A fifth run was left queued by GitHub without a job and never ran the tests.
- [-] Collect ten consecutive hosted runs without a retry before acceptance: the maintainer chose to collect them from ordinary pull request and main runs after acceptance instead of a dedicated series; the contributor guide records that the required-check decision waits for them.
- [x] Run the deliberate failure check once on the hosted runner and confirm the diagnostics. Run 50688727539 on commit `00690e5d7` made the About test fail on purpose, found the missing control named in the test report, and uploaded the `gui-window-test-diagnostics` artifact with the failure screenshot, the session logs of every journey, the JUnit results and the HTML report.
