package levelGenerators.YENS;

import java.util.LinkedHashMap;
import java.util.Map;

import engine.core.MarioLevelModel;

/**
 * The library of terminal chunks referenced by the {@link Grammar}.
 *
 * Every chunk reads the difficulty {@code d} in [0, 1] and uses it to scale its own parameters
 * (gap width, pipe height, number and type of enemies, ...). To add a new chunk: write a static
 * method below, register it in {@link #all()}, and add it to a production in
 * {@link Grammar#standard()}.
 */
final class Chunks {

    private Chunks() {
    }

    static Map<String, Chunk> all() {
        Map<String, Chunk> m = new LinkedHashMap<>();
        register(m, "intro", 14, Chunks::intro);
        register(m, "outro", 20, Chunks::outro);
        register(m, "flat", 6, Chunks::flat);
        register(m, "enemies", 10, Chunks::enemies);
        register(m, "enemy_wave", 16, Chunks::enemyWave);
        register(m, "gap", 11, Chunks::gap);
        register(m, "pipes", 22, Chunks::pipes);
        register(m, "stairs", 18, (b, d) -> stairs(b, d, false));
        register(m, "stair_gap", 18, (b, d) -> stairs(b, d, true));
        register(m, "hill", 14, Chunks::hill);
        register(m, "islands", 26, Chunks::islands);
        register(m, "reward", 10, Chunks::reward);
        register(m, "cannons", 20, Chunks::cannons);
        return m;
    }

    private static void register(Map<String, Chunk> m, String name, int maxWidth, Chunk.Body body) {
        m.put(name, new Chunk(name, maxWidth, body));
    }

    // ------------------------------------------------------------------ start / end

    /** Safe flat start with one guaranteed mushroom block so every run can get a power-up. */
    static void intro(LevelBuilder b, double d) {
        int start = b.x;
        b.ground(b.between(11, 14));
        int y = b.groundTop - 4;
        int bx = start + b.between(6, 8);
        if (b.chance(0.5)) {
            b.put(bx - 1, y, MarioLevelModel.NORMAL_BRICK);
            b.put(bx, y, MarioLevelModel.SPECIAL_QUESTION_BLOCK);
            b.put(bx + 1, y, MarioLevelModel.NORMAL_BRICK);
        } else {
            b.put(bx, y, MarioLevelModel.SPECIAL_QUESTION_BLOCK);
        }
    }

    /** A final staircase followed by flat ground with the flag. Fills to the end of the map. */
    static void outro(LevelBuilder b, double d) {
        b.ground(3);
        int h = Math.min(b.between(3, 5), b.groundTop - 4);
        for (int i = 1; i <= h; i++) b.stack(MarioLevelModel.PYRAMID_BLOCK, i);
        b.stack(MarioLevelModel.PYRAMID_BLOCK, h);
        int flagX = b.x + 3;
        b.ground(b.width - b.x);
        b.placeExit(Math.min(flagX, b.width - 2));
    }

    // ------------------------------------------------------------------ rest / enemies

    /** Plain breathing room. */
    static void flat(LevelBuilder b, double d) {
        b.ground(b.between(3, 6));
    }

    /** A short flat stretch with one or two enemies: a light build-up before a challenge. */
    static void enemies(LevelBuilder b, double d) {
        int start = b.x;
        int len = b.between(6, 10);
        b.ground(len);
        int count = 1 + (b.chance(d) ? 1 : 0);
        for (int i = 0; i < count; i++) {
            b.requestEnemy(start + 2 + b.r(len - 4), b.pickEnemy(d));
        }
    }

    /** A longer stretch with a group of enemies, sometimes under a row of bricks. */
    static void enemyWave(LevelBuilder b, double d) {
        int start = b.x;
        int len = b.between(10, 16);
        b.ground(len);
        int count = 2 + (int) Math.round(d * 2);
        int x = start + 2 + b.r(3);
        boolean pairing = false;
        boolean hadSpiky = false;
        for (int i = 0; i < count && x < start + len - 1; i++) {
            char e = b.pickEnemy(d);
            while (hadSpiky && e == MarioLevelModel.SPIKY) e = b.pickEnemy(d);   // at most one spiky
            hadSpiky |= e == MarioLevelModel.SPIKY;
            b.requestEnemy(x, e);
            pairing = !pairing && b.chance(0.4);         // at most two enemies side by side
            x += pairing ? 1 : b.between(3, 4);
        }
        if (b.chance(0.35)) {
            int w = b.between(3, 5);
            int bx = start + b.between(2, len - w - 1);
            for (int i = 0; i < w; i++) {
                b.put(bx + i, b.groundTop - 4, i == w / 2 ? MarioLevelModel.COIN_QUESTION_BLOCK : MarioLevelModel.NORMAL_BRICK);
            }
        }
    }

    // ------------------------------------------------------------------ jumps

    /** A single pit; width and the height change across it grow with difficulty. */
    static void gap(LevelBuilder b, double d) {
        b.ground(b.between(2, 3));
        int maxW = d < 0.3 ? 2 : d < 0.65 ? 3 : LevelBuilder.MAX_GAP;
        int w = b.between(2, maxW);
        int[] deltas = {-2, -1, 0, 0, 1};               // + means the far side is higher
        int delta = deltas[b.r(deltas.length)];
        if (w > 3 && delta > 0) delta = 0;
        int before = b.groundTop;
        int gx = b.x;
        b.gap(w);
        b.setGroundTop(b.groundTop - delta);
        if (b.chance(0.35)) {                           // coin arc over the pit
            int top = Math.min(before, b.groundTop) - 3;
            for (int i = 0; i < w; i++) {
                b.put(gx + i, (i == 0 || i == w - 1) ? top : top - 1, MarioLevelModel.COIN);
            }
        }
        b.ground(b.between(3, 4));
    }

    /** One to three pits separated by small floating ground islands. */
    static void islands(LevelBuilder b, double d) {
        int n = 1 + (d > 0.6 ? 1 : 0) + (d > 0.85 && b.chance(0.5) ? 1 : 0);
        b.ground(2);
        for (int i = 0; i < n; i++) {
            b.gap(b.between(2, d < 0.5 ? 2 : 3));
            b.setGroundTop(b.groundTop + b.between(-1, 1));
            b.ground(b.between(2, 3));
        }
        b.gap(b.between(2, 3));
        b.ground(3);
    }

    // ------------------------------------------------------------------ obstacles

    /** A run of 1-3 pipes; taller pipes and piranha plants appear as difficulty rises. */
    static void pipes(LevelBuilder b, double d) {
        int n = 1 + b.r(1 + Math.min(2, (int) (d * 3)));
        b.ground(b.between(2, 3));
        for (int i = 0; i < n; i++) {
            int h = b.between(2, d < 0.5 ? 3 : LevelBuilder.MAX_STEP_UP);
            boolean flower = d > 0.3 && b.chance(0.15 + 0.4 * d);
            b.pipe(h, flower);
            if (i < n - 1) {
                int start = b.x;
                int space = b.between(3, 5);
                b.ground(space);
                if (d > 0.4 && space >= 4 && b.chance(d)) {
                    b.requestEnemy(start + space / 2, b.pickEnemy(d));
                }
            }
        }
        b.ground(b.between(2, 3));
    }

    /**
     * A pyramid of blocks. With {@code withGap}, the classic "stairs - pit - stairs" pattern:
     * the pit is between two columns of equal height, so the jump is level.
     */
    static void stairs(LevelBuilder b, double d, boolean withGap) {
        int h = b.between(2, 2 + Math.min(2, (int) (d * 3)));
        b.ground(2);
        for (int i = 1; i <= h; i++) b.stack(MarioLevelModel.PYRAMID_BLOCK, i);
        int plateau = b.between(1, 2);
        for (int i = 0; i < plateau; i++) b.stack(MarioLevelModel.PYRAMID_BLOCK, h);
        if (withGap) {
            b.gap(b.between(2, d > 0.6 ? 3 : 2));
            for (int i = h; i >= 1; i--) b.stack(MarioLevelModel.PYRAMID_BLOCK, i);
        } else if (b.chance(0.7)) {
            for (int i = h - 1; i >= 1; i--) b.stack(MarioLevelModel.PYRAMID_BLOCK, i);
        }                                               // else: a cliff Mario drops down from
        b.ground(b.between(2, 3));
    }

    /** Raises (or lowers) the ground for a while; may leave the level at the new height. */
    static void hill(LevelBuilder b, double d) {
        int old = b.groundTop;
        int change = b.between(1, d < 0.4 ? 2 : 3);
        b.ground(b.between(1, 2));
        b.setGroundTop(old - change);
        if (b.groundTop == old) b.setGroundTop(old + change);   // already at the top: make a valley
        int start = b.x;
        int len = b.between(5, 10);
        b.ground(len);
        if (d > 0.25 && b.chance(0.4 + 0.4 * d)) {
            b.requestEnemy(start + 1 + b.r(len - 2), b.pickEnemy(d));
        }
        if (b.chance(0.5)) b.setGroundTop(old);          // otherwise it is a permanent terrace
        b.ground(2);
    }

    static void cannons(LevelBuilder builder, double difficulty) {
        int cannonCount = 1;
        if (difficulty > 0.35) cannonCount++;
        if (difficulty > 0.75 && builder.chance(0.5)) cannonCount++;
        int maxHeight = (difficulty < 0.35) ? 2 : Math.min(LevelBuilder.MAX_STEP_UP, 3);
        builder.ground(builder.between(2, 3));
        for (int i = 0; i < cannonCount; i++) {
            int cannonHeight = builder.between(1, maxHeight);
            builder.cannon(cannonHeight);
            boolean hasNextCannon = i < cannonCount - 1;
            if (hasNextCannon) {
                int gapStart = builder.x;
                int gapWidth = builder.between(3, 5);
                builder.ground(gapWidth);
                boolean addEnemy = difficulty > 0.45 && gapWidth >= 4 && builder.chance(difficulty * 0.6);
                if (addEnemy) {
                    int enemyX = gapStart + gapWidth / 2;
                    builder.requestEnemy(enemyX, builder.pickEnemy(difficulty));
                }
            }
        }
        builder.ground(builder.between(2, 3));
    }

    // ------------------------------------------------------------------ rewards

    /** Flat ground with collectibles: a coin row, a row of blocks, or spaced question blocks. */
    static void reward(LevelBuilder b, double d) {
        int start = b.x;
        int len = b.between(6, 10);
        b.ground(len);
        int y = b.groundTop - 4;
        switch (b.r(3)) {
            case 0: {   // coin rows
                int rows = b.chance(0.4) ? 2 : 1;
                for (int row = 0; row < rows; row++) {
                    for (int i = 1; i < len - 1; i++) b.put(start + i, b.groundTop - 2 - row, MarioLevelModel.COIN);
                }
                break;
            }
            case 1: {   // block row, maybe with a second layer like SMB 1-1
                int w = b.between(3, Math.min(6, len - 2));
                int bx = start + 1 + b.r(len - w - 1);
                boolean mushroom = b.chance(0.5 - 0.3 * d);
                int mushroomAt = mushroom ? b.r(w) : -1;
                for (int i = 0; i < w; i++) {
                    char c;
                    if (i == mushroomAt) c = MarioLevelModel.SPECIAL_QUESTION_BLOCK;
                    else if (b.chance(0.35)) c = MarioLevelModel.COIN_QUESTION_BLOCK;
                    else if (b.chance(0.1)) c = MarioLevelModel.COIN_BRICK;
                    else c = MarioLevelModel.NORMAL_BRICK;
                    b.put(bx + i, y, c);
                }
                int upper = b.groundTop - 8;
                if (w >= 4 && upper >= 2 && b.chance(0.4)) {
                    for (int i = 1; i < w - 1; i++) {
                        b.put(bx + i, upper, b.chance(0.25) ? MarioLevelModel.COIN_QUESTION_BLOCK : MarioLevelModel.NORMAL_BRICK);
                        b.put(bx + i, upper - 1, MarioLevelModel.COIN);
                    }
                }
                break;
            }
            default: {  // spaced single question blocks, rarely a hidden 1-up
                for (int i = 1; i < len - 1; i += 2) {
                    b.put(start + i, y, MarioLevelModel.COIN_QUESTION_BLOCK);
                }
                if (b.chance(0.08)) b.put(start + len / 2, y - 4, MarioLevelModel.LIFE_HIDDEN_BLOCK);
                break;
            }
        }
    }
}
