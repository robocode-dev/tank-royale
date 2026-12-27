---
id: CH-151-tasks
type: tasks
status: open
links: [CH-151]
title: Tasks for using a server over an encrypted connection
---

# Tasks

The maintainer approved the content of the proposal in conversation on 2026-12-27 before implementation, and added the guide for other developers and the agent instructions.

- [x] Complete and check `ws` and `wss` addresses in one place, with tests of ports, paths and saved addresses
- [x] Find the secret of a remote server whether or not its address has a port
- [x] Accept `wss` in the dialogs for adding and editing a remote server
- [x] Give an encrypted connection more time, and tell an untrusted certificate from other failures
- [x] Write the messages in all languages of the Swing client, and the message on the page
- [x] Test the Swing client and the page against a server behind an encrypting proxy, with a trusted and an untrusted certificate
- [x] Check that the runtime in the installers can make encrypted connections
- [x] Write the guide for those who run a server, tried with Caddy and nginx, and the agent instructions
- [x] Update the design of the web client, the website's page about remote servers and the changelog
- [x] Add the criteria, digest, verify and hand over
