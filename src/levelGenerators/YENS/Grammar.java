package levelGenerators.YENS;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A small weighted, context-sensitive grammar that controls the STRUCTURE and PACING of a level.
 *
 * Symbols written in UPPERCASE are non-terminals (expanded by the rules below).
 * Symbols written in lowercase are terminals: each one names a {@link Chunk} in {@link Chunks}
 * that knows how to write that piece of geometry into the level.
 *
 * Every production has a weight (how likely it is to be picked) and a minimum "progress"
 * (0 = start of the level, 1 = end). A production is only allowed once the level has progressed
 * far enough, so harder structures (islands, stair gaps, double challenges) only show up later.
 *
 * The full grammar ({@link #standard()}):
 *
 *   LEVEL     -> intro BODY outro
 *   BODY      -> SECTION BODY | (empty)            -- repeated until the width budget is used
 *   SECTION   -> BUILDUP CHALLENGE RELEASE                      (w=4)
 *              | CHALLENGE RELEASE                              (w=2)
 *              | BUILDUP CHALLENGE CHALLENGE RELEASE            (w=2, progress >= 0.35)
 *   BUILDUP   -> flat (2) | enemies (3) | hill (1)
 *   CHALLENGE -> gap (3) | pipes (3) | stairs (2) | enemy_wave (2) | hill (1)
 *              | islands (2, progress >= 0.30) | stair_gap (2, progress >= 0.45)
 *   RELEASE   -> reward (3) | flat reward (2) | hill (1) | flat (1)
 *
 * BUILDUP / CHALLENGE / RELEASE are "pacing roles": the chunks under them get a difficulty
 * offset (see LevelGenerator.ROLE_OFFSET), which creates the tension -> release rhythm.
 */
final class Grammar {

    static final class Production {
        final double weight;
        final double minProgress;
        final String[] symbols;

        Production(double weight, double minProgress, String[] symbols) {
            this.weight = weight;
            this.minProgress = minProgress;
            this.symbols = symbols;
        }
    }

    private final Map<String, List<Production>> rules = new LinkedHashMap<>();

    /** Add the rule {@code lhs -> rhs...} with a weight, available from the start of the level. */
    Grammar add(String lhs, double weight, String... rhs) {
        return add(lhs, weight, 0.0, rhs);
    }

    /** Add the rule {@code lhs -> rhs...} with a weight, only available once progress >= minProgress. */
    Grammar add(String lhs, double weight, double minProgress, String... rhs) {
        rules.computeIfAbsent(lhs, k -> new ArrayList<>()).add(new Production(weight, minProgress, rhs));
        return this;
    }

    boolean isNonTerminal(String symbol) {
        return rules.containsKey(symbol);
    }

    /** All symbols on the right-hand side of any rule that are not non-terminals. */
    List<String> terminals() {
        List<String> out = new ArrayList<>();
        for (List<Production> ps : rules.values()) {
            for (Production p : ps) {
                for (String s : p.symbols) {
                    if (!isNonTerminal(s) && !out.contains(s)) out.add(s);
                }
            }
        }
        return out;
    }

    /** Weighted random choice among the productions of {@code lhs} that are allowed at this progress. */
    Production choose(String lhs, double progress, Random rnd) {
        List<Production> allowed = new ArrayList<>();
        double total = 0;
        for (Production p : rules.get(lhs)) {
            if (progress >= p.minProgress) {
                allowed.add(p);
                total += p.weight;
            }
        }
        if (allowed.isEmpty()) {
            throw new IllegalStateException("No production of " + lhs + " allowed at progress " + progress);
        }
        double pick = rnd.nextDouble() * total;
        for (Production p : allowed) {
            pick -= p.weight;
            if (pick <= 0) return p;
        }
        return allowed.get(allowed.size() - 1);
    }

    /** The grammar the YENS generator uses. Tune weights here to change the feel of the levels. */
    static Grammar standard() {
        return new Grammar()
                .add("SECTION", 4, "BUILDUP", "CHALLENGE", "RELEASE")
                .add("SECTION", 2, "CHALLENGE", "RELEASE")
                .add("SECTION", 2, 0.35, "BUILDUP", "CHALLENGE", "CHALLENGE", "RELEASE")

                .add("BUILDUP", 2, "flat")
                .add("BUILDUP", 3, "enemies")
                .add("BUILDUP", 1, "hill")

                .add("CHALLENGE", 3, "gap")
                .add("CHALLENGE", 3, "pipes")
                .add("CHALLENGE", 2, "stairs")
                .add("CHALLENGE", 2, "enemy_wave")
                .add("CHALLENGE", 1, "hill")
                .add("CHALLENGE", 2, 0.30, "islands")
                .add("CHALLENGE", 2, 0.45, "stair_gap")

                .add("RELEASE", 3, "reward")
                .add("RELEASE", 2, "flat", "reward")
                .add("RELEASE", 1, "hill")
                .add("RELEASE", 1, "flat")
                .add("CHALLENGE", 2, 0.25, "cannons");
    }
}
