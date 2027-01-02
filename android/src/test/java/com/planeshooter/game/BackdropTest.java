package com.planeshooter.game;

import static org.junit.Assert.*;

import java.util.Arrays;
import java.util.Random;
import org.junit.Test;

/** 底图分条在后台画:没画完不能显示,同一张图必须用同一组星云位置,不动时不重画。 */
public class BackdropTest {

    private static final int W = 720, H = 1601;

    private static final class Probe extends Backdrop {
        final int[] filled = new int[2];            // 每张图已经画到哪一行
        final float[][] at = new float[2][];        // 每张图用的星云位置
        int paints;

        Probe() { super(W, H, 1, new Random(3)); }

        @Override void paint(int image, int top, int bottom) {
            paints++;
            if (top == 0) {
                filled[image] = 0;
                at[image] = shotY.clone();
            }
            assertEquals("no gap", filled[image], top);
            assertArrayEquals("one picture, one moment", at[image], shotY, 0);
            filled[image] = bottom;
        }
    }

    @Test public void onlyFinishedPicturesAreShown() {
        Probe p = new Probe();
        Random rnd = new Random(5);
        int last = p.prepare(), swaps = 0;
        assertEquals(H, p.filled[last]);
        for (int i = 0; i < 1200; i++) {
            p.update(i < 600 ? 1 / 60f : 5 / 60f, rnd);     // 后半段:胜利后加速飞离
            int before = p.paints, now = p.prepare();
            assertEquals("whole picture", H, p.filled[now]);
            assertTrue("work per frame", p.paints - before <= (i < 600 ? 1 : 3));
            for (int k = 0; k < Backdrop.CLOUDS; k++) {     // 显示的位置最多落后两轮
                float late = p.y[k] - p.at[now][k];
                assertTrue("late " + late, late < 0 || late <= (i < 600 ? 13 : 24));
            }
            if (now != last) swaps++;
            last = now;
        }
        assertEquals(50 + 150, swaps, 2);
    }

    @Test public void nothingIsPaintedWhilePaused() {
        Probe p = new Probe();
        p.prepare();
        for (int i = 0; i < 30; i++) {
            p.update(1 / 60f, new Random(1));
            p.prepare();
        }
        for (int i = 0; i < 2 * Backdrop.BANDS; i++) p.prepare();
        int before = p.paints;
        for (int i = 0; i < 100; i++) p.prepare();
        assertEquals(before, p.paints);
        assertArrayEquals("ends on the exact picture", p.y, p.at[p.prepare()], 0);
    }

    @Test public void cloudsComeBackFromAbove() {
        Probe p = new Probe();
        Random rnd = new Random(9);
        float[] top = new float[Backdrop.CLOUDS];
        for (int i = 0; i < 60 * 200; i++) {
            p.update(1 / 60f, rnd);
            for (int k = 0; k < Backdrop.CLOUDS; k++) {
                assertTrue(p.y[k] - p.r[k] <= H && p.x[k] >= 0 && p.x[k] <= W);
                if (p.y[k] <= -p.r[k] + 1) top[k]++;
            }
        }
        for (float t : top) assertTrue(Arrays.toString(top), t > 0);
    }

    @Test public void startsOverAfterRelease() {
        Probe p = new Probe();
        p.prepare();
        p.update(1 / 60f, new Random(1));
        p.prepare();
        p.release();
        assertEquals(H, p.filled[p.prepare()]);
    }
}
