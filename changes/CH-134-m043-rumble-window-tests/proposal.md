---
id: CH-134
type: change
status: open
links: [P-008, M-043, CAP-016, G-004]
title: Exercise Rumble desktop journeys through GUI automation
---

Give the desktop window tests the Rumble journeys a participant actually uses: open the Rumble menu, browse the catalog and download a test bot into a temporary folder, and start and stop a contribution session from the Contribute battles screen. A catalog that cannot be read shows its error, and the person can try again and continue once it answers. The tests check the downloaded files and the session state, not only what the screen shows. This completes the plan step for Rumble journeys in the automated desktop GUI tests plan.

The suite must pass with the public GitHub endpoints unreachable and without any account or credential. The Rumble library builds its GitHub addresses itself: the catalog and repository files come from `raw.githubusercontent.com`, bot archives from `codeload.github.com`, and API answers from `api.github.com`. Add one test setting that sends all three to a local HTTP server instead. The setting accepts only a loopback address, so it cannot be used to redirect a person's Rumble traffic to another machine. Without it, every address stays exactly as it is today. A new criterion records that rule.

The contribution session runs as a separate program. The desktop program already uses a developer's own jar instead of fetching the released one when the existing developer setting names it. The tests use that setting with a small test program that speaks the session folder protocol: it reports a running session, takes the stop request the screen writes and reports the session as ended. No battle, container, sign-in or result submission happens. The real session program keeps its own tests.

Window tests use the stable control names and isolated profile of the existing local battle window test, and run through the same Gradle command on Windows and hosted Linux.

## Challenge

The assumption most likely to undermine this work is that a fake session program exercises the screen honestly. If the fake writes status files the real program would never write, the test passes while the real journey breaks. The cheapest test of that assumption is to build the fake's status from the library's own session types, so a change to the protocol breaks the fake at compile time, and to compare its files with those of a real session already recorded in the library's tests. If the screen needs behaviour that only a real worker produces, the journey stops at a started and stopped session and the gap is recorded in the plan.

A credible alternative is to run the real session program against the local fixture server. That would need a container runtime, an engine pin, a signed-in account and a result repository, which the plan explicitly keeps outside this suite.

An implementation could meet every criterion and still fail the participant if the download journey only ever used one tidy bot. The test bot is therefore a real zipped bot directory with a catalog entry, checksum and license, placed through the same download code a participant uses, and the test confirms that the files exist and the marker records the catalog checksum.

This change was proposed before the repository had a vision document. It supports the goal that Robocoders participate in Rumble without administering its infrastructure (G-004).
