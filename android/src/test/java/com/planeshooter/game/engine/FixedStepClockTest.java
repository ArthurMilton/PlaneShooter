package com.planeshooter.game.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class FixedStepClockTest {
    @Test public void refreshRateDoesNotChangeGameplaySpeed() {
        for (int fps : new int[]{30, 60, 90, 120, 144}) {
            FixedStepClock clock = new FixedStepClock();
            int updates = 0;
            for (int frame = 0; frame < fps; frame++) updates += clock.consume(1f / fps);
            assertEquals("refresh rate " + fps, 60, updates);
        }
    }

    @Test public void returningFromBackgroundCannotFastForwardRun() {
        FixedStepClock clock = new FixedStepClock();
        assertEquals(6, clock.consume(30f));
        clock.reset();
        assertEquals(0, clock.consume(0f));
        assertEquals(1, clock.consume(FixedStepClock.STEP));
    }

    @Test public void invalidTimingDoesNotPoisonLaterFrames() {
        FixedStepClock clock = new FixedStepClock();
        assertEquals(0, clock.consume(Float.NaN));
        assertEquals(0, clock.consume(Float.POSITIVE_INFINITY));
        assertEquals(0, clock.consume(-1f));
        assertEquals(1, clock.consume(FixedStepClock.STEP));
    }
}
