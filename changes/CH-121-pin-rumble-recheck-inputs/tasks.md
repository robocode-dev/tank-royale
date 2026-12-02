---
id: CH-121-tasks
type: tasks
status: open
links: [CH-121]
title: Prepare reproducible inputs for the development Rumble recheck
---

- [x] Record the criterion for immutable active-bot recheck inputs (RBC-042).
- [x] Implement the read-only manifest command in the development bot repository (RBC-042).
- [x] Run focused fixtures and generate a manifest against the development catalog without executing bots (RBC-042).
- [ ] Record the criterion for running the isolated recheck and separating outcomes (RBC-043).
- [ ] Implement and verify the read-only recheck of individual bots with the pinned image and source commit (RBC-043).
- [ ] Integrate the reviewed development implementation and record its published evidence.

The local development branch `m-040-pin-recheck-inputs` is at `ccdef993c68c6763da409f33d51907dfc018bff9`, based on `d44fc4dc90e2706d21077315e85dea0c19ffe743`. Its three focused fixtures passed. The repository suite ran 57 tests with two skips and no failures. The CLI produced a manifest with the same 16 active paths as the pinned development catalog, including three teams. Docker's Linux engine was unavailable locally. No bot was started and no public or development repository state was modified on GitHub.
