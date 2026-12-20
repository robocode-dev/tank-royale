package dev.robocode.tankroyale.rumble

import java.net.InetAddress
import java.net.URI
import java.net.UnknownHostException

/**
 * Where the Rumble reaches GitHub: its API, the raw repository files and the repository archives. The public GitHub
 * addresses are used unless the system property [PROPERTY] names a local test server by its literal loopback address,
 * such as `http://127.0.0.1:8080`, which then answers all three below `/api`, `/raw` and `/codeload`. Only a literal
 * loopback address is accepted, so the setting can never send a person's Rumble traffic to another machine; any other
 * value is ignored and the public addresses are used. A signed-in token is never sent to a test server.
 */
class GitHubAddresses private constructor(
    /** The API base, without a trailing slash. */
    val api: String,
    /** The base of raw repository files, followed by `/<owner>/<repository>/<ref>/<path>`. */
    val raw: String,
    /** The base of repository archives, followed by `/<owner>/<repository>/zip/<commit>`. */
    val codeload: String,
    /** True when the addresses are a local test server's. */
    val local: Boolean,
) {
    companion object {
        /** The system property that names a local test server. */
        const val PROPERTY = "rumble.github"

        /** The public GitHub addresses. */
        val PUBLIC = GitHubAddresses("https://api.github.com", "https://raw.githubusercontent.com", "https://codeload.github.com", local = false)

        /** The addresses for this program: a local test server when [PROPERTY] names a loopback one, else [PUBLIC]. */
        fun current(): GitHubAddresses = of(System.getProperty(PROPERTY))

        /** The addresses for the setting [value]: a local test server when it names a loopback one, else [PUBLIC]. */
        fun of(value: String?): GitHubAddresses {
            val base = value?.trim()?.takeIf { it.isNotEmpty() }?.removeSuffix("/") ?: return PUBLIC
            if (!isLoopback(base)) {
                System.err.println("The setting $PROPERTY is ignored, since it does not name a local address: $base")
                return PUBLIC
            }
            return GitHubAddresses("$base/api", "$base/raw", "$base/codeload", local = true)
        }

        /** True for an http or https address without a path, user, query or fragment whose host is a literal loopback address. */
        private fun isLoopback(base: String): Boolean {
            val uri = try {
                URI(base)
            } catch (e: java.net.URISyntaxException) {
                return false
            }
            if (uri.scheme !in setOf("http", "https") || uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) return false
            if (!uri.rawPath.isNullOrEmpty()) return false
            val host = uri.host?.removePrefix("[")?.removeSuffix("]") ?: return false
            // Only a literal address counts, never a name such as localhost, which a hosts file could point elsewhere.
            if (!LITERAL.matches(host)) return false
            return try {
                InetAddress.getByName(host).isLoopbackAddress
            } catch (e: UnknownHostException) {
                false
            }
        }

        /** An IPv4 address or an IPv6 address written as digits and colons, which [InetAddress] reads without a lookup. */
        private val LITERAL = Regex("""[0-9.]+|[0-9A-Fa-f:]*:[0-9A-Fa-f:.]*""")
    }
}
