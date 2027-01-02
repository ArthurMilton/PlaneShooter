package com.planeshooter.game;

import org.junit.Test;

import java.lang.reflect.Method;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** 按钮声要清楚但不刺耳:比最早的方波柔和得多,又不能闷;起音和收尾都平滑。 */
public class SoundTest {
    private static final int RATE = 22050;

    /** 2000Hz 以上(最刺耳的频段)占总能量的比例。 */
    private static double harsh(short[] pcm) {
        return spectrum(pcm)[0];
    }

    /** {2000Hz 以上的能量占比, 能量的平均频率}。 */
    private static double[] spectrum(short[] pcm) {
        double all = 0, high = 0, sum = 0;
        for (double f = 50; f < RATE / 2.0; f += 20) {
            double re = 0, im = 0;
            for (int i = 0; i < pcm.length; i++) {
                double a = 2 * Math.PI * f * i / RATE;
                re += pcm[i] * Math.cos(a);
                im += pcm[i] * Math.sin(a);
            }
            double e = re * re + im * im;
            all += e;
            sum += e * f;
            if (f >= 2000) high += e;
        }
        return new double[]{high / all, sum / all};
    }

    @Test public void clickIsClearButNotHarsh() throws Exception {
        Method tap = SoundManager.class.getDeclaredMethod("tap");
        tap.setAccessible(true);
        short[] pcm = (short[]) tap.invoke(null);
        int jump = Math.abs(pcm[0]), peak = 0;
        for (int i = 1; i < pcm.length; i++) {
            jump = Math.max(jump, Math.abs(pcm[i] - pcm[i - 1]));
            peak = Math.max(peak, Math.abs(pcm[i]));
        }
        assertTrue("harsh part " + harsh(pcm), harsh(pcm) < 0.03);
        assertTrue("not dull: " + spectrum(pcm)[1], spectrum(pcm)[1] > 900);
        assertTrue("no sudden steps: " + jump, jump < 32767 * 0.17);
        assertTrue("audible: " + peak, peak > 32767 * 0.2);
        assertEquals("fades to nothing", 0, pcm[pcm.length - 1], 5);

        Method tone = SoundManager.class.getDeclaredMethod("tone", double.class, double.class, int.class, double.class, boolean.class);
        tone.setAccessible(true);
        assertTrue("the old square click was harsh", harsh((short[]) tone.invoke(null, 1200.0, 900.0, 40, 0.22, true)) > 0.1);
    }
}
