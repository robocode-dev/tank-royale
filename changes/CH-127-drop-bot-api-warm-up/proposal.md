---
id: CH-127
type: change
status: open
links: [ADR-060, AN-028]
title: Record that warming up the Bot APIs is not needed
---

# Record that warming up the Bot APIs is not needed

The first-turn timeout decision ([ADR-060](../../docs/decisions/ADR-060-first-turn-timeout.md)) lists "warming up the Bot APIs only" as an alternative and says it "remains worth doing separately". [AN-028](../../docs/analysis/AN-028-first-turn-cold-start-in-the-four-bot-apis.md) has since measured the cold first turn of all four Bot APIs: Java, .NET and TypeScript use about 13 to 18 ms in turn 1 of the first round and at most 27 ms, Python nothing visible, and none of them anything measurable in later rounds. That is far below the 300 ms first-turn timeout, so a warm-up before ready would change nothing a bot can notice. AN-028 concludes that warm-up is not pursued, and the decision still points the other way.

**What changes.** The warm-up alternative in ADR-060 says that, with the first-turn timeout in place, the Bot APIs' cold start fits easily in turn 1, and that warm-up is not needed. It links AN-028 for the numbers. Nothing else in the decision changes: no rule, default, criterion or code.

The maintainer chose this on 2026-12-08, after a review of AN-028 found that the analysis and the decision disagreed. This change serves no plan: it is plan-less bookkeeping that follows the first-turn timeout.

**Allocation.** The change identity was allocated through the repository's Git coordination remote (`origin`, branch `clue/id-allocator`). The work stays on a local branch until the maintainer asks for it to be pushed.

## Challenge

The assumption that could undermine this is that SpinBot's cold start represents every bot. A bot that loads many more Bot API classes in turn 1 could take longer, but what a bot adds is its own setup, which a Bot API warm-up cannot remove either; AN-027 measured heavy robots' setup and found that 300 ms covers it. A credible alternative is to keep warm-up open as "not needed for now", but that leaves an open recommendation that no measurement supports, and a later need would come with its own measurement and change.
