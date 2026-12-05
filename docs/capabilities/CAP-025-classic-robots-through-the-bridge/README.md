---
id: CAP-025
type: capability
goal: G-001
status: draft
links: [G-001, CAP-016]
title: Classic Robocode robots through the Robocode API bridge
---

# CAP-025 — Classic Robocode robots through the Robocode API bridge

Let someone with robots written for Classic Robocode bring them into a battle from the desktop program, without a terminal. The [Robocode API bridge](https://github.com/robocode-dev/robocode-api-bridge) turns compiled Classic robot jars into Tank Royale bots that run through a reproduction of the Classic robot API; it is published on its own, as an executable jar on GitHub and Maven Central.

The Classic Robocode Robots screen, opened from the Classic menu between the Config and Rumble menus, fetches the newest release of the bridge that runs with this Tank Royale when the person asks, checks its size, hash, version and compatibility before keeping it, imports a folder of robot jars or a Classic Robocode installation through it into a bot root of the program's own, adds that bot root to the bot root directories, and opens the bridge's problem form prefilled. It drives the bridge only through its versioned machine interface (`--json`), never by parsing text written for people. The stand-alone bridge and its own documentation stay the bridge project's; this capability is the desktop program's use of it. Fetching follows the [Rumble client](../CAP-016-rumble-client/README.md)'s fetching of the Rumble program.
