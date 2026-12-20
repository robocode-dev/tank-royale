package dev.robocode.tankroyale.rumble

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.PrintStream

class RumbleGitHubAddressesTest {

    private val commit = "a".repeat(40)

    private fun addressesOf(addresses: GitHubAddresses): List<String> = listOf(
        HttpGitHubApi(addresses = addresses).request("GET", "/repos/robocode-dev/rumble-bots-test/commits/HEAD", null, null).uri().toString(),
        GitHubCatalogSource(RumbleEnvironments.TEST, addresses).catalogUrl(commit).toString(),
        GitHubCatalogSource(RumbleEnvironments.TEST, addresses = addresses).archiveUrl(commit).toString(),
        GitHubResultDataSource(RumbleEnvironments.TEST, addresses = addresses).fileUrl("engine.json").toString(),
    )

    private fun quietly(block: () -> GitHubAddresses): Pair<GitHubAddresses, String> {
        val err = ByteArrayOutputStream()
        val original = System.err
        return try {
            System.setErr(PrintStream(err, true))
            block() to err.toString()
        } finally {
            System.setErr(original)
        }
    }

    @Test
    @Tag("RCL-177")
    @Tag("Unit")
    @Tag("Positive")
    fun testRCL177_UnitPositive_aLoopbackServerAnswersAllFourAndUnsetKeepsThePublicAddresses() {
        assertEquals(
            listOf(
                "https://api.github.com/repos/robocode-dev/rumble-bots-test/commits/HEAD",
                "https://raw.githubusercontent.com/robocode-dev/rumble-bots-test/$commit/bots/index.json",
                "https://codeload.github.com/robocode-dev/rumble-bots-test/zip/$commit",
                "https://raw.githubusercontent.com/robocode-dev/rumble-data-test/main/engine.json",
            ),
            addressesOf(GitHubAddresses.of(null)),
        )
        assertEquals(GitHubAddresses.PUBLIC, GitHubAddresses.of("  "))

        // The setting itself: the clients built with their defaults follow the system property.
        val before = System.getProperty(GitHubAddresses.PROPERTY)
        try {
            System.setProperty(GitHubAddresses.PROPERTY, "http://127.0.0.1:8123")
            assertEquals("http://127.0.0.1:8123/api/user", HttpGitHubApi().request("GET", "/user", null, null).uri().toString())
            assertEquals("http://127.0.0.1:8123/codeload/robocode-dev/rumble-bots-test/zip/$commit", GitHubCatalogSource(RumbleEnvironments.TEST).archiveUrl(commit).toString())
            assertEquals("http://127.0.0.1:8123/raw/robocode-dev/rumble-data-test/main/engine.json", GitHubResultDataSource(RumbleEnvironments.TEST).fileUrl("engine.json").toString())
            System.clearProperty(GitHubAddresses.PROPERTY)
            assertEquals("https://api.github.com/user", HttpGitHubApi().request("GET", "/user", null, null).uri().toString())
            assertEquals("https://codeload.github.com/robocode-dev/rumble-bots-test/zip/$commit", GitHubCatalogSource(RumbleEnvironments.TEST).archiveUrl(commit).toString())
        } finally {
            if (before == null) System.clearProperty(GitHubAddresses.PROPERTY) else System.setProperty(GitHubAddresses.PROPERTY, before)
        }

        listOf("http://127.0.0.1:8123", "http://127.0.0.1:8123/", "http://[::1]:8123", "https://127.0.0.2:8123").forEach { base ->
            val local = GitHubAddresses.of(base)
            assertTrue(local.local, base)
            val root = base.removeSuffix("/")
            assertEquals(
                listOf(
                    "$root/api/repos/robocode-dev/rumble-bots-test/commits/HEAD",
                    "$root/raw/robocode-dev/rumble-bots-test/$commit/bots/index.json",
                    "$root/codeload/robocode-dev/rumble-bots-test/zip/$commit",
                    "$root/raw/robocode-dev/rumble-data-test/main/engine.json",
                ),
                addressesOf(local),
            )
        }
    }

    @Test
    @Tag("RCL-177")
    @Tag("Unit")
    @Tag("Negative")
    fun testRCL177_UnitNegative_anyOtherAddressIsIgnoredWithAWarningAndNoTokenReachesALocalServer() {
        listOf(
            "http://example.com:8123", "http://localhost:8123", "http://10.0.0.1:8123", "http://127.0.0.1.example.com", "ftp://127.0.0.1:8123",
            "http://127.0.0.1:8123/path", "http://user@127.0.0.1:8123", "http://127.0.0.1:8123?x=1", "not an address",
        ).forEach { value ->
            val (addresses, warning) = quietly { GitHubAddresses.of(value) }
            assertEquals(GitHubAddresses.PUBLIC, addresses, value)
            assertTrue(warning.contains(GitHubAddresses.PROPERTY), value)
        }

        val local = HttpGitHubApi(addresses = GitHubAddresses.of("http://127.0.0.1:8123"))
        listOf(local.request("GET", "/user", "secret-token", null), local.request("POST", "/repos/a/b/issues", "secret-token", "{}")).forEach { request ->
            assertFalse(request.headers().firstValue("Authorization").isPresent)
            assertFalse(request.uri().toString().contains("secret-token"))
        }
        assertEquals("Bearer secret-token", HttpGitHubApi(addresses = GitHubAddresses.PUBLIC).request("GET", "/user", "secret-token", null).headers().firstValue("Authorization").get())
    }
}
