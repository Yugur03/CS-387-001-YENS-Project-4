package levelGenerators.YENS;

import java.util.ArrayList;
import java.util.List;

import engine.core.MarioLevelModel;

/**
 * Cheap structural playability check that works on any level string (not only YENS levels).
 *
 * It walks the "floor profile" of the level (for each column, the top of the solid stack that
 * touches the bottom row) from Mario's start to the flag and checks that every pit and every
 * step up is within Mario's jump. This is a fast filter, not a proof: agent playthroughs are
 * still the real test of beatability.
 */
public final class LevelValidator {

    private LevelValidator() {
    }

    /** @return a list of human-readable problems; empty means the level passed. */
    public static List<String> validate(String level) {
        List<String> problems = new ArrayList<>();
        String[] lines = level.split("\\r?\\n");
        int h = lines.length;
        int w = lines[0].length();
        for (String line : lines) {
            if (line.length() != w) {
                problems.add("rows have different lengths");
                return problems;
            }
        }

        int[] mario = find(lines, MarioLevelModel.MARIO_START, problems);
        int[] exit = find(lines, MarioLevelModel.MARIO_EXIT, problems);
        if (mario == null || exit == null) return problems;
        if (mario[0] >= exit[0]) problems.add("flag is not to the right of Mario");

        int[] floor = new int[w];
        for (int x = 0; x < w; x++) floor[x] = floorTop(lines, x, h);

        if (floor[mario[0]] != mario[1] + 1) problems.add("Mario does not start standing on the floor");
        if (floor[exit[0]] != exit[1] + 1) problems.add("flag is not standing on the floor");

        int prev = floor[mario[0]];
        int gapLen = 0;
        for (int x = mario[0] + 1; x <= exit[0]; x++) {
            if (floor[x] < 0) {
                gapLen++;
                continue;
            }
            int rise = prev - floor[x];            // > 0 means the floor goes up
            if (gapLen > 0) {
                if (gapLen > LevelBuilder.MAX_GAP) {
                    problems.add("pit of width " + gapLen + " ending at x=" + x);
                }
                if (rise > LevelBuilder.MAX_STEP_UP_ACROSS_GAP) {
                    problems.add("step up of " + rise + " across a pit at x=" + x);
                }
                if (rise == LevelBuilder.MAX_STEP_UP_ACROSS_GAP && gapLen > LevelBuilder.MAX_GAP - 1) {
                    problems.add("wide pit with a step up at x=" + x);
                }
            } else if (rise > LevelBuilder.MAX_STEP_UP) {
                problems.add("step up of " + rise + " at x=" + x);
            }
            for (int y = floor[x] - 3; y < floor[x]; y++) {
                if (y >= 0 && isBlocking(lines[y].charAt(x))) {
                    problems.add("less than 3 tiles of headroom at x=" + x);
                    break;
                }
            }
            prev = floor[x];
            gapLen = 0;
        }

        for (int x = mario[0]; x < Math.min(w, mario[0] + LevelBuilder.SAFE_ZONE); x++) {
            for (int y = 0; y < h; y++) {
                if (isEnemy(lines[y].charAt(x))) {
                    problems.add("enemy inside the start safe zone at x=" + x);
                }
            }
        }
        return problems;
    }

    /** y of the top of the solid stack touching the bottom row, or -1 if the column is a pit. */
    static int floorTop(String[] lines, int x, int h) {
        if (!isBlocking(lines[h - 1].charAt(x))) return -1;
        int y = h - 1;
        while (y > 0 && isBlocking(lines[y - 1].charAt(x))) y--;
        return y;
    }

    private static int[] find(String[] lines, char c, List<String> problems) {
        int[] found = null;
        for (int y = 0; y < lines.length; y++) {
            for (int x = 0; x < lines[y].length(); x++) {
                if (lines[y].charAt(x) == c) {
                    if (found != null) {
                        problems.add("more than one '" + c + "'");
                        return null;
                    }
                    found = new int[]{x, y};
                }
            }
        }
        if (found == null) problems.add("missing '" + c + "'");
        return found;
    }

    private static boolean isBlocking(char c) {
        for (char b : MarioLevelModel.getBlockTiles()) if (b == c) return true;
        return false;
    }

    private static boolean isEnemy(char c) {
        for (char e : MarioLevelModel.getEnemyCharacters()) if (e == c) return true;
        return false;
    }
}
