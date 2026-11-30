import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;

import engine.core.MarioGame;
import engine.core.MarioLevelModel;
import engine.core.MarioTimer;
import levelGenerators.YENS.LevelGenerator;

/**
 * Batch generator for group YENS level generator.
 *
 * Writes lvl-1.txt ... lvl-N.txt plus generation_log.csv (seed and derivation of every level)
 * into the output folder. Run from the repository root (the game loads images from ./img).
 *
 * Options (all optional):
 *   --count N        number of levels                     (default 20)
 *   --seed S         base seed; level i uses seed S + i   (default 387)
 *   --width W        level width in tiles                 (default 150)
 *   --difficulty D   difficulty scale, 1.0 = normal       (default 1.0)
 *   --out DIR        output folder                        (default levels/YENS)
 *   --watch I        afterwards, watch the A* agent play level I
 */
public class GenerateYENSLevels {

    public static void main(String[] args) throws IOException {
        int count = 20;
        long seed = 387;
        int width = 150;
        double difficulty = 1.0;
        String out = "levels/YENS";
        int watch = -1;

        for (int i = 0; i + 1 < args.length; i += 2) {
            String value = args[i + 1];
            switch (args[i]) {
                case "--count": count = Integer.parseInt(value); break;
                case "--seed": seed = Long.parseLong(value); break;
                case "--width": width = Integer.parseInt(value); break;
                case "--difficulty": difficulty = Double.parseDouble(value); break;
                case "--out": out = value; break;
                case "--watch": watch = Integer.parseInt(value); break;
                default: throw new IllegalArgumentException("Unknown option " + args[i]);
            }
        }

        Path dir = Paths.get(out);
        Files.createDirectories(dir);
        StringBuilder csv = new StringBuilder("file,seed,width,difficulty_scale,attempts,derivation\n");
        String watched = null;

        for (int i = 1; i <= count; i++) {
            long levelSeed = seed + i;
            LevelGenerator generator = new LevelGenerator(levelSeed, difficulty);
            String level = generator.getGeneratedLevel(new MarioLevelModel(width, 16), new MarioTimer(5 * 60 * 1000));
            String file = "lvl-" + i + ".txt";
            Files.write(dir.resolve(file), level.getBytes());
            csv.append(String.format(Locale.ROOT, "%s,%d,%d,%.2f,%d,%s%n",
                    file, levelSeed, width, difficulty, generator.getLastAttempts(), generator.getLastDerivation()));
            System.out.println("wrote " + dir.resolve(file) + " (seed " + levelSeed + ")");
            if (i == watch) watched = level;
        }
        Files.write(dir.resolve("generation_log.csv"), csv.toString().getBytes());
        System.out.println("wrote " + dir.resolve("generation_log.csv"));

        if (watched != null) {
            GenerateLevel.printResults(new MarioGame().runGame(new agents.robinBaumgarten.Agent(), watched, 30, 0, true));
        }
    }
}
