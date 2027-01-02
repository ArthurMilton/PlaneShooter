package com.planeshooter.game;

import org.junit.Test;
import static org.junit.Assert.*;

public class DropRulesTest {
    private static final int P = GameWorld.PU_WEAPON, B = GameWorld.PU_BOMB, H = GameWorld.PU_LIFE,
            W = GameWorld.PU_WING, S = GameWorld.PU_SKILL, D = GameWorld.PU_SHIELD;
    private static final int[] ALL = {P, B, H, W, S, D};

    @Test public void firstFifteenWavesAreUnchanged() {
        for (int wave = 1; wave <= 15; wave++) {
            for (int kind : ALL) assertEquals(1f, DropRules.keep(kind, wave), 0f);
            assertEquals(wave % 4 == 0, DropRules.weaponDue(wave));
            assertTrue(DropRules.wingDue(wave));
        }
        for (int n = 2; n <= 10; n++) assertEquals(n, DropRules.wait(n, 1f));
    }

    /** 一波一波慢慢减:相邻两波最多差 5 个百分点,第 35 波到底,之后不变。 */
    @Test public void itemsFadeGentlyUntilWave35() {
        for (int kind : ALL) {
            for (int wave = 16; wave <= 35; wave++) {
                float step = DropRules.keep(kind, wave - 1) - DropRules.keep(kind, wave);
                assertTrue("wave " + wave, step > 0 && step < 0.05f);
            }
            assertTrue(DropRules.keep(kind, 20) > 0.9f);
            assertEquals(DropRules.keep(kind, 35), DropRules.keep(kind, 500), 0f);
        }
        for (int kind : new int[]{P, H, S}) assertEquals(0.4f, DropRules.keep(kind, 35), 0.001f);
        for (int kind : new int[]{B, W, D}) assertEquals(0.7f, DropRules.keep(kind, 35), 0.001f);
    }

    /** 再往后也一直会掉:P 最多隔 10 波、W 最多隔 2 波必有一个。 */
    @Test public void guaranteedItemsNeverStop() {
        int lastP = 0, lastW = 0;
        for (int wave = 1; wave <= 300; wave++) {
            if (DropRules.weaponDue(wave)) lastP = wave;
            if (DropRules.wingDue(wave)) lastW = wave;
            assertTrue("P at wave " + wave, wave - lastP <= 10);
            assertTrue("W at wave " + wave, wave - lastW <= 2);
        }
        assertEquals(10, DropRules.wait(4, DropRules.keep(H, 35)));       // H:前期 4~7 波 → 后期 10~18 波
        assertEquals(18, DropRules.wait(7, DropRules.keep(H, 35)));
    }
}
