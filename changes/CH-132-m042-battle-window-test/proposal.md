---
id: CH-132
type: change
status: open
links: [P-008, CAP-017, G-001]
title: Exercise local battles through GUI automation
---

Extend the GUI CLI so agents can inspect visible buttons, lists, combo boxes, tables, and text components, and select list or combo-box entries. Redact password, secret, token, credential, and verification-code values from inspection output, including credentials in server URLs. Give the New Battle controls stable names.

Use those controls to exercise New Battle with temporary copies of bundled bots. Check that an empty Custom roster cannot start, that a one-round Custom battle shows results for all four included bots, and that TwinDuel disables Start Battle with three or five selected bots and enables it with four. This enforces the GUI TwinDuel rule that exactly four bot participants fill its four slots, as CAP-017 specifies. Run the same window-test task on Windows and hosted Linux.

Keep the packaged server compatible with Clikt's interface bridge so the GUI can start its local server. The current R8 release invocation produces bytecode that fails JVM verification.

Keep bot discovery separate from the Boot process so a directory scan cannot prevent the selected bots from starting.

Keep bot copies, the profile, and diagnostics in temporary or build locations so the test leaves a contributor's normal profile unchanged.

This change was proposed before the repository had a vision document. It supports the goal of helping programmers learn by building bots that compete (G-001).
