---
id: CAP-031-design
type: design
status: draft
links: [CAP-031]
title: Design notes for CAP-031 (secrets of the local server)
---

# CAP-031 design

`LocalSecretsPanel` is the part of the Server Options that shows the secrets. `ServerSettings` keeps them in `server.properties`, where they can also be edited. The file can hold several of each kind; the panel shows the one the Swing client uses itself and says that there are more. Renewing replaces all of them by one of each.

A server knows only the secrets it was started with, so `Server.renewLocalSecrets()` stops the bots and starts a running server again. Saving a server setting normally asks the player whether to start the server again. When the secrets are renewed that question is left out, because the player has just answered it, and a server with other secrets than the settings would refuse the Swing client itself.

`ServerProcess` remembers the settings a server was started with, and the question is asked only when they differ from the present ones. Cancel in the Server Options brings back the settings from when it was opened, except renewed secrets and what is set in other dialogs.

Turning the secrets on also makes the ones that are missing, in the same save. Otherwise they would be made when they are first read, which would be a second change of the settings and a second question.
