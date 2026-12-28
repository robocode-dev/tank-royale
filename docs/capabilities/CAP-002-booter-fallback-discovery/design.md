---
id: CAP-002-design
type: design
status: draft
links: [CAP-002]
title: Design notes for CAP-002 (booter-fallback-discovery)
provenance: inferred
reversal-cost: low
---

# CAP-002 design

No capability-local design was extracted at CH-001 — the design lives in the implementation and the architecture corpus (`docs/architecture/`, `docs/decisions/`). Pull design close to the criteria when this capability next changes.

## Team members

A team's `teamMembers` entry names a member by its folder or by its bot's name and version, such as `Corners 1.0.0`, which is how the Rumble writes them. Under the [decision that a team names each member by its folder or by its name and version](../../decisions/ADR-058-team-members-found-by-folder-or-identity.md), one function in the common library, `TeamMembers.find`, finds the member: a folder beside the team with exactly the entry's name, otherwise the one folder beside it whose bot file has that name and version joined by one space, otherwise nothing, with every matching folder named when there are several; the team's own folder is never a member. The booter starts each member from the folder it finds and logs a member it cannot find, still starting the others; the battle runner and the desktop program's boot progress use the same function, so every part of the engine agrees which folder a member is.

A .NET bot without a script is started with `dotnet run`, which builds it first. Copies started at the same time would build in the same folder and stop each other, so before a team is started, `BotBooter` builds each such bot that is in the team more than once (BFD-009). `DotNetBuilder` sends the output of the build to a file, because a process the build leaves behind could keep a pipe open. Bots with a script of their own are left to that script, and a bot that is in the team once is built by its own start, as before. The build has three limits. Bots that could not be built have no process, so the caller learns it from the error log and by waiting for its own time limit. Two teams with the same bot in each of them once are not covered, so their first start still depends on timing. The booter answers no other command while it builds, and a caller that kills only the booter leaves the build to finish by itself.
