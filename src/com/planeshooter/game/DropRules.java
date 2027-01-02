package com.planeshooter.game;

/**
 * 无尽模式的道具掉落规则(纯计算,便于单元测试)。
 * 前 15 波照旧;之后先慢后快地逐渐变少,第 35 波降到最低,再往后不变——始终会掉,只是少一些。
 * P、H、S 最少剩四成,B、W、D 最少剩七成。
 * 金币、钻石和大 Boss 进二阶段时掉的 D + P 不受影响;Boss 死后不掉东西,后期主要靠补给站(维修、买僚机和 S)。
 */
final class DropRules {

    private static final int FULL_UNTIL = 15;     // 到这一波为止掉落不变
    private static final int LOWEST_AT = 35;      // 从这一波起掉落最少
    private static final float LOWEST = 0.4f;     // P / H / S 最少剩几成;其余道具只减一半的幅度

    private DropRules() {
    }

    /** 这种道具在第 wave 波还剩几成掉落(1 = 和前期一样)。 */
    static float keep(int kind, int wave) {
        float k = Math.max(0f, Math.min(1f, (wave - FULL_UNTIL) / (float) (LOWEST_AT - FULL_UNTIL)));
        float drop = (1f - LOWEST) * k * k * (3 - 2 * k);      // 平滑过渡:刚开始几乎感觉不到
        boolean strong = kind == GameWorld.PU_WEAPON || kind == GameWorld.PU_LIFE || kind == GameWorld.PU_SKILL;
        return 1f - (strong ? drop : drop * 0.5f);
    }

    /** 保底间隔:掉落剩几成,就要多等几倍的波数。 */
    static int wait(int waves, float keep) {
        return Math.round(waves / keep);
    }

    /** 这一波要不要保底一个 P:前期每 4 波一个,之后间隔随掉落一起慢慢拉长。 */
    static boolean weaponDue(int wave) {
        return due(GameWorld.PU_WEAPON, wave, 4);
    }

    /** 这一波要不要保底一个 W:前期每波一个。 */
    static boolean wingDue(int wave) {
        return due(GameWorld.PU_WING, wave, 1);
    }

    /** 每波攒一点进度,攒满一份就保底一次;只由波次决定,不用存档。 */
    private static boolean due(int kind, int wave, int every) {
        double before = 0;
        for (int w = 1; w < wave; w++) before += keep(kind, w) / (double) every;
        return Math.floor(before + keep(kind, wave) / (double) every + 1e-6) > Math.floor(before + 1e-6);
    }
}
