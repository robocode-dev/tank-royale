package dev.robocode.tankroyale.botapi;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * The message about a failed connection tells the address and the reason, and never the secret.
 */
@Tag("RCV-003")
@Tag("Integration")
@Tag("Negative")
class FailedConnectionTest {

    private static final String SECRET = "the-secret-of-the-server";
    private static final String PASSWORD = "for-the-test";

    @TempDir
    Path directory;

    @Test
    void testRCV003_IntegrationNegative_tellsThatTheServerDoesNotAnswer() throws IOException {
        int port;
        try (var socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        assertThat(messageFor("ws://localhost:" + port))
                .contains("ws://localhost:" + port, "does not answer").doesNotContain(SECRET);
    }

    @Test
    void testRCV003_IntegrationNegative_tellsThatTheHostNameIsUnknown() {
        assertThat(messageFor("ws://no-such-host.invalid:7654"))
                .contains("ws://no-such-host.invalid:7654", "host name is unknown").doesNotContain(SECRET);
    }

    @Test
    void testRCV003_IntegrationNegative_tellsThatTheCertificateIsNotTrusted() throws Exception {
        try (var server = encryptingServer()) {
            var url = "wss://localhost:" + server.getLocalPort();
            assertThat(messageFor(url)).contains(url, "certification path").doesNotContain(SECRET);
        }
    }

    private static String messageFor(String url) {
        var bot = new BaseBot(new BotInfo("Test", "1.0", List.of("Author"), null, null, null, null, null, null, null),
                URI.create(url), SECRET) {
        };
        var error = assertThrows(BotException.class, bot::start);
        assertThat(error.getCause()).isNotNull();
        return error.getMessage();
    }

    /** Starts a server with a certificate for localhost that nobody trusts. The JDK's own tool makes it. */
    private ServerSocket encryptingServer() throws Exception {
        var file = directory.resolve("key.p12");
        var keytool = Path.of(System.getProperty("java.home"), "bin", "keytool").toString();
        var process = new ProcessBuilder(keytool, "-genkeypair", "-keyalg", "EC", "-dname", "CN=localhost",
                "-ext", "san=dns:localhost", "-storetype", "PKCS12", "-alias", "server",
                "-keystore", file.toString(), "-storepass", PASSWORD).inheritIO().start();
        assertThat(process.waitFor()).isZero();

        var keys = KeyStore.getInstance("PKCS12");
        try (var in = Files.newInputStream(file)) {
            keys.load(in, PASSWORD.toCharArray());
        }
        var managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        managers.init(keys, PASSWORD.toCharArray());
        var context = SSLContext.getInstance("TLS");
        context.init(managers.getKeyManagers(), null, null);

        var server = context.getServerSocketFactory().createServerSocket(0);
        var thread = new Thread(() -> {
            try (var client = (SSLSocket) server.accept()) {
                client.startHandshake();
            } catch (IOException ignored) {
                // the bot does not trust the certificate
            }
        });
        thread.setDaemon(true);
        thread.start();
        return server;
    }
}
