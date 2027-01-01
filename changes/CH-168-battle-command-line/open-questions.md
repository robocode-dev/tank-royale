---
id: CH-168-open-questions
type: open-questions
status: open
links: [CH-168]
title: Open questions for running battles from the command line
---

# Open questions

1. **What is the program called?** Recommended: a new module `cli` that builds `robocode-tankroyale-cli-<version>.jar`, run as `java -jar robocode-tankroyale-cli-<version>.jar battle start ...`. The later jar without Swing can then take the same commands over. The Rumble command line keeps its own jar.

2. **Is it right to leave already connected bots out of this change?** Recommended: yes. Only folders take part now, and choosing a connected bot comes with starting battles from the browser, where the player can see and pick it. The limit with a bot of the same name is written down.

3. **Does the new jar ship with the next release?** Recommended: yes, marked as experimental like the web client, with a page on the website. The other choice is to keep it unreleased until battles can also be started from the browser.
