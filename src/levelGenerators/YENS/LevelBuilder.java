package levelGenerators.YENS;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import engine.core.MarioLevelModel;

/**
 * Turtle-style writer that chunks use to lay down a level from left to right.
 *
 * It keeps a cursor {@link #x} and the current ground height {@link #groundTop}, and records the
 * walkable surface of every column it writes, so later steps (enemy placement, validation) know
 * where the floor is. All playability limits that chunks must respect live here as constants.
 *
 * Coordinates follow the framework: x grows to the right, y grows DOWN (row 0 is the sky).
 */
final class LevelBuilder {

    // ---- Playability limits (the validator checks the same numbers) ----
    /** Widest pit Mario has to jump when landing at the same or lower height. */
    static final int MAX_GAP = 4;
    /** Tallest single step up (pipe, stair column, ledge) without a gap. */
    static final int MAX_STEP_UP = 4;
    /** Tallest step up allowed when there is a pit in between. */
    static final int MAX_STEP_UP_ACROSS_GAP = 1;
    /** No ground enemy may spawn this many columns to the right of Mario's start. */
    static final int SAFE_ZONE = 10;
    /** No ground enemy may stand this close to the edge of a pit (fair landings / take-offs). */
    static final int ENEMY_GAP_CLEARANCE = 3;

    /** Value stored in {@link #surface} for a column with no floor (a pit). */
    static final int GAP = -1;

    final MarioLevelModel model;
    final Random rnd;
    final int width;
    final int height;
    /** Highest ground is allowed to go (smallest y). */
    final int minGroundTop;
    /** Lowest ground is allowed to go (largest y); leaves 2 rows of ground like the original levels. */
    final int maxGroundTop;

    /** y of the top-most walkable tile of every column, or GAP. */
    final int[] surface;
    /** Next column to write. */
    int x = 0;
    /** y of the top row of ground for new ground columns. */
    int groundTop;

    private int marioX = -1;
    private final List<int[]> enemyRequests = new ArrayList<>();

    LevelBuilder(MarioLevelModel model, Random rnd) {
        this.model = model;
        this.rnd = rnd;
        this.width = model.getWidth();
        this.height = model.getHeight();
        this.maxGroundTop = height - 2;
        this.minGroundTop = height - 6;
        this.groundTop = maxGroundTop;
        this.surface = new int[width];
        Arrays.fill(surface, GAP);
    }

    // ---- Randomness helpers ----

    /** Uniform int in [0, n). Returns 0 for n <= 0. */
    int r(int n) {
        return n <= 0 ? 0 : rnd.nextInt(n);
    }

    /** Uniform int in [lo, hi]. */
    int between(int lo, int hi) {
        return lo + r(hi - lo + 1);
    }

    boolean chance(double p) {
        return rnd.nextDouble() < p;
    }

    // ---- Geometry ----

    /** Lay {@code len} columns of plain ground at the current height. */
    void ground(int len) {
        for (int i = 0; i < len && x < width; i++) {
            fillGround(x, groundTop);
            surface[x] = groundTop;
            x++;
        }
    }

    /** Leave {@code len} empty columns (a bottomless pit). */
    void gap(int len) {
        x = Math.min(width, x + len);
    }

    /** One column of ground with {@code h} tiles of {@code tile} stacked on top of it. */
    void stack(char tile, int h) {
        if (x >= width) return;
        fillGround(x, groundTop);
        for (int k = 1; k <= h; k++) {
            model.setBlock(x, groundTop - k, tile);
        }
        surface[x] = groundTop - h;
        x++;
    }

    /** A 2-wide pipe of height {@code h}; a flower pipe spawns a piranha plant. */
    void pipe(int h, boolean flower) {
        char tile = flower ? MarioLevelModel.PIPE_FLOWER : MarioLevelModel.PIPE;
        stack(tile, h);
        stack(tile, h);
    }

    /** Change the height of future ground columns (clamped to the legal range). */
    void setGroundTop(int top) {
        groundTop = Math.max(minGroundTop, Math.min(maxGroundTop, top));
    }

    /** Place a decorative / collectible tile, only if the cell is inside the map and empty. */
    void put(int px, int py, char c) {
        if (px < 0 || py < 1 || px >= width || py >= height) return;
        if (model.getBlock(px, py) == MarioLevelModel.EMPTY) {
            model.setBlock(px, py, c);
        }
    }

    private void fillGround(int cx, int top) {
        for (int y = top; y < height; y++) {
            model.setBlock(cx, y, MarioLevelModel.GROUND);
        }
    }

    // ---- Start, exit, enemies ----

    void placeMario(int mx) {
        marioX = mx;
        model.setBlock(mx, surface[mx] - 1, MarioLevelModel.MARIO_START);
    }

    void placeExit(int fx) {
        model.setBlock(fx, surface[fx] - 1, MarioLevelModel.MARIO_EXIT);
    }

    /**
     * Ask for an enemy at column {@code ex}. Enemies are placed in {@link #finish()}, once the whole
     * level exists, so the fairness rules can look at columns that were written later.
     */
    void requestEnemy(int ex, char type) {
        enemyRequests.add(new int[]{ex, type});
    }

    /** Choose an enemy type; harder types and wings only appear as difficulty rises. */
    char pickEnemy(double d) {
        double roll = rnd.nextDouble();
        char e;
        if (d > 0.6 && roll < 0.15) {
            return MarioLevelModel.SPIKY;   // never winged: a flying spiky is too unfair
        } else if (d > 0.35 && roll < 0.35) {
            e = MarioLevelModel.RED_KOOPA;
        } else if (d > 0.2 && roll < 0.55) {
            e = MarioLevelModel.GREEN_KOOPA;
        } else {
            e = MarioLevelModel.GOOMBA;
        }
        boolean winged = d > 0.45 && chance(0.3 * d);
        return MarioLevelModel.getWingedEnemyVersion(e, winged);
    }

    /** True if any column within {@code radius} of {@code cx} is a pit. */
    boolean pitNear(int cx, int radius) {
        for (int i = cx - radius; i <= cx + radius; i++) {
            if (i >= 0 && i < width && surface[i] == GAP) return true;
        }
        return false;
    }

    /** Place all requested enemies that pass the fairness rules; returns how many were placed. */
    int finish() {
        int placed = 0;
        for (int[] req : enemyRequests) {
            int ex = req[0];
            if (ex < 0 || ex >= width || surface[ex] == GAP) continue;
            if (marioX >= 0 && ex < marioX + SAFE_ZONE) continue;
            if (pitNear(ex, ENEMY_GAP_CLEARANCE)) continue;
            int ey = surface[ex] - 1;
            if (model.getBlock(ex, ey) != MarioLevelModel.EMPTY) continue;
            model.setBlock(ex, ey, (char) req[1]);
            placed++;
        }
        enemyRequests.clear();
        return placed;
    }

    void cannon(int height) {
        int safeHeight = Math.max(1, Math.min(MAX_STEP_UP, height));
        stack(MarioLevelModel.BULLET_BILL, safeHeight);
    }
}
