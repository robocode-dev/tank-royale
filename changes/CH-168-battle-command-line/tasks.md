---
id: CH-168-tasks
type: tasks
status: open
links: [CH-168]
title: Tasks for running battles from the command line
---

# Tasks

- [x] Paused after the proposal: the maintainer read it and answered the open questions on 2027-01-01
- [x] Try that a service started by a command outlives the command and its terminal on Windows and Linux, and stop if it does not
  - [x] Windows 11 with Java 17, 2027-01-01: a service started with `ProcessBuilder` from a command that ended at once still answered after the command had ended, after the console host of its console was killed, and after the process tree of the caller was killed with `taskkill /T`. It made no difference whether it was started with `java` or `javaw`. A person closing a terminal window by hand was not tried.
  - [x] Ubuntu 24.04 under WSL 2 with Java 21, 2027-01-01: a service started plainly with `ProcessBuilder` ended when the terminal of the command was closed and when the caller's process group was killed. Started through `nohup` it outlived the closed terminal but not the killed group. Started through `setsid` it outlived both. The service is therefore started through `setsid` on Linux.
  - [-] macOS has no `setsid` command and is not tried: the hosted checks have not run, because the branch is not pushed. The service is started through `nohup` there, and the guide says what that means
- [x] Add the capability for the battle command line with its criteria (BCL-001 to BCL-010)
- [x] Build the service on the Battle Runner: one battle at a time, its state, and the result with what ran (BCL-001, BCL-002, BCL-005, BCL-006)
- [x] Build the four commands with JSON answers and exit codes (BCL-001, BCL-002, BCL-003, BCL-004, BCL-007)
  - [x] Describe the answers in a JSON Schema in the jar, and check every answer of the real commands against it (BCL-007)
- [x] Give the standings after the last finished round in the status (BCL-002)
- [x] Name the bot and carry its error lines when it does not connect (BCL-008)
- [x] Refuse a wrong key, a foreign host name and a foreign origin, and always give the server secrets (BCL-009)
- [x] Stop the launched bots when the service or the booter is killed (BCL-010)
  - [x] Let the server the Battle Runner starts end when the Battle Runner is gone. The tests found that a killed service left its server running, because the server only ends when it is told to
- [x] Hand out the web client from the service and give its address in the status (BCL-003)
  - [x] Wait for a bot without a bot file when it is in a battle with a bot that has one. The Battle Runner started such a battle with one bot. Its test had never run, because its test bot was not built, and the failure stopped the rest of the Battle Runner's integration tests
  - [x] Give each battle the speed its setup asks for. The Battle Runner never sent the speed to the server, so every battle ran as fast as it could and was hard to watch
- [x] Describe the service in the architecture overview, write the guide for the website and the changelog entry
  - [x] Add the jar to the files of a release and to the check that every released jar starts
  - [x] Add a hosted check that runs the tests on Linux, macOS and Windows. It has not run, because the branch is not pushed
- [x] Run the tests of the new module, the Battle Runner, the server, the booter and the Rumble, run the browser check, and export the evidence
  - [x] Run the integration tests of the Battle Runner, which had stopped at their second test. Four of them still fail for reasons this change does not touch: two about debug mode listen for the start of a battle after it has started, one test bot needs a newer Java than the one on this computer's path, and the fourth is that bot's team
