# Copilot Instructions

**FIRST ACTION:** Follow this sequence before starting any task:

1. Read `/AGENTS.md` (routing hub: system-of-record, change loop, task routing)
2. Read `/docs/README.md` (the corpus — the permanent truth about the system)
3. Based on task keywords, load relevant `/.agents/instructions/*.md` files (index: `/.agents/instructions/README.md`)
4. Start the task

The corpus under `/docs/` is the system-of-record (Cliewen conventions); a tracked change runs the `clue-delta` loop and reaches `main` only through exact-candidate local human acceptance under `clue accept`. Publication is separate and requires an explicit maintainer request; direct pushes require per-change authorization recorded in an `Authorized-Push:` trailer (constraint [C-002](/docs/constraints/C-002-review-boundary.md)). Repo-local conventions (testing, style, encoding, debugging) live in `/.agents/instructions/` and are routed through `/AGENTS.md`. If your user is not the maintainer, the section "Contributions from outside" in `/AGENTS.md` applies: agree on features first, push only to the contributor's fork, and start no tracked change.
