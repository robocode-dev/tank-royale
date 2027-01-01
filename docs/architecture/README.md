---
type: index
title: Architecture
---

# Architecture

ARCH-xxx: how the system is structured — C4 views (What), domain models and flows (How), with the decision records in [decisions/](../decisions/README.md) carrying the Why.

Layout: [c4-views/](c4-views/README.md) holds the hierarchical diagrams (system context → containers → components) with Structurizr DSL sources and generated SVGs; [models/message-schema/](models/message-schema/README.md) documents the WebSocket message contracts (source of truth: `/schema/schemas/`); [models/flows/](models/flows/README.md) documents the processes (battle lifecycle, bot connection, turn execution, event handling); [report/](report/README.md) holds architectural health reports produced by the audit skill.

New readers: start with the [System Context](c4-views/system-context.md), then the [Container view](c4-views/container.md), then the flow or schema closest to what you are changing. When structure, protocol, or processes change, update the matching record in the same change that alters the code.

Tank Royale ships official Bot APIs for Java, C#, Python, and TypeScript. The [Bot API runtime baseline decision](../decisions/ADR-061-bot-api-runtime-baselines.md) sets the versions that dependency updates must preserve for bot authors. TypeScript supports Node.js and provides a browser adapter for event-driven `BaseBot` code.

The [web client](../capabilities/CAP-027-web-client/README.md) shows live and recorded battles in the browser. The Swing client serves its files on this computer and tells the page which server to follow, and the page connects to that server directly. It reads a recording from a file the player opens without either of them, and gets the recording that the Swing client plays from the Swing client. The [web client decision](../decisions/ADR-065-web-client-beside-swing.md) says why there are two clients.

The [battle command line](../capabilities/CAP-036-battle-command-line/README.md) runs battles for scripts and agents. Its commands talk to a local service, a program of its own that the first command starts in the background. The service uses the Battle Runner to start a server and the booter for each battle, and it [owns the battle](../decisions/ADR-067-local-service-owns-battles-for-browser-and-command-line.md) because a command that has ended cannot. It also hands out the web client, so a running battle can be watched in a browser. The battle itself runs on the server, and the page connects to that server directly.

For Rumble, the [cross-repository design overview](../design/rumble/README.md) locates the catalog, client, result inbox and ranking projections. The [signed-in submission decision](../decisions/ADR-055-signed-in-contributors-send-rumble-results.md) confines the contributor’s GitHub credential to the host, which sends result batches as issues and reads published receipts. The [ingestion flow](../design/rumble/aggregation-and-dashboard.md) owns validation and publication.

The [Rumble participation architecture](../decisions/ADR-052-rumble-desktop-and-test-environments.md) uses shared desktop and headless modules and separate public and development environments. `lib:rumble` owns the host-side workflows, and `lib:bot-project` inspects and validates bot projects. `lib:rumble-protocol` defines the host and worker messages. The [battle worker](../capabilities/CAP-021-rumble-battle-worker/README.md) runs each pinned battle in a separate process without the host’s sign-in. The [participation design](../design/rumble/participation.md) describes the module dependency rules and environment boundaries.

All records below were authored pre-Cliewen and absorbed at CH-001 (`status: draft`, `provenance: inferred`); they are promoted to `verified` as they are checked against the code.

<!-- clue:index:start -->
- [ARCH-001 — System Context Diagram](c4-views/system-context.md) · `draft`
- [ARCH-009 — Battle Lifecycle Flow](models/flows/battle-lifecycle.md) · `draft`
- [ARCH-018 — Architectural Health Report](report/architectural-health-report.md) · `draft`
<!-- clue:index:end -->
