package com.planeshooter.game;

/** 战机与僚机类型定义表(机库购买 + 游戏内属性共用)。 */
public final class Ships {

    // ---- 战机(7 架;前 4 金币购买,后 3 钻石购买)----
    public static final String[] NAMES = {"苍隼", "赤焰", "雷霆", "幽灵", "星河旗舰", "湮灭者", "堡垒轰炸机"};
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

    public static String shipDesc(int i) {
        String extra = i == 5 ? " · 贯穿波动炮" : (i == 6 ? " · 重型轰炸机" : "");
        return "攻 " + ATK[i] + " · 生命 " + HP[i] + " · 僚机位 " + SLOTS[i] + extra;
    }

    // ---- 战机专属技能(S 技能,激活 8 秒;v4.2 各机独特机制)----
    public static final String[] SHIP_SKILL = {
            "锁定猎杀", "熔火喷流", "雷暴过载", "幻影分身", "星海弹幕", "湮灭射线", "饱和轰炸"};

    // ---- Boss 名号(每类至少 10 个)----
    public static final String[] BOSS_SMALL = {
            "赤蜂", "毒蝎", "幽冥", "铁颚", "狂鲨", "噬星者", "暗影", "血隼", "蝗将", "裂空"};
    public static final String[] BOSS_BIG = {
            "灭世巨像", "深渊领主", "苍穹霸主", "炼狱魔王", "虚空母舰",
            "雷霆战神", "死亡使者", "星海泰坦", "末日审判", "湮灭之王"};

    /** 按波数取 Boss 名号(5/15/25… 小;10/20/30… 大)。 */
    public static String bossName(int wave) {
        boolean big = wave % 10 == 0;
        int idx = big ? (wave / 10 - 1) : ((wave - 5) / 10);
        idx = ((idx % 10) + 10) % 10;
        return big ? BOSS_BIG[idx] : BOSS_SMALL[idx];
    }

    // ---- 僚机类型(6 种)----
    public static final String[] WING_NAMES = {"机炮僚机", "散射僚机", "导弹僚机", "光束僚机", "电弧僚机", "穿甲僚机"};
    public static final String[] WING_DESCS = {
            "直射机炮,稳定输出",
            "三向散射,覆盖更广",
            "追踪导弹,自动锁敌",
            "每隔约 4 秒喷射 1 秒激光,可抵挡敌方子弹",
            "链式闪电,自动跳劈最多 3 个敌人",
            "重型穿甲炮,完全贯穿所有敌机(伤害 x2)",
    };
    // 价格:0-2 为金币数;3-5 为钻石数
    public static final long[] WING_PRICES = {0, 2000, 6000, 80, 120, 200};
    public static final boolean[] WING_DIAMOND = {false, false, false, true, true, true};
    public static final int[] WING_COLORS = {0xFF4FC3F7, 0xFFFFB74D, 0xFFCFD8DC, 0xFF1DE9B6, 0xFFFFEE58, 0xFFD500F9};
    // 僚机固定血量(按种类递增,越贵越耐打)
    public static final int[] WING_HP = {100, 125, 150, 175, 200, 250};

    private Ships() {
    }
}
