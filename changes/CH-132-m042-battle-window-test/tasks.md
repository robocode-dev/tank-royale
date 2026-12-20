---
id: CH-132-tasks
type: tasks
status: open
links: [CH-132]
title: Tasks for local GUI battle automation
---

# Tasks

- [x] Extend GUI CLI inspection to show lists, combo boxes, tables, and text controls, and add selection by visible list or combo-box index.
- [x] Redact password, secret, token, credential, and verification-code values from GUI CLI inspection output, including credentials in server URLs.
- [x] Give the New Battle workflow, server log, and results table stable control names.
- [x] Add an isolated one-round battle test using copies of the four bundled Java bots and a second process of one bot. Verify the empty-roster guard, all four results, TwinDuel rejection with three and five participants and acceptance with four, and graceful application shutdown.
- [x] Fix the packaged server's R8 invocation so the GUI can start its local server with Clikt's interface bridge.
- [x] Separate bot discovery from Boot so a directory scan cannot prevent selected bots from starting.
- [x] Run the window-test task on Windows and verify the results table and TwinDuel controls.
- [x] Update the hosted workflow to run the same suite on the CH-132 branch and keep reports from each attempt.
- [x] Run the hosted Linux workflow ten times and check deliberate failure diagnostics on commit `83835e808`. The [hosted run](https://github.com/robocode-dev/tank-royale/actions/runs/50384258071) passed.
- [ ] Rerun the revised battle assertions on hosted Linux and prepare the exact candidate for acceptance.
