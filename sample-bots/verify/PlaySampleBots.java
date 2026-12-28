import dev.robocode.tankroyale.runner.BattleRunner;
import dev.robocode.tankroyale.runner.BattleSetup;
import dev.robocode.tankroyale.runner.BotEntry;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Plays one round with every sample bot in a folder on a real server, started by the booter as users start them.
 * It fails if a bot does not start or does not connect. Run by the {@code verifySampleBots} task.
 */
public class PlaySampleBots {
    public static void main(String[] args) throws Exception {
        var bots = new ArrayList<BotEntry>();
        var names = new ArrayList<String>();
        try (var dirs = Files.list(Path.of(args[0]))) {
            for (var dir : dirs.sorted().toList()) {
                var name = dir.getFileName().toString();
                // The leader and the droid take part as members of MyFirstTeam.
                if (List.of("MyFirstLeader", "MyFirstDroid").contains(name)) continue;
                if (!Files.exists(dir.resolve(name + ".json"))) continue;
                names.add(name);
                bots.add(BotEntry.of(dir.toString()));
            }
        }
        if (bots.size() < 2) throw new IllegalStateException("Found no sample bots to play with in " + args[0]);

        try (var runner = BattleRunner.create(b -> b.embeddedServer().suppressServerOutput())) {
            var results = runner.runBattle(BattleSetup.classic(s -> s.setNumberOfRounds(1)), bots);
            if (results.getResults().size() != bots.size()) {
                throw new IllegalStateException(
                        "Started " + bots.size() + " but got results for " + results.getResults().size());
            }
        }
        System.out.println("All sample bots started and played a round: " + String.join(", ", names));
    }
}
