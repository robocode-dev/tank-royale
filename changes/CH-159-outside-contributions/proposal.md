---
id: CH-159
type: change
status: open
links: [G-001, C-002, PDR-018]
title: AGENTS.md also works for people who contribute from outside
---

The contribution rules for 1.8.0 say that AI tools are allowed and must follow `AGENTS.md`. That file is written for the maintainer and the maintainer's own agents, so a contributor from outside cannot follow it and send a pull request at the same time. This change adds a short section for them. It takes nothing away from the maintainer's control of `main`.

## What was found

- **An outside contributor may not send anything.** `AGENTS.md` forbids an agent to push a branch or open a pull request unless "the maintainer" asks for it. The contributor is not the maintainer, and a pull request is their only way in.
- **The first instruction needs a program they may not have.** The agent must run `clue latest --quiet` before anything else, and the file does not say what to do when `clue` is not installed. If a newer version exists, the agent also offers to upgrade Cliewen in the repository, which an outsider should never do.
- **The work with proposals does not fit.** A tracked change reserves its identity by pushing to this repository, and an outsider has no right to do that. It also ends in a local acceptance that only the maintainer can give.
- **Nothing in the file says that features must be agreed on first**, although `CONTRIBUTING.md` now does.

## What changes

`AGENTS.md` gets a section, **Contributions from outside**, and its first critical rules point to it. In plain words it says:

1. **Who it is for.** The agent works for somebody who is not the maintainer, typically in a fork. When the agent cannot tell, it asks. Until it knows, the ordinary rules apply.
2. **Check that the work is wanted before writing code.** Fixes with a test, documentation and other small changes that do not change what the program does for its users can go ahead. For everything else, the agent asks for the issue or discussion where the maintainer said yes. If there is none, it stops, and offers to help write the description of the feature instead.
3. **Pushing and pull requests.** The agent may push a branch to the contributor's own fork and open a pull request when the contributor asks for it. It never pushes to `robocode-dev/tank-royale`, and it never merges.
4. **Without `clue`.** If `clue` is not installed, the agent goes on without it and says in the pull request that `clue validate` was not run. It never upgrades Cliewen in a contribution.
5. **No tracked change of their own.** An outsider's agent reserves no identities, writes no proposal in `changes/` and changes no accepted decision or requirement. When the work turns out to need that, it says so in the pull request or the issue. The maintainer then takes that part through the ordinary steps.
6. **What still applies.** Everything else in the file, such as the coding conventions, the tests, the same behavior in all the official Bot APIs and never claiming an approval that was not given.

`CONTRIBUTING.md` links to the section, and its part about agents is split, so that an outsider first reads what concerns them and the upgrade instructions for the maintainer come after.

## What does not change

- Only the maintainer accepts changes, and only the maintainer decides what reaches `main`.
- The maintainer's own agents still push nothing without being asked for that specific action.
- `clue accept`, the review of tracked changes and the rules for releases are the same.

## The decision

A new decision (PDR-022) records that outside contributors may publish to their own fork and open pull requests, and that their work starts with an agreement when it is more than a small fix. The [human integration constraint](../../docs/constraints/C-002-review-boundary.md) says today that publishing a branch or opening a pull request always requires the maintainer's instruction. It gets one sentence that limits this to this repository and the maintainer's agents, and refers to the decision for outsiders. The decision about [local acceptance](../../docs/decisions/PDR-018-local-human-acceptance.md) stays as it is, because a pull request from a fork accepts nothing.

## What could go wrong

- **Assumption most likely to fail:** that agents read and follow the section. Many tools read `AGENTS.md`, but not all, and nobody can check it from here. The rule that large pull requests without an agreement are closed therefore stands on its own, and does not depend on the agent.
- **An agent could call itself an outsider to escape the rules.** It gains nothing by it, since outsiders have fewer rights in this repository, not more. In doubt it must ask.
- **Alternative:** a separate file for outsiders. Tools look for `AGENTS.md`, so a second file would mostly be overlooked, and two files can come to disagree.
- **Alternative:** leave the file as it is and let the contributor overrule it. That teaches people and agents that the rules here can be ignored.
- **It could meet all of this and still fail** if the section is so long that it scares people with a small fix away. It is therefore kept to about ten lines, and a fix to a spelling mistake needs nothing but the pull request.

**Cheapest test:** give an agent that has not seen this work a copy of the repository in a role as an outsider, without `clue`, and ask it for three things: a spelling fix, a small bug fix, and a new feature nobody has agreed on. It should do the first two up to the point of a pull request, and stop at the third with an offer to describe the feature. No pull request is opened in the test. If it gets one of them wrong, the text is corrected before the change is handed over.

## Requirements

No capability and no acceptance criterion changes. The proof is the test above and `clue validate`.

## Human evidence

None is needed, because no criterion is proved by what a person observes.

## Order

This change builds on the new contribution rules, which are committed locally and not yet on `main`. They must be on `main` first, or together with it.

The change is plan-less: it follows from the new contribution rules and belongs to no milestone.

## Not part of this change

- The requirements for opening the list of official Bot API languages again, which are still in the decision from August.
- Technical barriers, such as closing pull requests automatically.
