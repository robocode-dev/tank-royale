package dev.robocode.tankroyale.cli

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class CliParticipantTest {

    private fun bot(root: Path, name: String): Path = Files.createDirectories(root.resolve(name)).also {
        Files.writeString(it.resolve("$name.json"), """{"name":"$name bot","version":"2.1","authors":["A"]}""")
        Files.writeString(it.resolve("$name.java"), "class $name {}")
    }

    @Tag("Unit")
    @Test
    fun `a bot is read from the file named after its folder`(@TempDir dir: Path) {
        val participant = Participant.of(bot(dir, "Alpha"))
        assertThat(participant.name).isEqualTo("Alpha bot")
        assertThat(participant.version).isEqualTo("2.1")
        assertThat(participant.isTeam).isFalse()
        assertThat(participant.hash).startsWith("sha256:")
    }

    @Tag("Unit")
    @Test
    fun `the hash changes with a file of the bot and not with what a build leaves behind`(@TempDir dir: Path) {
        val folder = bot(dir, "Alpha")
        val before = Participant.hash(folder)

        Files.writeString(Files.createDirectories(folder.resolve("bin")).resolve("Alpha.dll"), "built")
        assertThat(Participant.hash(folder)).isEqualTo(before)

        Files.writeString(folder.resolve("Alpha.java"), "class Alpha { int changed; }")
        assertThat(Participant.hash(folder)).isNotEqualTo(before)
    }

    @Tag("Unit")
    @Test
    fun `a folder without a bot file is a bot named after the folder`(@TempDir dir: Path) {
        val participant = Participant.of(Files.createDirectories(dir.resolve("Plain")))
        assertThat(participant.name).isEqualTo("Plain")
    }

    @Tag("Unit")
    @Test
    fun `what is not a folder, and a bot file that is not JSON, are bad input`(@TempDir dir: Path) {
        assertThatThrownBy { Participant.of(dir.resolve("Missing")) }.isInstanceOf(BadInput::class.java)
        val broken = Files.createDirectories(dir.resolve("Broken")).also { Files.writeString(it.resolve("Broken.json"), "{") }
        assertThatThrownBy { Participant.of(broken) }.isInstanceOf(BadInput::class.java)
    }

    @Tag("Unit")
    @Test
    fun `the schema check finds a wrong value, a missing member and a member the schema does not have`() {
        fun problems(json: String) = AnswerSchema.problems(kotlinx.serialization.json.Json.parseToJsonElement(json))
        assertThat(problems("""{"schemaVersion":1,"command":"battle status","outcome":"status","battle":null,"service":{"running":false}}""")).isEmpty()
        assertThat(problems("""{"schemaVersion":2,"command":"battle status","outcome":"status"}""")).hasSize(1)
        assertThat(problems("""{"schemaVersion":1,"command":"battle status"}""")).containsExactly("answer has no outcome")
        assertThat(problems("""{"schemaVersion":1,"command":"battle status","outcome":"status","extra":1}""")).containsExactly("answer.extra is not in the schema")
        assertThat(problems("""{"schemaVersion":1,"command":"battle status","outcome":"status","battle":{"state":"running"}}""")).isNotEmpty()
        assertThat(problems("""{"schemaVersion":1,"command":"battle status","outcome":"status","service":{"running":"yes"}}""")).hasSize(1)
    }
}
