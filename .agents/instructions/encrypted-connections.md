# Encrypted Connections (wss)

<!-- KEYWORDS: wss, TLS, SSL, certificate, HTTPS, reverse proxy, Caddy, nginx, remote server, WsUrl, truststore, keytool, SSLContext -->

## How it fits together

- The server speaks only `ws`. A reverse proxy in front of it provides `wss`. Do not add TLS to the server; the decision is in `docs/decisions/ADR-065-web-client-beside-swing.md`.
- The setup for people who run a server is in `web/docs/articles/encrypted-connections.md`. Keep it there, and link to it from other places.
- A certificate costs nothing and is only needed on the server's machine. The product, the build and the tests need no bought certificate, no domain name and no account.

| Part | Where the address is handled |
|---|---|
| Swing client | `WsUrl` completes and checks addresses, `ServerSettings` finds the secrets, `RemoteServer.status()` tells why a server cannot be used |
| Page in the browser | `web-ui/client/src/connection.ts`; it gets the complete address and the secret from the Swing client |
| Recorder and Battle Runner | `lib/client` `WebSocketClient`; takes `wss` as it is |
| Bots | `SERVER_URL`; each Bot API accepts `ws` and `wss` |

## Rules

- Never add a way to ignore a certificate that is not trusted, in the product or as a hidden setting, and never use a trust manager that accepts everything, not even in a test.
- Never commit a private key or a certificate. Tests make their own (see below).
- Complete or compare an address of a server only with `WsUrl`. Do not compare address texts: `wss://host` and `wss://host:443` are the same server, and a text comparison loses its secret.
- Default ports: 7654 for `ws`, 443 for `wss`. An address can have a path. The server accepts every path.
- Never show or log a secret together with an address.
- Java has its own list of trusted authorities and browsers use the one of the operating system, so the two can disagree about a certificate. Say so in texts about certificates.
- A browser never tells a page why a `wss` connection failed. The page can only name the certificate as a possible reason.

## Testing

| What | How |
|---|---|
| Swing client | `EncryptedConnectionTest` in `gui`, with `TestCertificate`, `EncryptingProxy` and `TestServer` beside it |
| The page | `page.test.ts` in `web-ui/client`, with `TestServer.start({certificate: makeCertificate()})` |
| Real browsers and a real battle | `node scripts/check-browsers.mjs` in `web-ui/client`; it has an encrypting proxy in front of a real server |

Both kinds of test certificate are made with the JDK's `keytool` in a temporary folder that is removed at once. Trust one only for a single action (`certificate.trusted { ... }`), never for the whole computer. Do not run `caddy trust` or change the certificates of the operating system or the JDK on somebody's computer without asking.

Test both sides: a trusted certificate connects, and an untrusted one and one for another address do not.

## Trying a real proxy on this computer

Run the server on a port of its own and put Caddy in front of it. `skip_install_trust` keeps Caddy from changing the computer's certificates, and `XDG_DATA_HOME` keeps its own ones in a temporary folder:

```
{
	admin off
	skip_install_trust
	auto_https disable_redirects
}
localhost:8443 {
	tls internal
	reverse_proxy localhost:7681
}
```

Caddy's authority is then in `caddy/pki/authorities/local/root.crt` below that folder. To trust it in one program only:

- **Java:** import it to a `trust.p12` with `keytool`, and set `JAVA_TOOL_OPTIONS="-Djavax.net.ssl.trustStore=... -Djavax.net.ssl.trustStorePassword=..."`. Programs started by the GUI inherit the variable, but not options from its command line. Use an absolute path: bots start in their own folders, and Java silently uses its normal list when the file is missing.
- **Node:** set `NODE_EXTRA_CA_CERTS` to the file.
- **Browser in a script:** use Playwright's `ignoreHTTPSErrors` for the trusted case, and leave it out for the untrusted one.

Remove the folder and stop the proxy afterwards.

## When a connection fails

1. Try the same server with `ws` past the proxy. If that fails too, it is not about encryption.
2. `RemoteServer.Status.CERTIFICATE_NOT_TRUSTED` comes from a `CertificateException` among the causes. `NOT_FOUND` with `wss` can also mean that the port does not encrypt.
3. Run Java with `-Djavax.net.debug=ssl:handshake` to see the certificates it received.
4. If a connection is lost after about a minute without a battle, look at the proxy's time limit for quiet connections. The server sends a ping each minute, except while a bot is stopped at a breakpoint.
