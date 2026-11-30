package levelGenerators.YENS;

/**
 * A terminal symbol of the {@link Grammar}: a short, hand-designed level fragment whose exact
 * shape is randomised and scaled by difficulty.
 *
 * Contract for implementations:
 *  - start writing at {@code b.x}, on ground at {@code b.groundTop}, and advance {@code b.x};
 *  - never use more than {@link #maxWidth} columns;
 *  - end on at least 2 columns of flat ground so the next chunk has a safe take-off;
 *  - stay inside the limits declared in {@link LevelBuilder} (gap widths, step heights).
 */
final class Chunk {

    interface Body {
        /**
         * @param b the builder to write with
         * @param d difficulty in [0, 1] for this occurrence of the chunk
         */
        void build(LevelBuilder b, double d);
    }

    final String name;
    /** Upper bound on the number of columns the chunk writes. Used to plan and to avoid overflow. */
    final int maxWidth;
    final Body body;

    Chunk(String name, int maxWidth, Body body) {
        this.name = name;
        this.maxWidth = maxWidth;
        this.body = body;
    }

    /** Rough average width, used only to estimate how many sections fit in the level. */
    int typicalWidth() {
        return Math.max(1, (maxWidth * 2) / 3);
    }
}
