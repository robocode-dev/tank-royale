---
id: CH-126-tasks
type: tasks
status: open
links: [CH-126]
title: Add a first-turn timeout to the game rules
---

- [x] Spec-first pause: the maintainer reviews this proposal before implementation starts (requested practice for large builds, 2026-12-07); the maintainer told implementation to start on 2026-12-07.
- [x] Record the first-turn allowance as a decision: every round, absolute microseconds, 300 ms default, the omitted-field rule, and the rejected alternatives, linked from ADR-012 and ADR-025.
- [x] Add protocol criteria in CAP-006 before implementation: turn 1 of every round uses `firstTurnTimeout` and later turns use `turnTimeout`; an omitted field gives the larger of the default and `turnTimeout`; a setup with `firstTurnTimeout` below `turnTimeout` is rejected.
- [x] Add `firstTurnTimeout` and `isFirstTurnTimeoutLocked` to `game-setup.schema.yaml` and regenerate the schema classes for every language.
- [x] Add `DEFAULT_FIRST_TURN_TIMEOUT_MICROS = 300_000` to the rule defaults and every game type preset, and raise `CURRENT_BEHAVIOR_VERSION` to 3.
- [x] Server: carry the field through its game setup model and mapper, validate it, and schedule turn 1 of each round with it; cover the criteria, including a later round and an omitted field, and check debug and breakpoint modes still behave (they pause and resume the same timer, and every reschedule goes through `resetTurnTimeout`).
- [x] Client library, runner `BattleSetup`, and GUI presets and rules dialog: carry and edit the field, with tests.
- [x] Bot APIs (Java, .NET, Python, TypeScript): expose the value beside the turn timeout in `GameSetup` and its mapper, with tests updated alike; the mocked servers need no change, since a game setup without the field must report the turn timeout.
- [x] Documentation: the turn timing and game rules pages, ADR-025's defaults, and a changelog entry that says in plain words that the new behavior version starts a new Rumble ranking period.
- [x] Measure: repeat the bridge's real-conditions run of AN-727 against a local build pair of this change and record the result in an analysis; revise the default if heavy robots still skip turn 1. Done in AN-027: no turn-1 skips remained, so the default stays.
