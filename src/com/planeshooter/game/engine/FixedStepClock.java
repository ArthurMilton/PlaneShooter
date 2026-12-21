package com.planeshooter.game.engine;

/** Keep the original 60 Hz gameplay on both high-refresh displays and slower frames. */
public final class FixedStepClock {
    public static final float STEP = 1f / 60f;
    private float accumulated;

    public int consume(float elapsed) {
        if (Float.isNaN(elapsed) || Float.isInfinite(elapsed) || elapsed <= 0f) return 0;
        accumulated += Math.min(elapsed, 0.1f);
        int steps = Math.min(6, (int) ((accumulated + 0.000001f) / STEP));
        accumulated = Math.max(0f, accumulated - steps * STEP);
        return steps;
    }

    public void reset() { accumulated = 0f; }
}
