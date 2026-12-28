package dev.robocode.tankroyale.booter.process

import dev.robocode.tankroyale.booter.model.BootEntry
import kotlinx.serialization.json.Json
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path

/** BFD-008 and BFD-009: how the booter starts a team's members. */
class TeamMemberBootTest {

    @TempDir
    lateinit var dir: Path

    private val started = mutableListOf<Process>()

    private val json = Json { ignoreUnknownKeys = true }
    private val java = File(System.getProperty("java.home"), "bin/java").absolutePath

    /** A booter whose "bot" is a Java process that ends at once, started from a script every bot folder is said to have. */
    private fun booter(setupEnvironment: (MutableMap<String, String?>, BootEntry, Team?) -> Unit = { _, _, _ -> }) = BotBooter(
        launchProcess = { ProcessBuilder(java, "-version") },
        setupEnvironment = setupEnvironment,
        findScript = { botDir -> botDir.resolve("start.sh") },
    )

    private fun entry(folder: Path): BootEntry? {
        val file = folder.resolve("${folder.fileName}.json")
        return if (Files.isRegularFile(file)) json.decodeFromString(BootEntry.serializer(), Files.readString(file)) else null
    }

    private fun bot(folder: String, name: String = folder, version: String = "1.0.0"): Path {
        val bot = Files.createDirectories(dir.resolve(folder))
        Files.writeString(bot.resolve("$folder.json"), """{ "name": "$name", "version": "$version", "authors": ["A"] }""")
        Files.writeString(bot.resolve("start.sh"), "")
        return bot
    }

    private fun team(members: List<String>): Path {
        val team = Files.createDirectories(dir.resolve("Pair"))
        Files.writeString(team.resolve("Pair.json"), """{ "name": "Pair", "version": "1.0.0", "authors": ["A"], "teamMembers": [${members.joinToString { "\"$it\"" }}] }""")
        return team
    }

    private fun boot(team: Path): Set<String> {
        val processes = booter().boot(team, ::entry)
        started += processes.keys
        return processes.values.map { it.fileName.toString() }.toSet()
    }

    /** The bots in the order they are started, with what the booter tells each of them about being the leader. */
    private fun leaderMarks(bootDir: Path): List<Pair<String, String?>> {
        val marks = mutableListOf<Pair<String, String?>>()
        started += booter { env, entry, team ->
            BotEnvironment.setup(env, entry, team)
            marks += entry.name to env["TEAM_LEADER"]
        }.boot(bootDir, ::entry).keys
        return marks
    }

    @AfterEach
    fun endProcesses() {
        started.forEach { it.destroyForcibly(); it.waitFor() }
    }

    @Test
    @Tag("BFD-008")
    @Tag("Unit")
    @Tag("Positive")
    fun testBFD008_UnitPositive_membersNamedByNameAndVersionOrByFolderAreStartedFromTheirFolders() {
        bot("Corners")
        bot("Crazy")

        assertThat(boot(team(listOf("Corners 1.0.0", "Crazy")))).containsExactlyInAnyOrder("Corners", "Crazy")
    }

    @Test
    @Tag("BFD-008")
    @Tag("Unit")
    @Tag("Negative")
    fun testBFD008_UnitNegative_aMemberFoundInTwoFoldersOrInNoneIsNotStarted() {
        bot("Corners")
        bot("CornersCopy", name = "Corners")
        bot("Crazy")

        assertThat(boot(team(listOf("Corners 1.0.0", "Crazy 1.0.0", "Nobody 9.9")))).containsExactly("Crazy")
    }

    @Test
    @Tag("TEAM-003")
    @Tag("Unit")
    @Tag("Positive")
    fun testTEAM003_UnitPositive_onlyTheFirstMemberIsToldThatItIsTheLeader() {
        bot("Corners")
        bot("Crazy")

        assertThat(leaderMarks(team(listOf("Crazy", "Corners", "Crazy"))))
            .containsExactly("Crazy" to "true", "Corners" to null, "Crazy" to null)
    }

    @Test
    @Tag("TEAM-003")
    @Tag("Unit")
    @Tag("Negative")
    fun testTEAM003_UnitNegative_noOtherBotIsTheLeaderWhenTheFirstMemberIsMissingOrThereIsNoTeam() {
        val corners = bot("Corners")

        assertThat(leaderMarks(team(listOf("Nobody", "Corners")))).containsExactly("Corners" to null)
        assertThat(leaderMarks(corners)).containsExactly("Corners" to null)
    }

    /** What happens, in order, when a team is booted whose bots have no script: a bot is built or a copy is started. */
    private fun bootWithoutScripts(team: Path, canBeBuilt: Boolean = true): List<String> {
        val steps = mutableListOf<String>()
        started += BotBooter(
            findScript = { null },
            bootFromTemplate = { botDir, _, _ -> steps += "start ${botDir.fileName}"; ProcessBuilder(java, "-version").start() },
            buildDotNetBot = { botDir -> steps += "build ${botDir.fileName}"; canBeBuilt },
        ).boot(team, ::entry).keys
        return steps
    }

    private fun dotNetBot(folder: String) {
        Files.writeString(bot(folder).resolve("$folder.csproj"), "<Project/>")
    }

    @Test
    @Tag("BFD-009")
    @Tag("Unit")
    @Tag("Positive")
    fun testBFD009_UnitPositive_aDotNetBotWithSeveralCopiesIsBuiltOnceBeforeAnyOfThemStarts() {
        dotNetBot("Leader")
        dotNetBot("Droid")

        assertThat(bootWithoutScripts(team(listOf("Leader", "Droid", "Droid", "Droid"))))
            .containsExactly("build Droid", "start Leader", "start Droid", "start Droid", "start Droid")
    }

    @Test
    @Tag("BFD-009")
    @Tag("Unit")
    @Tag("Negative")
    fun testBFD009_UnitNegative_copiesOfABotThatCannotBeBuiltAreNotStartedAndOtherBotsAreNotBuilt() {
        dotNetBot("Leader")
        dotNetBot("Droid")
        bot("Java").let { Files.writeString(it.resolve("Java.java"), "") }

        assertThat(bootWithoutScripts(team(listOf("Leader", "Droid", "Droid", "Java", "Java")), canBeBuilt = false))
            .containsExactly("build Droid", "start Leader", "start Java", "start Java")
    }

    @Test
    @Tag("BFD-009")
    @Tag("Unit")
    @Tag("Negative")
    fun testBFD009_UnitNegative_aFailedBuildIsLoggedWithWhatTheBuildWrote() {
        val droid = bot("Droid")
        val source = Files.writeString(dir.resolve("Broken.java"), "class Broken { missing }")
        val log = ByteArrayOutputStream()
        val err = System.err
        System.setErr(PrintStream(log, true))
        try {
            assertThat(DotNetBuilder.build(droid, listOf(java, "-version"))).isTrue()
            assertThat(DotNetBuilder.build(droid, listOf(java, source.toString()))).isFalse()
            assertThat(DotNetBuilder.build(droid, listOf(dir.resolve("no-such-program").toString()))).isFalse()
        } finally {
            System.setErr(err)
        }
        assertThat(log.toString()).contains("could not be built", "Broken.java", "Droid", "no-such-program")
    }
}
