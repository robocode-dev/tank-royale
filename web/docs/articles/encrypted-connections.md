# Setting up a Server with an Encrypted Connection (wss)

A Tank Royale server speaks plain WebSocket (`ws://`). That is fine on your own computer and on a home network you trust. If the server can be reached from the internet, use an encrypted connection (`wss://`). Otherwise, others on the way can read the server's secrets and use them to control your battles.

The server does not encrypt by itself. You put a small web server, a *reverse proxy*, in front of it. The proxy has the certificate, talks `wss://` with the outside world and passes everything on to the server on the same machine.

```mermaid
flowchart LR
    GUI["GUI"] -- "wss, port 443" --> Proxy
    Browser["Web browser"] -- "wss, port 443" --> Proxy
    Bots["Bots"] -- "wss, port 443" --> Proxy
    subgraph machine["The server's machine"]
        Proxy["Reverse proxy"] -- "ws, port 7654" --> Server["Tank Royale server"]
    end
```

## What does a certificate cost?

Nothing. [Let's Encrypt](https://letsencrypt.org/) gives certificates away, and a proxy such as [Caddy](https://caddyserver.com/) gets and renews them by itself. You need a domain name that points at the machine. If you do not have one, services such as [DuckDNS](https://www.duckdns.org/) offer a free subdomain.

You only need a certificate if you run a server with `wss://`. Players who connect to it need none, and neither does anyone who plays on their own computer.

## Setting up the server

### 1. Start the server with secrets

Choose two long random secrets: one for those who may watch and control battles, and one for bots.

```
java -jar robocode-tankroyale-server-x.y.z.jar --port=7654 --controller-secrets=<controller secret> --bot-secrets=<bot secret>
```

::: warning
Without secrets, anyone who finds the address can control the battles. Encryption hides what is sent, but does not decide who may connect. Everyone who has the controller secret can both watch and control.
:::

### 2. Close the server's own port

The server listens on all network addresses of the machine. Let the firewall block port 7654 from outside, so that the proxy is the only way in. Open port 443, and port 80 if your proxy needs it to get the certificate.

### 3. Set up the proxy

Use one of these. Replace `tankroyale.example.org` with your own domain name.

**Caddy** needs only this in its `Caddyfile`. It gets the certificate itself and handles WebSocket without more settings:

```
tankroyale.example.org {
	reverse_proxy localhost:7654
}
```

**nginx** needs a certificate, for example from [Certbot](https://certbot.eff.org/), and has to be told to pass WebSocket on:

```nginx
map $http_upgrade $connection_upgrade {
    default upgrade;
    ''      close;
}

server {
    listen 443 ssl;
    server_name tankroyale.example.org;
    ssl_certificate     /etc/letsencrypt/live/tankroyale.example.org/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/tankroyale.example.org/privkey.pem;

    location / {
        proxy_pass http://127.0.0.1:7654;
        proxy_http_version 1.1;
        proxy_set_header Upgrade $http_upgrade;
        proxy_set_header Connection $connection_upgrade;
        proxy_set_header Host $host;
        proxy_read_timeout 1h;
    }
}
```

The `map` block goes in the `http` section, beside the `server` block. `proxy_read_timeout` keeps nginx from closing the connection when no battle is running.

If the proxy serves other things as well, you can give the server a path of its own, such as `wss://example.org/tankroyale`. The server accepts any path, so the proxy does not have to remove it. In Caddy, write `handle /tankroyale* { ... }` around `reverse_proxy`. In nginx, write `location /tankroyale`.

## In an organization or at a competition

Companies, clubs, schools, universities and other organizations can share one server, so that everybody's bots meet in the same battles. A competition can run the same way.

- **Who gets which secret.** Give the players the *bot secret* only. Their bots can then join, but the players cannot start or stop battles. Keep the *controller secret* for the organizer, such as a teacher or whoever runs the competition. The organizer runs the battles in the GUI and can show them on a big screen. You cannot yet let somebody watch without also letting them control the battles. The organizer can record battles and share the recordings, which players can play in their own GUI.
- **Where the bots run.** Each player's bot runs on the player's own computer and connects out to the server, usually on port 443. That works from most networks, and no port has to be opened on the players' computers. The server never runs the players' code.
- **The certificate.** If you have an IT department, ask there first. Many organizations already have certificates for their own domain and can give you a name such as `tankroyale.example.org`. If you get the certificate and its key as files, tell Caddy to use them. The certificate file must also have the certificates of the authority in between, if there are any:

```
tankroyale.example.org {
	tls /path/to/certificate.pem /path/to/key.pem
	reverse_proxy localhost:7654
}
```

- **A server that only your own network can reach.** Let's Encrypt can still give you a certificate if the name belongs to a public domain, but you have to prove that you own the domain with a [DNS record](https://letsencrypt.org/docs/challenge-types/#dns-01-challenge) instead of a visit to the server.
- **A certificate from the organization's own authority.** Computers managed by the organization often trust it already, but Java and Node.js do not. See [Certificates from a private authority](#certificates-from-a-private-authority). A certificate from a public authority saves the players that work. Only Python on a Mac needs one step, which is described there.
- **A small group in one room** can do without encryption on a network you trust. Start the server with secrets, and use `ws://` with the machine's name or address and port 7654.

What to give the players:

```bash
export SERVER_URL=wss://tankroyale.example.org
export SERVER_SECRET=<bot secret>
```

In the Windows command prompt, write `set` instead of `export`. Then the player starts the bot as described in [Debugging](debug.md).

## Connecting

### The GUI and the web browser

Open the server options in the GUI, choose the remote server, and add its address and secrets. See [Remote Server](gui-configuration.md#remote-server).

```
wss://tankroyale.example.org
```

You can leave out the port when it is 443. **Test** tells you whether the GUI can reach the server. The page you open with **Open in Browser (experimental)** uses the same address and secret.

### Bots

A bot gets the address and the bot secret from two environment variables:

```bash
export SERVER_URL=wss://tankroyale.example.org
export SERVER_SECRET=<bot secret>
```

## Trying it on your own computer

You can try `wss://` without a domain name. For `localhost`, Caddy makes a certificate that it signs itself:

```
localhost:8443 {
	tls internal
	reverse_proxy localhost:7654
}
```

The address is then `wss://localhost:8443`. Nobody trusts such a certificate until you tell them to.

Caddy keeps the certificate of its own authority as `pki/authorities/local/root.crt` in its [data directory](https://caddyserver.com/docs/conventions#data-directory). The command `caddy trust` adds it to the certificates of your operating system, and `caddy untrust` removes it again. The next section tells what each program needs.

## Certificates from a private authority

This is for certificates that an organization or your own Caddy has signed. Certificates from a public authority, such as Let's Encrypt, need none of it, with one exception: Python from [python.org](https://www.python.org/) on a Mac trusts no certificates at all until you have run `Install Certificates.command` in its folder under Applications once. In the examples, `root.crt` is the certificate of the authority.

| Program | What it trusts | How to add the authority |
|---|---|---|
| Web browser | The certificates of the operating system. Firefox may also need its own setting. | Add it to the operating system. |
| GUI and Java bots | Java's own list | See below. |
| .NET bots | The certificates of the operating system | Add it to the operating system. |
| Python bots | The certificates of the operating system on Windows, and those of OpenSSL on other systems | Set `SSL_CERT_FILE=/path/to/root.crt` |
| TypeScript bots | The list in Node.js | Set `NODE_EXTRA_CA_CERTS=/path/to/root.crt` |

For Java, put the authority's certificate in a file of its own, and let the program use that file:

```bash
keytool -importcert -alias caddy -file root.crt -keystore trust.p12 -storepass changeit
java -Djavax.net.ssl.trustStore=/path/to/trust.p12 -Djavax.net.ssl.trustStorePassword=changeit -jar robocode-tankroyale-gui-x.y.z.jar
```

A program started this way trusts only the certificates in that file. The bots and the recorder that the GUI starts are programs of their own and do not get the setting. To give it to them too, put both options in the environment variable `JAVA_TOOL_OPTIONS` before you start the GUI. Write the full path to `trust.p12`, because each bot starts in its own folder. Java does not say so if the file is missing, but uses its normal list instead. Java then prints a line about the variable each time a program starts, so the GUI may open the Booter Error Log with these lines. They are harmless.

## When it does not work

| What you see | Likely reason |
|---|---|
| The GUI says that the certificate is not trusted | The certificate has expired, belongs to another name than the one in the address, or comes from an authority Java does not know. If the browser accepts it and the GUI does not, it is most likely the last one, or the proxy does not send the whole certificate chain. With nginx, use `fullchain.pem`. |
| The page in the browser has no connection to the server | A browser does not tell a page why an encrypted connection failed. Open the address with `https://` instead of `wss://` in the browser to see what it says about the certificate. |
| The GUI says that it cannot connect | The proxy does not run, the firewall blocks its port, the port in the address is wrong, or the proxy does not pass WebSocket on. With nginx, check the `Upgrade` and `Connection` lines. An address with `wss://` must lead to the proxy, not directly to port 7654. |
| **Test** finds the server, but the connection is closed at once | The secret is wrong. |
| The connection is lost after a quiet minute | The proxy closes quiet connections. Give it a longer time limit, such as `proxy_read_timeout` in nginx. |
| A bot says that the certificate is not trusted, is self-signed or has no valid certification path | The certificate comes from an authority that the bot's programming language does not know. See [Certificates from a private authority](#certificates-from-a-private-authority). |
| A Python bot on a Mac says `CERTIFICATE_VERIFY_FAILED` | Python from python.org has no trusted certificates yet. Run `Install Certificates.command` in the folder of that Python under Applications. |

There is no setting to ignore a certificate that is not trusted. It would let anyone on the way pretend to be your server.
