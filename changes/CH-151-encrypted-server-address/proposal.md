---
id: CH-151
type: change
status: open
links: [P-009, M-057, CAP-027, ADR-065, G-001]
title: Use a server over an encrypted connection
---

A player can choose a remote server with an encrypted address (`wss`) in the Swing client, and watch its battles there and in the browser. It is the next part of the plan's milestone about watching live and recorded battles in a browser. Trying browsers on macOS and the experimental release remain after it.

## What was found

A trial with a real server and battle behind a small encrypting proxy on Windows showed:

- The page in the browser and the Java client that the Swing client and the recorder share already work over `wss`. In the browser, a battle was shown and was connected again by itself after the connection was cut.
- The Swing client stops it. Its dialogs for remote servers only accept addresses that start with `ws://`, and the code that completes an address turns `wss://host` into `ws://wss://host:7654`.
- If the server's certificate is not trusted, the page says that Tank Royale starts the server when a battle starts, and the Swing client says only that it cannot connect. Neither points at the certificate.
- The Swing client looks up a remote server's secret by its completed address. An address that was added without a port is therefore not found, and an empty secret is used. This can already happen with `ws://host`.

## What the player gets

- **`wss://` addresses can be added, edited, tested and used** like `ws://` addresses. An address without a scheme still means `ws`.
- **The usual port when none is written:** 443 for `wss`, and still 7654 for `ws`. An address may have a path, such as `wss://example.org/tankroyale`, because a proxy often serves several things from one address.
- **The right secret is used** whether or not the address was written with a port.
- **A message that helps.** The Swing client says when the server's certificate is not trusted, both when the player tests the server and when a battle cannot start. A browser does not tell a page why an encrypted connection failed, so the page says that the server may be down or that its certificate may not be trusted.
- **More time to connect** to an encrypted server. Today the Swing client gives up after half a second, which may be too short for a distant server.

- **A guide for those who run a server.** The website describes how to put a proxy with a free certificate in front of a server, with settings for two common proxies that have been tried, how to try it on one's own computer, and what to do when it does not work. The maintainer asked for this when approving the proposal, together with instructions for the agents that work in this repository.

Certificates are always checked, and there is no switch to ignore them. A server with a certificate from a public authority, such as Let's Encrypt, needs no setup by the player.

## How it is built

The change is in the Swing client's handling of server addresses, its dialogs and messages, and in one message on the page. The messages come in all the languages the Swing client has. The server, the protocol, the recorder and the Bot APIs do not change. The server itself still does not encrypt: a proxy in front of it does, as already decided for the web client.

The tests run a server behind an encrypting proxy with a certificate that is made for the test. No private key is stored in the repository. The settings in the guide are tried with the real proxies. The documentation of remote servers on the website and the changelog are updated.

## What could go wrong

- **Assumption most likely to fail:** that a certificate the browser trusts is also trusted by the Swing client. Java has its own list of trusted authorities and does not use the one of the operating system. A certificate from a company's or a player's own authority can therefore work in the browser and be refused by the Swing client. The message and the documentation say so.
- **Alternative:** let the Swing client also use the operating system's list. It differs between Windows, macOS and Linux and would need its own tests on each, so it waits until a player needs it.
- **More found while building:** a server whose address was edited moved to the end of the list, so another one became the selected one, and the Swing client handled every message twice after a connection was closed and made again. Both are corrected, because an edited `wss` address and a proxy that closes quiet connections make them more common.
- **It could meet every criterion and still fail the player** if real proxies behave in other ways than the small one in the tests, for example by closing a connection that has been quiet for a while. The trial with a real remote server later in the plan is made to find that.
- **Addresses that are already saved must keep working.** Saved `ws` addresses are not rewritten, and tests cover them with and without a port.

## What changes in the accepted requirements

New criteria for the web client (CAP-027). No accepted criterion changes. The Swing client's part is placed there too, because it is the Swing client that gives the page its server.

- **WEB-023, Integration:** the player adds a remote server with a `wss` address, with or without a port and with or without a path. The Swing client and the page both connect to it over the encrypted connection with the secret of that server, and show its battle. Saved `ws` addresses work as before.
- **WEB-024, Integration:** when the certificate is not trusted, neither client connects. The Swing client says that the certificate is the reason, and the page names it as a possible reason. Nothing offers to connect anyway.

## Not part of this change

- Encryption in the server itself.
- Bots that join over `wss`, and a trial with a server on another machine behind a real proxy. They have their own milestone later in the plan.
- Letting someone watch without being able to control the battle, which belongs to the same milestone.

## Human evidence

None is needed. Both criteria are tested automatically.
