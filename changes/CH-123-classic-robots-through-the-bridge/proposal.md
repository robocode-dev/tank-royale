---
id: CH-123
type: change
status: open
links: [CAP-025, G-001]
title: Let the desktop program fetch the Robocode API bridge and import Classic Robocode robots through it
---

# Classic Robocode robots in the desktop program, through the bridge

This change is plan-less: no Tank Royale plan holds it. It is the Tank Royale half of the Robocode API bridge's GUI milestone (the bridge's M-150), which the maintainer chose on 2026-12-05 to deliver in Tank Royale 1.5.1. It proceeds under the goal of a programming game for learning and competition (G-001): thousands of robots written for Classic Robocode can fight in Tank Royale.

## Why

The Robocode API bridge 1.0.0 was published on 2026-12-05. It turns compiled Classic Robocode robot jars into Tank Royale bots and runs them through a reproduction of the Classic robot API. Today a person must download the bridge, run it with `java -jar` in a terminal, and add the bot directory it prints under Config > Bot Root Directories. The maintainer wants the desktop program to do this, so that someone with a folder of Classic robots can get them into a battle without a terminal. The bridge was given a versioned machine interface (`--json`) before publication for this purpose, so the desktop program reads results instead of parsing text written for people.

## What changes

- **A Classic Robocode robots screen**, opened from a new item in the Battle menu. It shows whether the bridge is installed and which version, lets the person choose a folder of robot jars or a Classic Robocode installation, and imports it.
- **Fetching the bridge.** At first use, and when the person asks to check for an update, the program asks GitHub for the bridge's published releases newer than the installed one, newest first. For each it takes the one file `robocode-api-bridge-<version>.jar`, downloads it under a temporary name, compares its size and SHA-256 with what GitHub reports, asks it for its version and compatibility with `--version --json`, and keeps the newest that runs with this Tank Royale: its Tank Royale minimum is at most this program's version and its compatible major version is this program's major version. A newer bridge that needs a later Tank Royale is passed over for the next older one, so a Tank Royale release keeps getting the newest bridge it can run. After an update, a bot root imported before is imported again from its remembered sources: every generated bot loads the bridge's runtime from the bot root's one shared `lib` folder, so this swaps that library, and regenerates the bots' own files only where the new bridge needs it. Any failure leaves no file and keeps an earlier good copy. This follows the desktop program's fetching of the Rumble program, and the person is asked before anything is downloaded, with the size shown.
- **Importing.** The program runs the bridge with the chosen source, a bot root of its own under the user's data folder, and `--json`, with the Java the program uses to start bots, off the event thread. It shows each robot jar's result: imported, reused or failed with its error. It adds the bot root to the bot root directories, enabled, so the imported robots appear in the battle dialog like other bots. The bridge's error codes become plain messages, such as a missing full JDK, which also says how to fix it.
- **Reporting a problem.** For a robot that failed or that behaves differently than in Classic, the screen opens the bridge's problem form in the browser, prefilled with the bridge, Tank Royale and Java versions, the operating system, the robot jar's name and SHA-256 and the import summary. The person reviews and edits everything in the browser before submitting. Paths are not prefilled, and long logs are not put in the address.
- **A new capability** with its criteria, and texts in English, Danish, Spanish and Catalan. The user documentation gains a page on Classic Robocode robots, and the changelog records the feature under 1.5.1.

The stand-alone bridge stays as it is; this change only drives the published jar.

## Challenge

The assumption most likely to fail is that the Java the desktop program starts bots with is a full JDK. Many people run Tank Royale with a JRE. The bridge reports `missing-jdk` with a stable code, and the screen turns it into a message that names the Java it found and what to install; the import then stops without changing anything. The credible alternative is to bundle or download a JDK, which is far more than this change should take on.

A second risk is GitHub's request limit and the person being offline. Fetching follows the Rumble program's handling: a plain message, nothing changed, and an installed bridge keeps working offline.

The cheapest useful test is unit tests of the fetch with a fake GitHub (missing release, missing hash, wrong size, wrong hash, incompatible bridge, interrupted download), of reading the bridge's documents, and of the prefilled form address, plus the maintainer's trial on Windows: fetch, import a folder with a team, battle, re-import after a bridge update. If the trial shows that importing through the screen leaves robots that do not start where the stand-alone command works, the change stops.

An implementation could pass these tests and still fail the person: an import that succeeds but whose robots never appear in the battle dialog because the bot root was not added or not enabled. The criteria therefore require the imported robots to be selectable for a battle, and the trial checks it.

## Direction supplied by the maintainer

On 2026-12-05 the maintainer chose the Battle menu for the screen's menu item, and asked to implement the change without a further review of the proposal.

## Human evidence

CRB-006, the trial on Windows, was carried out on 2026-12-05 on the maintainer's Windows 11 machine with Eclipse Temurin JDK 25 as `JAVA_HOME`, the desktop program built from this change in Danish, and the published bridge 1.0.0. At the maintainer's direction ("du må gerne styre skærmen", and "go" for the last part), a Claude Code agent operated the program while the maintainer watched; the maintainer's settings were backed up before and restored after.

- Kamp > Classic Robocode-robotter... opened the screen, which said the bridge was not installed. Installér broen... asked "Hent Robocode API-broen 1.0.0 (2,8 MB) fra GitHub?", and after OK the screen said "Robocode API-broen 1.0.0 er installeret" and offered Søg efter opdatering....
- Importing `C:\Code\M-149 walkthrough\inputs\robot jars` listed all four jars as imported, MyFirstTeam with its team entry and members, and said "4 robot-jar(s) er klar".
- Rapportér et problem... with the team jar selected opened the bridge's problem form with the robot jar's name and SHA-256, bridge version 1.0.0 and the import summary filled in, and no path from the computer. It was not submitted.
- New Battle first showed no bots in its folder list, because the list is scrolled to its right end and the long path of the imported bots pushed every shorter path out of view. With the paths right-aligned, fixed in this change, the list showed the maintainer's own bots and the imported ones.
- Walls, SpinBot and the MyFirstTeam entry booted; the five team members joined as MyFirstTeam 1.0. In the battle the team's leader scanned and its droids fired, alongside Walls and SpinBot, until the battle was stopped at turn 450 of round 1.
