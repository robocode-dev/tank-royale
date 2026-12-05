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

    fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    fun jarBytes(version: String) = "the bridge jar $version".toByteArray()

    fun version(v: String = "1.0.0", minimum: String = "1.4.0", major: String = "1") = BridgeVersion(v, "abc", "1.5.0", minimum, major, "11")

    /** A release on GitHub: its tag, whether it is a draft or pre-release, and its jar asset unless [asset] is false. */
    fun release(v: String, prerelease: Boolean = false, digest: Boolean = true, asset: Boolean = true, size: Long? = null): String {
        val bytes = jarBytes(v)
        val assets = if (!asset) "" else """{"name":"robocode-api-bridge-$v.jar","size":${size ?: bytes.size}${if (digest) ",\"digest\":\"sha256:${sha(bytes)}\"" else ""}}"""
        return """{"tag_name":"v$v","draft":false,"prerelease":$prerelease,"assets":[$assets]}"""
    }

    fun api(status: Int, vararg releases: String) = object : GitHubApi {
        override fun get(path: String, token: String?): ApiResponse {
            path shouldBe "/repos/robocode-dev/robocode-api-bridge/releases?per_page=30"
            return ApiResponse(status, "[" + releases.joinToString(",") + "]")
        }
        override fun postJson(path: String, token: String, json: String) = throw UnsupportedOperationException()
        override fun patchJson(path: String, token: String, json: String) = throw UnsupportedOperationException()
    }

    /** A program whose downloads serve each release's own bytes, and whose bridge files answer [answers] by version. */
    fun program(dir: Path, api: GitHubApi, answers: Map<String, BridgeVersion?> = emptyMap(), content: ((String) -> ByteArray)? = null) =
        BridgeProgram(
            dir, "1.5.1", api,
            ProgramDownload { url -> val v = Regex("v([0-9.]+)/").find(url)!!.groupValues[1]; ByteArrayInputStream(content?.invoke(v) ?: jarBytes(v)) },
            BridgeVersionAsking { jar ->
                val text = String(Files.readAllBytes(jar))
                val v = text.removePrefix("the bridge jar ")
                if (v in answers) answers[v] else if (text.startsWith("the bridge jar ")) version(v) else null
            },
        )

    test("CRB-001: Positive: the newest release that runs with this Tank Royale is kept once it checks out, and only a newer one is offered").config(tags = setOf(Tag("CRB-001"))) {
        val dir = Files.createTempDirectory("bridge-program")
        val bridge = program(dir, api(200, release("1.0.0"), release("1.1.0-rc1".replace("-rc1", ""), prerelease = true), release("1.2.1"), release("1.3.0")),
            answers = mapOf("1.3.0" to version("1.3.0", minimum = "1.6.0")))

        val plan = bridge.plan().shouldBeInstanceOf<BridgePlan.Needed>()
        plan.candidates.map { it.version } shouldBe listOf("1.3.0", "1.2.1", "1.0.0")
        plan.newest.url shouldBe "https://github.com/robocode-dev/robocode-api-bridge/releases/download/v1.3.0/robocode-api-bridge-1.3.0.jar"
        val fetched = bridge.fetch(plan).shouldBeInstanceOf<BridgeFetch.Fetched>()

        // 1.3.0 needs Tank Royale 1.6.0, so the newest one that runs with 1.5.1 is kept.
        fetched.status.version.version shouldBe "1.2.1"
        fetched.status.jar shouldBe dir.resolve("bridge/robocode-api-bridge.jar")
        Files.list(dir.resolve("bridge")).use { it.count() } shouldBe 1L
        val again = bridge.plan().shouldBeInstanceOf<BridgePlan.Needed>()
        again.candidates.map { it.version } shouldBe listOf("1.3.0")

        val upToDate = program(dir, api(200, release("1.0.0"), release("1.2.1")))
        upToDate.plan().shouldBeInstanceOf<BridgePlan.Current>().status.version.version shouldBe "1.2.1"

        val botRoot = Path.of("data", "classic-robots")
        ClassicRobotsImport.refreshArguments(botRoot) shouldBe listOf("--output", botRoot.toString())
    }

    test("CRB-001: Negative: releases, files or hashes that do not check out are refused and leave nothing").config(tags = setOf(Tag("CRB-001"))) {
        val dir = Files.createTempDirectory("bridge-program")
        program(dir, api(404)).plan().shouldBeInstanceOf<BridgePlan.Unavailable>().reason.problem shouldBe BridgeProblem.NO_RELEASE
        program(dir, api(403)).plan().shouldBeInstanceOf<BridgePlan.Unavailable>().reason.problem shouldBe BridgeProblem.RATE_LIMITED
        program(dir, api(200, release("1.0.0", asset = false))).plan().shouldBeInstanceOf<BridgePlan.Unavailable>().reason.problem shouldBe BridgeProblem.NO_RELEASE
        program(dir, api(200, release("1.0.0", digest = false))).plan().shouldBeInstanceOf<BridgePlan.Unavailable>()
        program(dir, api(200, release("1.0.0", size = 500L * 1024 * 1024))).plan().shouldBeInstanceOf<BridgePlan.Unavailable>()
        program(dir, api(200, release("1.0.0", prerelease = true))).plan().shouldBeInstanceOf<BridgePlan.Unavailable>()
        val offline = object : GitHubApi {
            override fun get(path: String, token: String?): ApiResponse = throw IOException("offline")
            override fun postJson(path: String, token: String, json: String) = throw UnsupportedOperationException()
            override fun patchJson(path: String, token: String, json: String) = throw UnsupportedOperationException()
        }
        program(dir, offline).plan().shouldBeInstanceOf<BridgePlan.Unavailable>().reason.problem shouldBe BridgeProblem.OFFLINE

        val plan = program(dir, api(200, release("1.0.0"))).plan().shouldBeInstanceOf<BridgePlan.Needed>()
        program(dir, api(200), content = { jarBytes(it).reversedArray() }).fetch(plan)
            .shouldBeInstanceOf<BridgeFetch.Failed>().reason.problem shouldBe BridgeProblem.HASH_MISMATCH
        program(dir, api(200), content = { "short".toByteArray() }).fetch(plan)
            .shouldBeInstanceOf<BridgeFetch.Failed>().reason.problem shouldBe BridgeProblem.DOWNLOAD_FAILED
        program(dir, api(200), content = { jarBytes(it) + jarBytes(it) }).fetch(plan)
            .shouldBeInstanceOf<BridgeFetch.Failed>().reason.problem shouldBe BridgeProblem.DOWNLOAD_FAILED
        program(dir, api(200), answers = mapOf("1.0.0" to null)).fetch(plan)
            .shouldBeInstanceOf<BridgeFetch.Failed>().reason.problem shouldBe BridgeProblem.BAD_ANSWER
        program(dir, api(200), answers = mapOf("1.0.0" to version("1.0.0", major = "2"))).fetch(plan)
            .shouldBeInstanceOf<BridgeFetch.Failed>().reason.problem shouldBe BridgeProblem.INCOMPATIBLE
        Files.exists(dir.resolve("bridge/robocode-api-bridge.jar")) shouldBe false
        Files.list(dir.resolve("bridge")).use { it.count() } shouldBe 0L

        // An earlier good copy survives an update that no release can satisfy, and an older release is never offered.
        program(dir, api(200)).fetch(plan).shouldBeInstanceOf<BridgeFetch.Fetched>()
        val newer = program(dir, api(200, release("1.1.0"))).plan().shouldBeInstanceOf<BridgePlan.Needed>()
        program(dir, api(200), answers = mapOf("1.1.0" to version("1.1.0", minimum = "1.6.0"))).fetch(newer)
            .shouldBeInstanceOf<BridgeFetch.Failed>().reason.problem shouldBe BridgeProblem.INCOMPATIBLE
        Files.readAllBytes(dir.resolve("bridge/robocode-api-bridge.jar")).contentEquals(jarBytes("1.0.0")) shouldBe true
        program(dir, api(200, release("0.9.0"))).plan().shouldBeInstanceOf<BridgePlan.Current>()
    }
})
