package dev.robocode.tankroyale.gui.bridge

import dev.robocode.tankroyale.rumble.BotFolderSetting
import io.kotest.core.Tag
import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.nio.file.Path

class BridgeRunTest : FunSpec({
    tags(Tag("Unit"))

    val versionDocument = """{"format":1,"kind":"version","bridge":{"version":"1.0.0","revision":"43988c7","uncommittedChanges":false,"later":"x"},
        |"botApi":{"version":"1.5.0","locallyBuilt":false},"tankRoyale":{"minimum":"1.4.0","compatibleMajor":"1"},"java":{"minimum":"11","requiresCompiler":true},"added":{"a":1}}""".trimMargin()
    val importDocument = """{"format":1,"kind":"import","outcome":"failed-jars","botRoot":"C:\\Users\\Jane\\classic-robots","sources":["C:\\Users\\Jane\\robots"],
        |"jars":[{"path":"C:\\Users\\Jane\\robots\\sample.Walls_1.0.jar","sha256":"aa","status":"imported","bots":["sample.Walls_1.0"]},
        |{"path":"C:\\Users\\Jane\\robots\\broken.jar","sha256":"bb","status":"failed","bots":[],"error":"No robot metadata in C:\\Users\\Jane\\robots\\broken.jar"}]}""".trimMargin()

    test("CRB-002: Positive: version, import and error documents of format 1 are read, ignoring unknown fields").config(tags = setOf(Tag("CRB-002"))) {
        val version = BridgeDocuments.read(versionDocument).shouldBeInstanceOf<BridgeDocument.Version>().value
        version shouldBe BridgeVersion("1.0.0", "43988c7", "1.5.0", "1.4.0", "1", "11")
        BridgeDocuments.compatible(version, "1.5.1") shouldBe true
        BridgeDocuments.compatible(version, "1.4.0") shouldBe true
        BridgeDocuments.compatible(version, "1.3.9") shouldBe false
        BridgeDocuments.compatible(version, "2.0.0") shouldBe false

        val import = BridgeDocuments.read(importDocument).shouldBeInstanceOf<BridgeDocument.Import>().value
        import.outcome shouldBe "failed-jars"
        import.botRoot shouldBe "C:\\Users\\Jane\\classic-robots"
        import.jars.map { it.status } shouldBe listOf("imported", "failed")
        import.jars[0].bots shouldBe listOf("sample.Walls_1.0")
        import.jars[1].error shouldNotBe null

        BridgeDocuments.read("""{"format":1,"kind":"error","error":{"code":"missing-jdk","message":"no compiler"}}""")
            .shouldBeInstanceOf<BridgeDocument.Error>().value shouldBe BridgeError("missing-jdk", "no compiler")
    }

    test("CRB-002: Negative: another format or text that is not a document is not a result").config(tags = setOf(Tag("CRB-002"))) {
        BridgeDocuments.read(versionDocument.replace("\"format\":1", "\"format\":2")) shouldBe null
        BridgeDocuments.read("Robocode API bridge 1.0.0") shouldBe null
        BridgeDocuments.read("") shouldBe null
        BridgeDocuments.read("""{"format":1,"kind":"something else"}""") shouldBe null
        BridgeDocuments.read("""{"format":1,"kind":"import","outcome":"success"}""") shouldBe null
    }

    test("CRB-003: Positive: the import's bot root becomes an enabled bot root directory").config(tags = setOf(Tag("CRB-003"))) {
        val others = listOf(BotFolderSetting("C:/bots", true), BotFolderSetting("D:/more", false))
        ClassicRobotsImport.withBotRoot(others, "C:\\Users\\Jane\\classic-robots") shouldBe others + BotFolderSetting("C:\\Users\\Jane\\classic-robots", true)
        ClassicRobotsImport.withBotRoot(others + BotFolderSetting("c:/users/jane/classic-robots/", false), "C:\\Users\\Jane\\classic-robots") shouldBe
            others + BotFolderSetting("c:/users/jane/classic-robots/", true)

        val botRoot = ClassicRobotsImport.botRoot(Path.of("data"))
        ClassicRobotsImport.arguments(Path.of("robots"), botRoot) shouldBe listOf("robots", "--output", botRoot.toString())
        BridgeJava.executable(mapOf("JAVA_HOME" to "C:\\jdk"), windows = true) shouldBe Path.of("C:\\jdk", "bin", "java.exe").toString()
    }

    test("CRB-003: Negative: no other bot root directory changes, and an existing entry is not duplicated").config(tags = setOf(Tag("CRB-003"))) {
        val existing = listOf(BotFolderSetting("C:/bots", false), BotFolderSetting("C:/Users/Jane/classic-robots", true))
        ClassicRobotsImport.withBotRoot(existing, "C:\\Users\\Jane\\classic-robots") shouldBe existing
        BridgeJava.executable(emptyMap(), windows = true) shouldBe "java"
    }

    test("CRB-004: Positive: each known error code has its own message").config(tags = setOf(Tag("CRB-004"))) {
        for (code in listOf("missing-jdk", "source-required", "no-robot-jars", "output-busy", "damaged-package", "invalid-arguments")) {
            ClassicRobotsImport.messageKey(code) shouldBe "bridge.error.$code"
        }
    }

    test("CRB-004: Negative: an unknown code gets the general message").config(tags = setOf(Tag("CRB-004"))) {
        ClassicRobotsImport.messageKey("something-new") shouldBe "bridge.error.failed"
        ClassicRobotsImport.messageKey("") shouldBe "bridge.error.failed"
    }

    test("CRB-005: Positive: the problem form is prefilled with versions, the robot and a summary").config(tags = setOf(Tag("CRB-005"))) {
        val import = (BridgeDocuments.read(importDocument) as BridgeDocument.Import).value
        val address = BridgeProblemForm.address("1.0.0", "1.5.1", "openjdk version \"21\"", "Windows 11 10.0", import.jars[1], BridgeProblemForm.summary(import))
        address shouldContain "https://github.com/robocode-dev/robocode-api-bridge/issues/new?template=bridge_problem.yml"
        val decoded = URLDecoder.decode(address, StandardCharsets.UTF_8)
        decoded shouldContain "bridge-version=1.0.0"
        decoded shouldContain "tank-royale=1.5.1"
        decoded shouldContain "robot=broken.jar (SHA-256 bb)"
        decoded shouldContain "sample.Walls_1.0.jar: imported"
        decoded shouldContain "broken.jar: failed"
    }

    test("CRB-005: Negative: no absolute path is prefilled and the summary is bounded").config(tags = setOf(Tag("CRB-005"))) {
        val import = (BridgeDocuments.read(importDocument) as BridgeDocument.Import).value
        val decoded = URLDecoder.decode(BridgeProblemForm.address("1.0.0", "1.5.1", "21", "Windows", import.jars[1], BridgeProblemForm.summary(import)), StandardCharsets.UTF_8)
        decoded shouldNotContain "Jane"
        decoded shouldNotContain "C:\\"
        BridgeProblemForm.withoutPaths("see /home/jane/robots/x.jar and C:/Users/Jane/a.jar") shouldBe "see <path>/x.jar and <path>\\a.jar"
        BridgeProblemForm.withoutPaths("Refusing to replace C:\\Users\\Jane Doe\\OneDrive - Acme\\bots\\x.jar") shouldBe "Refusing to replace <path>\\x.jar"
        BridgeProblemForm.withoutPaths("no robot in /home/jane doe/my robots/x.jar") shouldBe "no robot in <path>/x.jar"
        BridgeProblemForm.withoutPaths("from \\\\server\\Jane Doe\\x.jar") shouldBe "from <path>\\x.jar"
        val spaced = BridgeJar("C:\\Users\\Jane Doe\\robots\\broken.jar", "bb", "failed", emptyList(), "Unsafe generated filename: C:\\Users\\Jane Doe\\out\\x")
        val summary = BridgeProblemForm.summary(BridgeImport("failed-jars", "C:\\Users\\Jane Doe\\bots", emptyList(), listOf(spaced)))
        URLDecoder.decode(BridgeProblemForm.address("1.0.0", "1.5.1", "21", "Windows", spaced, summary), StandardCharsets.UTF_8) shouldNotContain "Doe"
        val long = BridgeProblemForm.address(null, "1.5.1", "21", "Windows", null, "x".repeat(100_000))
        (long.length < 5000) shouldBe true
    }
})
