---
id: CH-140-tasks
type: tasks
status: open
links: [CH-140]
title: Interrupt interruptible event handlers in every Bot API
---

- [x] Write CAP-026 with EVH-001 to EVH-003, retire TBA-109 and correct the requirement text above TBA-070.
- [x] Make a failing Python test fail the Python test run.
- [x] Extend the shared scenarios: two event types with one priority, a handler interrupted inside another, a mark that does not carry over, and `rescan()` (EVH-001, EVH-002, EVH-003).
- [x] Repair the Java event queue and `rescan()` (EVH-001, EVH-002, EVH-003).
- [x] Port the repair to .NET (EVH-001, EVH-002, EVH-003).
- [x] Port the repair to Python (EVH-001, EVH-002, EVH-003).
- [x] Rebuild the TypeScript event queue on Java's model, with tests for a round's last events and for `clearEvents()` (EVH-001, EVH-002, EVH-003).
- [x] Correct the API documentation, the event-handling description, the test registry and the changelog.
- [x] Run every Bot API's tests, the full build, and the bridge's probe battle with the repaired Java Bot API.
