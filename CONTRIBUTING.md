# Contributing Guide

Thank you for your interest in contributing to Robocode Tank Royale. This guide explains how to get involved, what to
expect, and how to make your contributions effective.

Bug reports, ideas, small fixes and better documentation are always welcome. If you would like a new feature, describe it first and wait for an answer before you write any code. Large pull requests for features that have not been agreed on are closed. We do not add Bot APIs for more languages, but you can [make one beside this project](#contributing-a-bot-api).

### Motivation behind Robocode

Robocode is a spare-time, non-profit project with these goals:

- Provide a [programming game] that’s genuinely fun while helping users develop programming and AI skills.
- Serve education: a platform for learning, with clear goals and obvious ways to benchmark performance.
- Encourage competition: events like [LiteRumble] (for the [original Robocode game](https://robocode.sourceforge.io/))
  are e-sports for programming games and a great way to showcase your skills.
- Make development enjoyable: building Robocode should be a fun way to learn and experiment.

### Guiding principles

Big changes to the core game rules and physics are a no-go.

Why:

- Rules and physics should remain stable. If you want new ones, fork the project and give it a new name.
- Large changes break backward compatibility, making it hard to mix older bots with newer versions.
- Drastic changes frustrate users who invested time mastering subtle details to gain a competitive edge.
- Documentation becomes harder when it must describe multiple behaviors side by side.

Robocode should evolve, but breaking changes must be avoided. Focus on improvements that align with the expectations of
most users. New features must remain backward compatible, and they start with [a description](#suggesting-a-feature).

## Roadmap

See the [roadmap] for upcoming ideas and directions.

Note: There's no timeline or ETA. Robocode is a spare-time project, not a full-time product.

## Project documentation

For background on how the project is built and why, see:

- [`docs/decisions/`](docs/decisions/) — Architecture Decision Records (the *why* behind major choices).
- [`docs/architecture/`](docs/architecture/) — C4 views, message schemas, and protocol/event flows.
- [`docs/design/`](docs/design/) — Design specifications (WebSocket protocol, game loop, etc.).
- [`docs/DEBUGGING-GUIDE.md`](docs/DEBUGGING-GUIDE.md) — Multi-layer debugging strategies (server, Bot API, live game).

## Developer Requirements

Before you start contributing code to Robocode Tank Royale, please note:

- **Dev Container:** It is strongly recommended to use the provided [devcontainer](.devcontainer) for a pre-configured
  development environment.
  See [Developing inside a Container](https://code.visualstudio.com/docs/devcontainers/containers) for details.
- **JDK Version:** You must use **JDK 17+** to build the project with Gradle.
- **Build Tools:** See the complete list of required tools in [DEVELOPMENT.md](DEVELOPMENT.md).

End users running Robocode only need Java 11 or newer, but developers building from source have different requirements.

When a change adds or updates a runtime, framework, or build tool, run the affected task in a fresh [Linux dev container](DEVELOPMENT.md#option-a-linux-dev-container).

## How to contribute

- **Support**
  - Answer questions when you can.
  - Be polite and constructive in discussions and reviews.
  - Participate in conversations: issues, bug reports, and feature requests.

- **Documentation**
  - All docs are Markdown in the repository. Fix typos, clarify wording, add missing content, and open
    a [pull request].
  - Documentation and communication use American English.

- **Bug reports**
  - Report issues you encounter.
  - Before filing, search for existing issues.
  - Include clear steps to reproduce, expected vs. actual behavior, and relevant logs or error messages. Add
    environment details (OS, Java version, etc.) when useful.
  - If you understand the cause, feel free to propose a small fix with a test in a [pull request].

- **Ideas for features**
  - Describe the feature first, see [Suggesting a feature](#suggesting-a-feature).

- **Trying things out**
  - Try new features and tell us what works and what does not.

## Suggesting a feature

Please send a good description instead of a finished implementation. Then we can find out together whether the feature is right for Robocode before anybody spends time on building it.

Search for existing requests first. Then open a [feature request], or start a [discussion] if the idea is still loose. We would like to know:

- What are you trying to do, and what stands in the way today?
- Who would it help? For example new players, experienced bot authors, teachers or people who run competitions.
- What would the user see and do? Give an example, such as a sketch or a few lines of bot code. You do not need to describe how to program it.
- Can it be done another way, or with what is there already?

### What happens then

The [maintainer] decides whether a feature becomes part of the project, and in what form. The answer can be yes, no or not now, or a suggestion to solve the problem in another way. The maintainer looks at these questions:

- Does it fit the game and its [guiding principles](#guiding-principles)?
- Is there a better or simpler way to get the same result?
- Does it fit the architecture and the technology the project already uses?
- Can it be tested well, and kept working for years by a very small team?
- If it changes the [Bot API], can all the official Bot APIs get it?

A good idea can still get a no. Every feature has to be maintained, tested and documented for as long as the project lives, and there are features the maintainer does not want to add. You are free to build it in a fork or a project of your own.

### Who builds it

The maintainer normally builds the features that get a yes, with written requirements and tests from the start. We cannot promise when. You can help by answering questions and trying the feature before it is released, and we will gladly mention you in the [changelog](CHANGELOG.md).

If you would like to build all or part of it yourself, say so in the issue, and agree with the maintainer on what to build and how to split it before you start.

## Agent-assisted contributions

AI tools are allowed, and they must follow [`AGENTS.md`](AGENTS.md). You are responsible for what they make. If you are not the maintainer, the section [Contributions from outside](AGENTS.md#contributions-from-outside) applies to you. Your tool may push to your own fork and open a pull request when you ask it to, and you do not need to install Cliewen.

### For the maintainer's agents

The docs corpus records the requirements and decisions for Tank Royale. Use Cliewen 0.34.0, the version used in CI. For a tracked change, commit the proposal before implementation and update the permanent docs before asking the maintainer to accept the reviewed commit locally. Follow the repository rules for publishing a change.

When upgrading, preview and apply `clue migrate` with the matching release binary. The workflow reference uses a numbered Cliewen release tag, and clue-version selects the same release. This repository's `.claude/skills` is a Git symlink to `../.agents/skills`; migration reports that it will not write through that boundary. Update the canonical `.agents/skills` files, verify the committed link target with `git ls-files -s .claude/skills` and `git show HEAD:.claude/skills`, and confirm both paths expose the same skill content when the checkout supports symlinks. Do not replace the mirror with a second independently maintained skill set. A checkout without symlink support must use the canonical `.agents/skills` path. The optional vision remains deliberately absent; it is not fabricated as part of an upgrade.

Agent instructions for this repo live in [`AGENTS.md`](AGENTS.md) and the
[`.agents/`](.agents/) directory — they tell the agent which conventions,
ADRs, and instruction files to load for each task type. See
[DEVELOPMENT.md](DEVELOPMENT.md#agent-assisted-development) for the full
setup and the list of slash-command skills (`/release`, `/update-deps`,
`/deploy-sample-bots`, etc.).

## Regarding pull requests

### What you can send without asking

- A fix for a bug, with a test that fails without the fix.
- Corrections and additions to the documentation.
- Other small changes that do not change what the program does for its users.

Everything else needs a yes from the [maintainer] in an issue or a discussion first, including new features, changes in behavior, new dependencies and larger refactorings.

### What happens to large pull requests

We close a large pull request that has not been agreed on without a full review, however good the code is. You are welcome to [describe the feature](#suggesting-a-feature) instead. Reviewing a large change takes a lot of time, and we want to be sure that the right thing is built.

### What a pull request needs

- Keep it small, with one purpose. Send separate pull requests for changes that have nothing to do with each other.
- Make sure that the code compiles, the existing tests pass and the application can be run.
- Add automated tests for what you change. If something can only be tried by hand, say why, and describe how you did it.
- Update the documentation when the change affects it, and add code comments where a decision is not obvious.
- Link to the issue or discussion, and explain how to check the change.
- Make a change to one official [Bot API] in all of them. They [must behave the same](#11-semantic-equivalence-hard-requirement).
- You may use AI tools, but they must follow the instructions in [`AGENTS.md`](AGENTS.md), and you must be able to explain every line you send. Some tools do not read that file by themselves, so check that yours does. See [Agent-assisted contributions](#agent-assisted-contributions).

## Regarding Bot APIs

### 1:1 Semantic Equivalence (Hard Requirement)

**All official Bot APIs must be 1:1 semantically equivalent to the Java Bot API**, which is the reference
implementation. This is a non-negotiable requirement for the following reasons:

- **Maintainability**: Cross-platform code must stay familiar and consistent across Java, .NET, Python, and TypeScript.
- **Testing**: Identical semantics allow test strategies and scenarios to be shared across platforms.
- **Documentation**: API documentation can be written once and adapted, not rewritten from scratch.
- **Learning**: Users moving between platforms should find the same concepts, methods, and behaviors.

**Why Java is the reference implementation:**

The classic Robocode API was originally written for Java, and Tank Royale remains loyal to this heritage. While there
are some changes and improvements, the Java Bot API is the most battle-tested implementation and serves as the
authoritative source for all other platform implementations.

**What 1:1 equivalence means:**

- Method names match (adjusted for language conventions: `camelCase` in Java/C#, `snake_case` in Python).
- Method signatures match (same parameters, same return types, same semantics).
- Blocking methods block, non-blocking (setter) methods queue actions for execution on `go()`.
- Event handlers have identical names and receive equivalent event objects.
- Default values, validation rules, and error handling are consistent.

**Allowed language-specific idioms:**

- Python and C# may use **properties** instead of Java's getter/setter methods (e.g., `bot.energy` instead of
  `bot.getEnergy()`).
- Naming conventions follow each language's standards (`camelCase` vs `snake_case` vs `PascalCase`).
- Language-specific constructs (decorators, attributes) may be used if they don't change semantics.

**Not allowed:**

- Different default values across platforms.
- Different method behavior (e.g., async in one API, sync in another).
- Missing methods or extra methods that don't exist in the Java reference.
- Different event firing order or timing.

If you have ideas that deviate from the Java reference, you're welcome to create your own Bot API in a separate
repository. The official Bot APIs prioritize consistency and maintainability over innovation.

### Contributing a Bot API

We do not add Bot APIs for more languages. The official Bot APIs are Java, .NET, Python and TypeScript, and pull requests with another one are closed, however good it is.

An official Bot API is work for as long as the project lives. Every change to the protocol or the Java Bot API has to be made and tested in all of them before it can be released, and each one also needs its own package, API reference, tutorial, sample bots and build jobs.

You are very welcome to make a Bot API for another language as a project of your own beside Robocode Tank Royale. We call these community Bot APIs. A community Bot API:

- lives in your own repository, not in a branch of this one, and you decide on its releases and documentation
- can work like the Java Bot API or in a completely different way, for example async, reactive or functional
- can be listed in the [API documentation](https://robocode.dev/api/apis.html) as maintained by the community, with the name of its maintainer and the schema version it is made for

Start a [discussion] to get yours listed.

Build it on the JSON schemas in [`schema/schemas`](schema/schemas), not on the Java code. The schemas are the contract with the server, so your Bot API only has to change when they do. The booter starts a bot from a `.cmd` or `.bat` script on Windows, or a `.sh` script elsewhere, together with a JSON config file. Any language that can be started from a shell script therefore works without changes here.

## Booters, GUIs, and servers

### Alternative booter/GUI

Alternative booters or GUIs are welcome in separate repositories. Please link them from this project.

### Server

The official server is the heart of the game; drop-in replacements are a no-go. You can, however, build services on top
of it (e.g., controllers for scheduling, ranking, analytics) in a separate repository.

[programming game]: https://www.makeuseof.com/tag/best-programming-games/

[LiteRumble]: https://literumble.appspot.com/

[pull request]: https://github.com/robocode-dev/tank-royale/pulls

[feature request]: https://github.com/robocode-dev/tank-royale/issues/new?template=feature_request.yml

[discussion]: https://github.com/robocode-dev/tank-royale/discussions

[Bot API]: https://robocode-dev.github.io/tank-royale/api/apis.html

[maintainer]: https://github.com/flemming-n-larsen "Mr. Robocode"

[roadmap]: https://github.com/robocode-dev/tank-royale/wiki/Roadmap

[original game]: https://robocode.sourceforge.io/
