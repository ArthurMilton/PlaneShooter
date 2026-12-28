package com.planeshooter.game;

/**
 * 玩家血量规则(纯计算,便于单元测试)。
 * 受伤仍按百分比算,但超出初始战机的那部分血量只有一半计入伤害基数:
 * 100 血手感不变;150 血约多扛两成;260 血约多扛四成。
 */
final class HealthRules {

    /** 伤害基准血量 = 初始战机「苍隼」。 */
    static final float BASE_HP = 100f;
    /** 强化装甲每级增加的生命上限。 */
    static final float ARMOR_HP = 25f;

    private HealthRules() {
    }

    /** 战机基础血量 + 强化装甲。 */
    static float maxHp(int shipHp, int armorLevel) {
        return shipHp + ARMOR_HP * armorLevel;
    }

    /** 百分比伤害所乘的基数:超出 {@link #BASE_HP} 的血量只计一半。 */
    static float damageBase(float hpMax) {
        return hpMax <= BASE_HP ? hpMax : BASE_HP + (hpMax - BASE_HP) * 0.5f;
    }

    /** 生命上限变化(换机 / 加装甲)时按原血量比例折算:不会变残血,也不能借换机回血。 */
    static float rescale(float hp, float oldMax, float newMax) {
        if (oldMax <= 0 || oldMax == newMax) return Math.min(hp, newMax);
        return Math.min(hp * newMax / oldMax, newMax);
    }
}
