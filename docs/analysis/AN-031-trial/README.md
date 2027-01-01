---
type: index
title: Trial of who owns each bot
---

# Trial of who owns each bot

The throwaway code behind the finding that [a separate owner should run battles for the local service](../AN-031-who-owns-each-bot-in-the-local-service.md). It is not product code, and no build or test uses it.

`run-trial.mjs` starts the servers, the bots and a browser, and prints what happened. `SessionTrial.java` is the small service it tries in both shapes. How to build and run them is at the top of `run-trial.mjs`. A run takes about a minute and needs Windows.
