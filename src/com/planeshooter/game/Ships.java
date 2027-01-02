package com.planeshooter.game;

/** 战机与僚机类型定义表(机库购买 + 游戏内属性共用)。名称为文字资源编号,用 Lang.text 取当前语言。 */
public final class Ships {

    // ---- 战机(7 架;前 4 金币购买,后 3 钻石购买)----
    public static final int[] NAMES = {
            R.string.ship_falcon, R.string.ship_flame, R.string.ship_thunder, R.string.ship_phantom,
            R.string.ship_flagship, R.string.ship_annihilator, R.string.ship_fortress};
    // 价格:0-3 为金币数;4-6 为钻石数
    public static final long[] PRICES = {0, 3000, 8000, 15000, 100, 200, 300};
    public static final boolean[] DIAMOND = {false, false, false, false, true, true, true};
    public static final int[] HP = {100, 125, 150, 180, 220, 240, 260};
    // 各战机基础攻击值(子弹伤害倍率 = ATK/100)
    public static final int[] ATK = {100, 120, 140, 160, 180, 200, 220};
    public static final int[] SLOTS = {2, 2, 2, 2, 2, 2, 4};       // 僚机位
    public static final float[] SCALE = {1f, 1f, 1.05f, 0.95f, 1.12f, 1.18f, 1.38f};
    public static final int[] TOP = {0xFF80D8FF, 0xFFFF8A80, 0xFFFFE57F, 0xFFB39DDB, 0xFF8C9EFF, 0xFFEA80FC, 0xFFA5D6A7};
    public static final int[] BOT = {0xFF1565C0, 0xFFC62828, 0xFFF9A825, 0xFF4527A0, 0xFF283593, 0xFF4A148C, 0xFF2E7D32};

    // 机库里的一句话介绍
    public static final int[] DESCS = {
            R.string.ship_falcon_desc, R.string.ship_flame_desc, R.string.ship_thunder_desc, R.string.ship_phantom_desc,
            R.string.ship_flagship_desc, R.string.ship_annihilator_desc, R.string.ship_fortress_desc};

    // ---- 战机专属技能(S 技能,激活 8 秒;v4.2 各机独特机制)----
    public static final int[] SHIP_SKILL = {
            R.string.skill_falcon, R.string.skill_flame, R.string.skill_thunder, R.string.skill_phantom,
            R.string.skill_flagship, R.string.skill_annihilator, R.string.skill_fortress};
    public static final int[] SKILL_DESCS = {
            R.string.skill_falcon_desc, R.string.skill_flame_desc, R.string.skill_thunder_desc, R.string.skill_phantom_desc,
            R.string.skill_flagship_desc, R.string.skill_annihilator_desc, R.string.skill_fortress_desc};

    // ---- Boss 名号(每类至少 10 个)----
    public static final int[] BOSS_SMALL = {
            R.string.boss_small_0, R.string.boss_small_1, R.string.boss_small_2, R.string.boss_small_3,
            R.string.boss_small_4, R.string.boss_small_5, R.string.boss_small_6, R.string.boss_small_7,
            R.string.boss_small_8, R.string.boss_small_9};
    public static final int[] BOSS_BIG = {
            R.string.boss_big_0, R.string.boss_big_1, R.string.boss_big_2, R.string.boss_big_3,
            R.string.boss_big_4, R.string.boss_big_5, R.string.boss_big_6, R.string.boss_big_7,
            R.string.boss_big_8, R.string.boss_big_9};
    // 每个名号固定一种形象(BossArt 的编号),全部不重复
    public static final int[] BOSS_SMALL_LOOK = {0, 8, 1, 9, 10, 5, 11, 12, 2, 13};
    public static final int[] BOSS_BIG_LOOK = {7, 14, 15, 16, 4, 6, 17, 3, 18, 19};

    // ---- 僚机类型(6 种)----
    public static final int[] WING_NAMES = {
            R.string.wing_gun, R.string.wing_spread, R.string.wing_missile,
            R.string.wing_beam, R.string.wing_arc, R.string.wing_piercer};
    public static final int[] WING_DESCS = {
            R.string.wing_gun_desc, R.string.wing_spread_desc, R.string.wing_missile_desc,
            R.string.wing_beam_desc, R.string.wing_arc_desc, R.string.wing_piercer_desc};
    // 价格:0-2 为金币数;3-5 为钻石数
    public static final long[] WING_PRICES = {0, 2000, 6000, 250, 120, 200};
    /** 机库里的排列顺序(从便宜到贵);编号写在存档里,不能改。 */
    public static final int[] WING_ORDER = {0, 1, 2, 4, 5, 3};
    public static final boolean[] WING_DIAMOND = {false, false, false, true, true, true};
    public static final int[] WING_COLORS = {0xFF4FC3F7, 0xFFFFB74D, 0xFFCFD8DC, 0xFF1DE9B6, 0xFFFFEE58, 0xFFD500F9};
    public static final int[] WING_BOT = {0xFF1565C0, 0xFFE65100, 0xFF607D8B, 0xFF00796B, 0xFFF57F17, 0xFF6A1B9A};   // 机身渐变的深色端
    // 僚机固定血量(按种类递增,越贵越耐打)
    public static final int[] WING_HP = {100, 125, 150, 275, 200, 250};

    private Ships() {
    }
}
