package com.planeshooter.game;

import android.content.Context;

/**
 * 闯关关卡表。加新关只需在 ALL 末尾添一行(每 6 关一章),再补上名称和简报文字。
 * power 相当于无尽模式的第几波,决定敌机血量、弹速和 Boss 强度。
 */
final class Levels {

    /** 过关目标:打退全部敌机 / 坚持一段时间 / 打退敌机后击败 Boss。 */
    static final int CLEAR = 0, SURVIVE = 1, BOSS = 2;
    static final int PER_CHAPTER = 6;
    /** 每颗第一次拿到的星星奖励的钻石。 */
    static final int STAR_DIAMONDS = 5;
    /** 三颗星:完成任务 / 没有被击坠 / 剩余生命不少于一半。 */
    static final int STAR_CLEAR = 1, STAR_SAFE = 2, STAR_HP = 4;
    static final int[] STAR_TEXTS = {R.string.star_clear, R.string.star_safe, R.string.star_hp};

    static final class Level {
        final int index, name, brief, tip;
        int goal, power = 1, seconds;
        int[] squads = {1};              // 每一波的敌机数
        int[] mix = {1, 0, 0, 0};        // 小型机 / 中型机 / 大型机 / 俯冲编队(一次 4 架)的出现比例
        float interval = 1f;             // 出敌间隔(秒)
        String gifts = "";               // 必掉道具,按敌机离场的进度依次掉落:P 火力 W 僚机 H 维修 B 炸弹 S 技能 D 护盾
        boolean bigBoss;
        int bossName;                    // Boss 名号编号(形象和招式跟着名号走,见 Ships.BOSS_*_LOOK)
        float bossHp;                    // Boss 血量相对同强度无尽 Boss 的倍数

        private Level(int index, int name, int brief, int tip) {
            this.index = index;
            this.name = name;
            this.brief = brief;
            this.tip = tip;
        }

        private Level clear(int... squads) {
            goal = CLEAR;
            this.squads = squads;
            return this;
        }

        private Level survive(int seconds) {
            goal = SURVIVE;
            this.seconds = seconds;
            return this;
        }

        private Level boss(boolean big, int name, float hp, int... squads) {
            goal = BOSS;
            bigBoss = big;
            bossName = name;
            bossHp = hp;
            this.squads = squads;
            return this;
        }

        private Level enemies(int power, float interval, int small, int medium, int large) {
            this.power = power;
            this.interval = interval;
            mix = new int[]{small, medium, large, 0};
            return this;
        }

        private Level squadrons(int share) {
            mix[3] = share;
            return this;
        }

        private Level drops(String gifts) {
            this.gifts = gifts;
            return this;
        }

        int chapter() {
            return index / PER_CHAPTER;
        }

        boolean chapterEnd() {
            return index % PER_CHAPTER == PER_CHAPTER - 1;
        }

        /** 关卡编号,如 1-3。 */
        String code() {
            return (chapter() + 1) + "-" + (index % PER_CHAPTER + 1);
        }

        String bossName(Context c) {
            return Lang.text(c, bigBoss ? Ships.BOSS_BIG[bossName] : Ships.BOSS_SMALL[bossName]);
        }

        /** 关卡名;Boss 关直接用 Boss 名号。 */
        String name(Context c) {
            return goal == BOSS ? bossName(c) : Lang.text(c, name);
        }

        String brief(Context c) {
            return goal == BOSS ? Lang.text(c, brief, bossName(c)) : Lang.text(c, brief);
        }

        String goalText(Context c) {
            switch (goal) {
                case SURVIVE: return Lang.text(c, R.string.goal_survive, seconds);
                case BOSS: return Lang.text(c, R.string.goal_boss, bossName(c));
                default: return Lang.text(c, R.string.goal_clear, squads.length);
            }
        }

        /** 预计出现的敌机总数,用来分配必掉道具。 */
        int expectedEnemies() {
            int all = mix[0] + mix[1] + mix[2] + mix[3];
            if (goal == SURVIVE) return Math.round(seconds / interval * (all + mix[3] * (GameWorld.SQUADRON - 1)) / all);
            int n = 0;
            for (int s : squads) n += s;
            return n;
        }
    }

    static final int[] CHAPTER_NAMES = {R.string.chapter1_name, R.string.chapter2_name};
    static final int[] CHAPTER_ENDS = {R.string.chapter1_end, R.string.chapter2_end};

    static final Level[] ALL = {
            // 第一章:突围
            new Level(0, R.string.lv1_name, R.string.lv1_brief, R.string.lv1_tip)
                    .clear(12, 14, 16, 18).enemies(1, .9f, 1, 0, 0).drops("PP"),
            new Level(1, R.string.lv2_name, R.string.lv2_brief, R.string.lv2_tip)
                    .clear(14, 16, 18, 20).enemies(3, .85f, 7, 3, 0).drops("WPW"),
            new Level(2, R.string.lv3_name, R.string.lv3_brief, R.string.lv3_tip)
                    .survive(75).enemies(3, .7f, 6, 4, 0).drops("WPHP"),
            new Level(3, R.string.lv4_name, R.string.lv4_brief, R.string.lv4_tip)
                    .clear(14, 16, 18, 20).enemies(7, .85f, 4, 3, 3).drops("PWPBH"),
            new Level(4, 0, R.string.lv5_brief, R.string.lv5_tip)
                    .boss(false, 0, 1.8f, 16, 18).enemies(7, .8f, 6, 3, 1).drops("PWPH"),
            new Level(5, 0, R.string.lv6_brief, R.string.lv6_tip)
                    .boss(true, 0, 1.6f, 16, 18, 20).enemies(8, .75f, 5, 3, 2).drops("PWPHPS"),
            // 第二章:深渊(俯冲编队)
            new Level(6, R.string.lv7_name, R.string.lv7_brief, R.string.lv7_tip)
                    .clear(20, 22, 24, 26).enemies(9, .8f, 6, 3, 0).squadrons(3).drops("PWPH"),
            new Level(7, R.string.lv8_name, R.string.lv8_brief, R.string.lv8_tip)
                    .clear(22, 24, 26, 28).enemies(10, .75f, 3, 4, 0).squadrons(4).drops("PWDPH"),
            new Level(8, R.string.lv9_name, R.string.lv9_brief, R.string.lv9_tip)
                    .survive(85).enemies(10, .7f, 4, 4, 1).squadrons(2).drops("PWPHDP"),
            new Level(9, R.string.lv10_name, R.string.lv10_brief, R.string.lv10_tip)
                    .clear(22, 24, 26, 28).enemies(11, .8f, 2, 2, 4).squadrons(3).drops("PWPHBPD"),
            new Level(10, 0, R.string.lv11_brief, R.string.lv11_tip)
                    .boss(false, 7, 1.9f, 20, 24).enemies(10, .8f, 4, 3, 1).squadrons(4).drops("PWPHPD"),
            new Level(11, 0, R.string.lv12_brief, R.string.lv12_tip)
                    .boss(true, 1, 1.6f, 20, 22, 24).enemies(11, .75f, 4, 3, 2).squadrons(2).drops("PWPHPDPS"),
    };

    private Levels() {
    }

    /** 上一关过了才开放。 */
    static boolean open(Context c, int i) {
        return Extras.get().open(c, i == 0 || done(c, i - 1));
    }

    static boolean done(Context c, int i) {
        return (Prefs.getLevelStars(c, i) & STAR_CLEAR) != 0;
    }

    /** 第一个还没通过的关卡;全部通过时返回 -1。 */
    static int next(Context c) {
        for (int i = 0; i < ALL.length; i++) if (!done(c, i)) return i;
        return -1;
    }

    static int starCount(Context c) {
        int n = 0;
        for (int i = 0; i < CHAPTER_NAMES.length; i++) n += starCount(c, i);
        return n;
    }

    static int starCount(Context c, int chapter) {
        int n = 0;
        for (int i = 0; i < PER_CHAPTER; i++) n += Integer.bitCount(Prefs.getLevelStars(c, chapter * PER_CHAPTER + i));
        return n;
    }

    /** 翻到某一章时先看哪一关:第一个没通过的,全通过了就看第一关。 */
    static int firstOf(Context c, int chapter) {
        for (int i = chapter * PER_CHAPTER; i < (chapter + 1) * PER_CHAPTER; i++) if (!done(c, i)) return i;
        return chapter * PER_CHAPTER;
    }
}
