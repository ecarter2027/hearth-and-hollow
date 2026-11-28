package com.hearthhollow.block;

/**
 * The outline of a 3x3 hobbit door, on a 48x48 pixel grid across its face (u along +x of the north-facing model, v up).
 * tools/gen_models.py classifies pixels with exactly the same formula, so the frame models, the collision and the
 * swinging leaf all line up.
 */
public enum HobbitDoorShape {
    ROUND,
    OCTAGON;

    public static final int SIZE = 48;
    public static final double CENTER = 24;
    /** The leaf (and the opening when it is open) is everything inside this radius. */
    public static final double LEAF_R = 20;
    /** The frame ring runs from LEAF_R out to here; beyond it the corner cells are filled in. */
    public static final double RING_R = 24;

    public static final int OPENING = 0, RING = 1, FILL = 2;

    public double metric(double dx, double dy) {
        dx = Math.abs(dx);
        dy = Math.abs(dy);
        return switch (this) {
            case ROUND -> Math.sqrt(dx * dx + dy * dy);
            case OCTAGON -> Math.max(Math.max(dx, dy), (dx + dy) / Math.sqrt(2));
        };
    }

    /** Region of the pixel whose lower-left corner is (u, v). */
    public int region(int u, int v) {
        double d = metric(u + 0.5 - CENTER, v + 0.5 - CENTER);
        return d < LEAF_R ? OPENING : d < RING_R ? RING : FILL;
    }
}
