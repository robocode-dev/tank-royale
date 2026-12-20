---
id: CH-134-tasks
type: tasks
status: open
links: [CH-134]
title: Tasks for Rumble GUI window tests
---

# Tasks

- [x] Add the criterion for the loopback-only GitHub address setting to the Rumble client criteria, with positive and negative unit evidence.
- [x] Route the catalog, archive, repository file and API addresses of the Rumble library through one place that applies the loopback-only setting, and keep the default addresses unchanged.
- [x] Give the Rumble menu, Download bots screen and Contribute battles screen controls that the tests use stable control names.
- [x] Add a local fixture server to the window tests that answers the catalog, the bot archive, the repository files and the API calls the screens make, and can fail the catalog on request.
- [x] Add a test session program built from the library's session types that reports a running session, takes a stop request and reports the session as ended.
- [x] Add a window test that opens the Rumble menu, sees the catalog error, recovers, downloads the test bot into a temporary folder and checks its files and marker.
- [x] Add a window test that starts a contribution session from the Contribute battles screen, sees it running, stops it and checks the session folder state.
- [ ] Run the window tests on Windows ten times in a row and check that no process or profile change is left behind.
- [ ] Run the window tests on hosted Linux ten times in a row and check the failure diagnostics.
- [x] Update the contributor guide for the window tests with the fixture server and test session program.
