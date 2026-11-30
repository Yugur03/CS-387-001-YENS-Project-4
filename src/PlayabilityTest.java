
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import engine.core.MarioGame;
import engine.core.MarioResult;
import engine.helper.GameStatus;
import levelGenerators.YENS.LevelValidator;

public class PlayabilityTest {

    private static final Path LEVEL_DIRECTORY = Paths.get("levels/YENS");
    private static final Path OUTPUT_FILE = Paths.get("levels/YENS/playability_results.csv");
    private static final int TIME_LIMIT = 200;
    private static final int RUNS_PER_LEVEL = 3;

    private static int levelNumber(Path path) {
        String name = path.getFileName().toString();
        return Integer.parseInt(name.substring(4, name.length() - 4));
    }

    public static void main(String[] args) throws IOException {

        List<Path> levels = new ArrayList<>();

        try (Stream<Path> files = Files.list(LEVEL_DIRECTORY)) {
            files.filter(path -> path.getFileName().toString().matches("lvl-\\d+\\.txt"))
                    .sorted((a, b) -> Integer.compare(
                            levelNumber(a),
                            levelNumber(b)))
                    .forEach(levels::add);
        }

        if (levels.isEmpty()) {
            System.out.println("No level files found in " + LEVEL_DIRECTORY);
            return;
        }

        List<String> csv = new ArrayList<>();
        csv.add("level,run,structural_valid,status,completion_percent,"
                + "remaining_seconds,hurts,jumps,kills,coins");
                
        int totalRuns = 0;
        int wins = 0;
        int structurallyValid = 0;
        int failures = 0;
        double totalCompletion = 0;
        double totalHurts = 0;
        double totalJumps = 0;

        for (Path path : levels) {

            String filename = path.getFileName().toString();
            String level = Files.readString(path, StandardCharsets.UTF_8);

            List<String> problems = LevelValidator.validate(level);
            boolean valid = problems.isEmpty();

            if (valid) {
                structurallyValid++;
            } else {
                System.out.println(filename + " structural issues: " + problems);
            }

            int levelWins = 0;
            for (int run = 1; run <= RUNS_PER_LEVEL; run++) {
                totalRuns++;

                try {
                    MarioGame game = new MarioGame();

                    MarioResult result = game.runGame(
                            new agents.robinBaumgarten.Agent(),
                            level,
                            TIME_LIMIT
                    );

                    GameStatus status = result.getGameStatus();
                    boolean won = status == GameStatus.WIN;

                    if (won) {
                        wins++;
                        levelWins++;
                    }

                    double completion = result.getCompletionPercentage() * 100.0;
                    double remainingSeconds = result.getRemainingTime() / 1000.0;

                    int hurts = result.getMarioNumHurts();
                    int jumps = result.getNumJumps();
                    int kills = result.getKillsTotal();
                    int coins = result.getCurrentCoins();

                    totalCompletion += completion;
                    totalHurts += hurts;
                    totalJumps += jumps;

                    csv.add(String.format(Locale.ROOT,
                            "%s,%d,%s,%s,%.2f,%.2f,%d,%d,%d,%d",
                            filename,
                            run,
                            valid,
                            status,
                            completion,
                            remainingSeconds,
                            hurts,
                            jumps,
                            kills,
                            coins));

                } catch (Exception e) {
                    failures++;
                    csv.add(filename + "," + run + "," + valid + ",ERROR,,,,,,");
                    System.err.println("Error testing " + filename + " run " + run + ": " + e);
                }
            }
            System.out.printf(Locale.ROOT,
                    "%s: %d/%d wins (%.1f%%)%n",
                    filename,
                    levelWins,
                    RUNS_PER_LEVEL,
                    100.0 * levelWins / RUNS_PER_LEVEL);
        }

        Files.write(OUTPUT_FILE, csv, StandardCharsets.UTF_8);

        int completed = totalRuns - failures;

        System.out.println("\n===== PLAYABILITY SUMMARY =====");
        System.out.println("Levels tested: " + levels.size());
        System.out.println("Structurally valid: " + structurallyValid);
        System.out.println("AI wins: " + wins);
        System.out.println("Test errors: " + failures);
        System.out.println("Total playthroughs: " + totalRuns);

        if (completed > 0) {
            System.out.printf(Locale.ROOT,
                    "AI win rate: %.1f%%%n",
                    100.0 * wins / completed);

            System.out.printf(Locale.ROOT,
                    "Average completion: %.1f%%%n",
                    totalCompletion / completed);

            System.out.printf(Locale.ROOT,
                    "Average hurts: %.2f%n",
                    totalHurts / completed);

            System.out.printf(Locale.ROOT,
                    "Average jumps: %.2f%n",
                    totalJumps / completed);
        }

        System.out.println("Results saved to: " + OUTPUT_FILE);
    }
}
