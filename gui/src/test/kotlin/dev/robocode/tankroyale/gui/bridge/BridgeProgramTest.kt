package dev.robocode.tankroyale.gui.bridge

import dev.robocode.tankroyale.rumble.ApiResponse
import dev.robocode.tankroyale.rumble.GitHubApi
import dev.robocode.tankroyale.rumble.ProgramDownload
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.io.ByteArrayInputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

class BridgeProgramTest : FunSpec({
    tags(Tag("Unit"))

    val bytes = "the bridge jar".toByteArray()
    val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    fun version(v: String = "1.0.0", minimum: String = "1.4.0", major: String = "1") = BridgeVersion(v, "abc", "1.5.0", minimum, major, "11")

    fun release(tag: String = "v1.0.0", name: String = "robocode-api-bridge-1.0.0.jar", digest: String? = "sha256:$sha", size: Long = bytes.size.toLong()) =
        """{"tag_name":"$tag","assets":[{"name":"$name","size":$size${digest?.let { ",\"digest\":\"$it\"" } ?: ""}}]}"""

    fun api(status: Int, body: String) = object : GitHubApi {
        override fun get(path: String, token: String?) = ApiResponse(status, body).also { path shouldBe "/repos/robocode-dev/robocode-api-bridge/releases/latest" }
        override fun postJson(path: String, token: String, json: String) = throw UnsupportedOperationException()
        override fun patchJson(path: String, token: String, json: String) = throw UnsupportedOperationException()
    }

    fun program(dir: Path, api: GitHubApi, content: ByteArray = bytes, answer: BridgeVersion? = version(), tankRoyale: String = "1.5.1") =
        BridgeProgram(dir, tankRoyale, api, ProgramDownload { ByteArrayInputStream(content) }, BridgeVersionAsking { answer })

    test("CRB-001: Positive: the latest release's jar is kept once its size, hash, version and compatibility check out").config(tags = setOf(Tag("CRB-001"))) {
        val dir = Files.createTempDirectory("bridge-program")
        val bridge = program(dir, api(200, release()))

        val plan = bridge.plan().shouldBeInstanceOf<BridgePlan.Needed>()
        plan.url shouldBe "https://github.com/robocode-dev/robocode-api-bridge/releases/download/v1.0.0/robocode-api-bridge-1.0.0.jar"
        val fetched = bridge.fetch(plan).shouldBeInstanceOf<BridgeFetch.Fetched>()

        fetched.status.jar shouldBe dir.resolve("bridge/robocode-api-bridge.jar")
        Files.readAllBytes(fetched.status.jar).contentEquals(bytes) shouldBe true
        bridge.plan().shouldBeInstanceOf<BridgePlan.Current>()
        Files.list(dir.resolve("bridge")).use { it.count() } shouldBe 1L
    }

    test("CRB-001: Negative: a release, file or hash that does not check out is refused and leaves nothing").config(tags = setOf(Tag("CRB-001"))) {
        val dir = Files.createTempDirectory("bridge-program")
        program(dir, api(404, "")).plan().shouldBeInstanceOf<BridgePlan.Unavailable>().reason.problem shouldBe BridgeProblem.NO_RELEASE
        program(dir, api(403, "")).plan().shouldBeInstanceOf<BridgePlan.Unavailable>().reason.problem shouldBe BridgeProblem.RATE_LIMITED
        program(dir, api(200, release(name = "other.jar"))).plan().shouldBeInstanceOf<BridgePlan.Unavailable>().reason.problem shouldBe BridgeProblem.NO_FILE
        program(dir, api(200, release(digest = null))).plan().shouldBeInstanceOf<BridgePlan.Unavailable>().reason.problem shouldBe BridgeProblem.NO_HASH
        program(dir, api(200, release(size = 500L * 1024 * 1024))).plan().shouldBeInstanceOf<BridgePlan.Unavailable>().reason.problem shouldBe BridgeProblem.TOO_BIG
        val offline = object : GitHubApi {
            override fun get(path: String, token: String?): ApiResponse = throw IOException("offline")
            override fun postJson(path: String, token: String, json: String) = throw UnsupportedOperationException()
            override fun patchJson(path: String, token: String, json: String) = throw UnsupportedOperationException()
        }
        program(dir, offline).plan().shouldBeInstanceOf<BridgePlan.Unavailable>().reason.problem shouldBe BridgeProblem.OFFLINE

        val plan = program(dir, api(200, release())).plan().shouldBeInstanceOf<BridgePlan.Needed>()
        program(dir, api(200, release()), content = "changed bytes!".toByteArray()).fetch(plan)
            .shouldBeInstanceOf<BridgeFetch.Failed>().reason.problem shouldBe BridgeProblem.HASH_MISMATCH
        program(dir, api(200, release()), content = "short".toByteArray()).fetch(plan)
            .shouldBeInstanceOf<BridgeFetch.Failed>().reason.problem shouldBe BridgeProblem.DOWNLOAD_FAILED
        program(dir, api(200, release()), content = bytes + bytes).fetch(plan)
            .shouldBeInstanceOf<BridgeFetch.Failed>().reason.problem shouldBe BridgeProblem.DOWNLOAD_FAILED
        program(dir, api(200, release()), answer = null).fetch(plan)
            .shouldBeInstanceOf<BridgeFetch.Failed>().reason.problem shouldBe BridgeProblem.BAD_ANSWER
        program(dir, api(200, release()), answer = version(minimum = "1.6.0")).fetch(plan)
            .shouldBeInstanceOf<BridgeFetch.Failed>().reason.problem shouldBe BridgeProblem.INCOMPATIBLE
        program(dir, api(200, release()), answer = version(major = "2")).fetch(plan)
            .shouldBeInstanceOf<BridgeFetch.Failed>().reason.problem shouldBe BridgeProblem.INCOMPATIBLE
        Files.exists(dir.resolve("bridge/robocode-api-bridge.jar")) shouldBe false
        Files.list(dir.resolve("bridge")).use { it.count() } shouldBe 0L

        // An earlier good copy survives a failed update.
        program(dir, api(200, release())).fetch(plan).shouldBeInstanceOf<BridgeFetch.Fetched>()
        val newer = program(dir, api(200, release("v1.1.0", "robocode-api-bridge-1.1.0.jar"))).plan().shouldBeInstanceOf<BridgePlan.Needed>()
        program(dir, api(200, ""), content = "broken".toByteArray()).fetch(newer).shouldBeInstanceOf<BridgeFetch.Failed>()
        Files.readAllBytes(dir.resolve("bridge/robocode-api-bridge.jar")).contentEquals(bytes) shouldBe true
    }
})
