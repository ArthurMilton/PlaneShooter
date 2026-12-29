package com.planeshooter.game;

import org.junit.Test;
import static org.junit.Assert.*;

public class HealthRulesTest {
    /** 能扛几发平均伤害的弹,相对初始战机的倍数。 */
    private static float toughness(float hpMax) {
        return hpMax / HealthRules.damageBase(hpMax);
    }

    @Test public void starterShipFeelsTheSame() {
        assertEquals(100f, HealthRules.damageBase(100f), 0.001f);
    }

    @Test public void armorAndBiggerShipsActuallyHelp() {
        assertEquals(1.2f, toughness(HealthRules.maxHp(100, 2)), 0.01f);
        assertEquals(1.44f, toughness(260f), 0.01f);
        float last = 0;
        for (int hp : Ships.HP) {
            assertTrue("ship hp " + hp, toughness(hp) > last);
            last = toughness(hp);
        }
    }

    @Test public void normalHitsNeverKillFromFullHealth() {
        for (int hp : Ships.HP) assertTrue(HealthRules.damageBase(hp) * 0.5f < hp);
    }

    @Test public void changingShipKeepsHealthRatio() {
        assertEquals(260f, HealthRules.rescale(100f, 100f, 260f), 0.001f);
        assertEquals(130f, HealthRules.rescale(50f, 100f, 260f), 0.001f);
        assertEquals(50f, HealthRules.rescale(130f, 260f, 100f), 0.001f);
        assertEquals(61f, HealthRules.rescale(61f, 100f, 100f), 0f);
        assertEquals(100f, HealthRules.rescale(150f, 0f, 100f), 0f);
    }
}
