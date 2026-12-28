# Changelog Guidelines

<!-- KEYWORDS: changelog, CHANGELOG.md, release notes, version, user-visible -->

## Audience

The changelog is written **for bot developers** — people who write bots using the Bot API.
It is **not** an internal maintenance log for the maintainer.

## What to include

- New features and capabilities a bot developer can use
- Bug fixes that affected observable bot behaviour
- Breaking changes with a migration path
- GUI or server changes that affect how developers run or debug their bots

## What to exclude

- Implementation details: thread models, internal timers, protocol internals, library choices
- Test additions or refactoring
- Build system, CI, or tooling changes with no user-visible effect
- Internal error fixes that were never visible to bot developers

## Tone and level of detail

Write from the bot developer's point of view:
- **Good:** `Fixed bots disconnecting from the server after ~80 seconds while paused at a debugger breakpoint.`
- **Bad:** `When a bot's JVM is fully suspended by a debugger, all threads — including the WebSocket client's I/O thread — are frozen, so the bot cannot respond to the server's periodic WebSocket ping frames. The server's connection-lost detection (60-second timeout) then closes the connection.`

One sentence per entry is usually enough. Add a second sentence only when the behaviour change requires the developer to act (e.g. a breaking change or a migration step).

## Format

```markdown
## [X.Y.Z] - YYYY-MM-DD - Short release title

Optional one-paragraph summary for significant releases.

### ✨ Features
### 🚀 Improvements
### 🐞 Bug Fixes
### 🔧 Changes
### ⚠️ Breaking Changes
```

- While preparing a version for release, its heading may use `Unreleased`. Before publishing any artifact or triggering `create-release`, replace it with the actual release date in `YYYY-MM-DD` format. The release workflow rejects an undated or `Unreleased` top entry.
- Group entries by the component where the change is visible to the developer: `Server`, `GUI`, `Bot API (…)`, `Runner`, `Sample bots`, etc. See [Grouping](#grouping).
- Reference the GitHub issue number when one exists: `#123: …`, at the start of the sub-point
- Omit sections that have no entries for the release.
- No `### 🧪 Tests` section — test changes are invisible to bot developers.

### Grouping

Write each component once per section, as a list item that ends with a colon, and put its entries below as sub-points indented by two spaces. Do this even when there is only one entry. Never repeat a component as a prefix, such as `- GUI: …` on several lines.

```markdown
### 🐞 Bug Fixes

- GUI:
  - The bot directories in the New Battle window are shown from the left again when the paths fit in the list.
  - #123: Text in a bot's console that sets several styles at once now gets all of them.

- Bot API (Java, .NET, Python, TypeScript):
  - `rescan()` in `onScannedBot` now restarts the handler when the bot is scanned again.

- Bot API (TypeScript):
  - `clearEvents()` no longer removes the bot's custom events.
```

- One sub-point per change. Do not join two changes in one sub-point.
- Leave a blank line between components.
- Bot API entries are grouped by the exact set of languages they apply to, in the order Java, .NET, Python, TypeScript. Put the group with the most languages first.
- When you add an entry, look for its component in the section first and add the sub-point there.
- Leave published releases as they are.

### Large releases

When a release changes how bots play in many ways, collect everything a bot author may have to act on in a section `### 🔍 Check your bot`, right after the summary and before the features. It is a plain list without components, with one item for each change and what to do about it. Do not repeat these items in the other sections. Refer to the section from there when a reader needs it.

Keep the other sections short in such a release: say what works now, and leave out how each fault showed itself. The history in Git has the longer text. The maintainer reads the shortened text before it replaces the longer one.
