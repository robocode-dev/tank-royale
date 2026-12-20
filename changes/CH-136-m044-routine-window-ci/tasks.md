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
- [ ] Collect ten consecutive hosted runs of the routine job without a retry and measure the test step against the five-minute budget.
- [ ] Run the deliberate failure check once on the hosted runner and confirm the diagnostics.
