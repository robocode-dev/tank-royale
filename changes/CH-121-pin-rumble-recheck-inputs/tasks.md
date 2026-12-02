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
- [ ] Record and implement the pinned TwinDuel team startup check (RBC-044).
- [ ] Verify the team check against development catalog entries using a compatible local image (RBC-044).
- [ ] Integrate the reviewed development implementation and record its published evidence.

The second development commit, `ad7962197b8eaf5e148272b5b170c0287646a410`, was checked with the pinned development catalog and moderation image in Docker Desktop on Windows. The reference battle and all 13 individual checks passed. The report marked three teams as pending. The complete Python suite ran 60 tests with two skips and no failures. Fixture tests cover a rejected battle, an infrastructure error, a failed reference battle and a source hash mismatch. The report includes outcome codes without raw bot output. The run did not change catalog status, send notifications or use the public Rumble.

The local development branch `m-040-pin-recheck-inputs` is at `ccdef993c68c6763da409f33d51907dfc018bff9`, based on `d44fc4dc90e2706d21077315e85dea0c19ffe743`. Its three focused fixtures passed. The repository suite ran 57 tests with two skips and no failures. The CLI produced a manifest with the same 16 active paths as the pinned development catalog, including three teams. Docker's Linux engine was unavailable locally. No bot was started and no public or development repository state was modified on GitHub.
