---
type: index
title: Design documents
---

# Design documents

Detailed design specifications that complement the decision records in [../decisions/](../decisions/README.md): ADRs stay focused on the decision, context, and rationale; the specs, flow details, diagrams, and examples that would bloat an ADR live here and are linked from the ADR's "More Information".

The [Rumble umbrella design](rumble/README.md) maps the community tournament across the client, bot catalog, result-data repository and dashboard. The [participation plan](../plans/P-007-rumble-participation.md) records the delivered public Beta flows and their verification. The [participation design](rumble/participation.md) describes the shared desktop and CLI behavior and account boundaries. In the [signed-in submission flow](../decisions/ADR-055-signed-in-contributors-send-rumble-results.md), the host sends batches and reads published receipts with the contributor’s limited sign-in. The browser form remains available for manual submission. The [ingestion flow](rumble/aggregation-and-dashboard.md) describes validation and publication-first receipts. Bot-source review follows the [official API runtime-dependency boundary](../decisions/ADR-050-official-bot-api-runtime-dependencies.md), and the [catalog capability design](../capabilities/CAP-014-rumble-bot-catalog/design.md) owns starter and validation details.

Capability-local design (how one capability works) belongs in that capability's `design.md` under [../capabilities/](../capabilities/README.md); records here cover cross-cutting design.

Documentation publishing keeps permanent and generated material on opposite sides of an explicit boundary: `/docs` contains only the Cliewen corpus, user-facing sources live under `web/docs`, and the disposable GitHub Pages tree is assembled under `build/pages`. See [CAP-012 design](../capabilities/CAP-012-user-documentation/design.md) and [PDR-014](../decisions/PDR-014-generated-documentation-outside-corpus.md).

<!-- clue:index:start -->
- [ARCH-020 — Real-Time Game Loop — Design Specification](game-loop-architecture.md) · `draft`
- [ARCH-021 — WebSocket Protocol — Design Specification](websocket-protocol.md) · `draft`
- [ARCH-022 — Rumble Design: Bot Submission and Handling](rumble/bot-submission.md) · `draft`
<!-- clue:index:end -->
