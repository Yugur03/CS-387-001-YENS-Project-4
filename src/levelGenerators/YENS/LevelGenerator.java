package levelGenerators.YENS;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import engine.core.MarioLevelGenerator;
import engine.core.MarioLevelModel;
import engine.core.MarioTimer;

/**
 * YENS level generator: grammar-based constructive generation with a pacing curve.
 *
 * Pipeline for one level:
 *  1. PLAN  - expand the {@link Grammar} (LEVEL -> intro BODY outro, BODY -> SECTION BODY | e ...)
 *             into a sequence of terminal chunks, sized to the level width.
 *  2. BUILD - write each chunk left to right with a {@link LevelBuilder}. Each chunk gets a
 *             difficulty from the pacing curve: it rises with the x position and is raised or
 *             lowered by the chunk's pacing role (BUILDUP / CHALLENGE / RELEASE).
 *  3. TEST  - run {@link LevelValidator}; if it finds a problem, start again from step 1 with
 *             the same random stream (so the result stays reproducible from the seed).
 *
 * The same seed + width + difficulty scale always gives the same level.
 */
public class LevelGenerator implements MarioLevelGenerator {

    /** Columns kept free at the end for the outro (final staircase + flag). */
    private static final int OUTRO_RESERVE = 20;
    private static final int MIN_WIDTH = 60;
    private static final int MAX_ATTEMPTS = 50;

    private final long seed;
    private final double difficultyScale;
    private final Grammar grammar = Grammar.standard();
    private final Map<String, Chunk> chunks = Chunks.all();

    private String lastDerivation = "";
    private int lastAttempts = 0;

    /** Unseeded: a different level every run (what the framework's GenerateLevel expects). */
    public LevelGenerator() {
        this(System.nanoTime());
    }

    public LevelGenerator(long seed) {
        this(seed, 1.0);
    }

    /**
     * @param seed            random seed; same seed gives the same level
     * @param difficultyScale multiplies the pacing curve: 1.0 = normal, 0.5 = easy, 1.3 = hard
     */
    public LevelGenerator(long seed, double difficultyScale) {
        this.seed = seed;
        this.difficultyScale = difficultyScale;
        for (String t : grammar.terminals()) {
            if (!chunks.containsKey(t)) throw new IllegalStateException("Grammar uses unknown chunk: " + t);
        }
    }

    @Override
    public String getGeneratedLevel(MarioLevelModel model, MarioTimer timer) {
        if (model.getWidth() < MIN_WIDTH) {
            throw new IllegalArgumentException("YENS levels need a width of at least " + MIN_WIDTH);
        }
        Random rnd = new Random(seed);
        List<String> problems = new ArrayList<>();
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            model.clearMap();
            String derivation = generateOnce(model, rnd);
            String level = model.getMap();
            problems = LevelValidator.validate(level);
            if (problems.isEmpty()) {
                lastDerivation = derivation;
                lastAttempts = attempt;
                return level;
            }
        }
        throw new IllegalStateException("No valid level after " + MAX_ATTEMPTS + " attempts: " + problems);
    }

    @Override
    public String getGeneratorName() {
        return "YENSGrammarGenerator";
    }

    /**
     * The chunks actually built for the last level, in order, as {@code name@difficulty} tokens,
     * e.g. {@code "intro@0.00 enemies@0.12 gap@0.31 reward@0.05 ... outro@0.00"}.
     * Useful for analytics (chunk frequencies, difficulty curve).
     */
    public String getLastDerivation() {
        return lastDerivation;
    }

    /** How many generate-and-test attempts the last level needed (1 = first try). */
    public int getLastAttempts() {
        return lastAttempts;
    }

    // ------------------------------------------------------------------ plan

    /** One terminal of the derivation plus the pacing role it was generated under. */
    private static final class Step {
        final String chunk;
        final String role;

        Step(String chunk, String role) {
            this.chunk = chunk;
            this.role = role;
        }
    }

    /** Expand BODY -> SECTION BODY | e until the estimated width fills {@code bodyWidth}. */
    private List<Step> planBody(int bodyWidth, Random rnd) {
        List<Step> plan = new ArrayList<>();
        double estimated = 0;
        while (estimated < bodyWidth) {
            int from = plan.size();
            expand("SECTION", null, estimated / bodyWidth, plan, rnd);
            for (int i = from; i < plan.size(); i++) estimated += chunks.get(plan.get(i).chunk).typicalWidth();
        }
        return plan;
    }

    private void expand(String symbol, String role, double progress, List<Step> out, Random rnd) {
        if (!grammar.isNonTerminal(symbol)) {
            out.add(new Step(symbol, role));
            return;
        }
        String childRole = ROLE_OFFSET.containsKey(symbol) ? symbol : role;
        for (String s : grammar.choose(symbol, progress, rnd).symbols) {
            expand(s, childRole, progress, out, rnd);
        }
    }

    // ------------------------------------------------------------------ build

    /** Difficulty offset per pacing role: tension in challenges, relief in releases. */
    private static final Map<String, Double> ROLE_OFFSET = Map.of(
            "BUILDUP", -0.05,
            "CHALLENGE", 0.10,
            "RELEASE", -0.15);

    /** Base difficulty curve over the level: gentle start, ramps up towards the end. */
    private double difficulty(double progress, String role, Random rnd) {
        double base = 0.10 + 0.80 * progress;
        double offset = role == null ? 0 : ROLE_OFFSET.get(role);
        double noise = (rnd.nextDouble() - 0.5) * 0.10;
        return Math.max(0, Math.min(1, (base + offset + noise) * difficultyScale));
    }

    private String generateOnce(MarioLevelModel model, Random rnd) {
        LevelBuilder b = new LevelBuilder(model, rnd);
        StringBuilder log = new StringBuilder();

        build(b, "intro", 0, log);
        b.placeMario(2);

        int bodyStart = b.x;
        int bodyEnd = model.getWidth() - OUTRO_RESERVE;
        for (Step step : planBody(bodyEnd - bodyStart, rnd)) {
            Chunk c = chunks.get(step.chunk);
            if (b.x + c.maxWidth > bodyEnd) continue;            // does not fit any more
            double progress = (double) (b.x - bodyStart) / (bodyEnd - bodyStart);
            build(b, step.chunk, difficulty(progress, step.role, rnd), log);
        }
        if (b.x < bodyEnd) b.ground(bodyEnd - b.x);              // pad what is left

        build(b, "outro", 0, log);
        b.finish();
        return log.toString().trim();
    }

    private void build(LevelBuilder b, String name, double d, StringBuilder log) {
        chunks.get(name).body.build(b, d);
        log.append(String.format(Locale.ROOT, "%s@%.2f ", name, d));
    }
}
