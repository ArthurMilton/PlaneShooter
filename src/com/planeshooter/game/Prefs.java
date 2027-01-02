package com.planeshooter.game;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 设置 / 游戏存档 / 最高分 的统一持久化入口(基于 SharedPreferences)。 */
public final class Prefs {

    private static final String FILE = "planeshooter";

    // 设置项
    private static final String K_SOUND = "soundOn";
    private static final String K_MUSIC = "musicOn";
    private static final String K_VIBRATE = "vibrateOn";
    private static final String K_DIFFICULTY = "difficulty";     // 0 简单 1 普通 2 困难
    private static final String K_SENSITIVITY = "sensitivity";   // 触摸灵敏度 50~200(百分比)
    private static final String K_CONTROL = "controlMode";       // 0 相对拖动 1 跟随手指

    private static final String K_LANGUAGE = "language";         // 语言标签,空 = 跟随系统

    // 金币 / 钻石与强化
    private static final String K_COINS = "coinBank";
    private static final String K_DIAMONDS = "diamondBank";
    // 战前准备(钻石购买,每局重置)
    private static final String K_UP_WEAPON = "upWeapon";   // 初始火力 0..3
    private static final String K_UP_LIFE = "upLife";       // 强化装甲 0..2
    private static final String K_UP_BOMB = "upBomb";       // 开局炸弹 0..2
    private static final String K_UP_MAGNET = "upMagnet";   // 磁铁范围 0..3
    // 补给站(金币购买,新游戏归零的局内强化)
    private static final String K_UP_DMG = "upDamage";      // 武器伤害,无上限
    private static final String K_UP_BOMBPOW = "upBombPow";  // 炸弹威力,无上限
    private static final String K_SKILL_DUR = "skillDurLv";  // S 持续时间等级 0..4(8→24s)

    // 机库(战机 / 僚机类型,bitmask 拥有 + 当前装备)
    private static final String K_SHIPS_OWNED = "shipsOwned";
    private static final String K_SHIP_SEL = "shipSel";
    private static final String K_WINGS_OWNED = "wingsOwned";
    private static final String K_WING_SEL = "wingSel";

    // 游戏存档
    private static final String K_HAS_SAVE = "hasSave";
    private static final String K_SV_SCORE = "sv_score";
    private static final String K_SV_LIVES = "sv_lives";
    private static final String K_SV_BOMBS = "sv_bombs";
    private static final String K_SV_WEAPON = "sv_weapon";
    private static final String K_SV_WAVE = "sv_wave";
    private static final String K_SV_DIFF = "sv_difficulty";

    // 闯关:每关已拿到的星星(位标志),以及选关页正在看的关卡
    private static final String K_LEVEL_STARS = "levelStars_";
    private static final String K_LEVEL_VIEW = "levelView";

    // 最高分(格式: score,wave,timeMillis;score,wave,timeMillis;...)
    private static final String K_SCORES = "highScores";

    public static final int MAX_SCORES = 10;

    private Prefs() {
    }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    // ---------------- 设置 ----------------

    public static boolean isSoundOn(Context c) {
        return sp(c).getBoolean(K_SOUND, true);
    }

    public static void setSoundOn(Context c, boolean on) {
        sp(c).edit().putBoolean(K_SOUND, on).apply();
    }

    public static boolean isMusicOn(Context c) {
        return sp(c).getBoolean(K_MUSIC, true);
    }

    public static void setMusicOn(Context c, boolean on) {
        sp(c).edit().putBoolean(K_MUSIC, on).apply();
    }

    public static boolean isVibrateOn(Context c) {
        return sp(c).getBoolean(K_VIBRATE, true);
    }

    public static void setVibrateOn(Context c, boolean on) {
        sp(c).edit().putBoolean(K_VIBRATE, on).apply();
    }

    public static int getDifficulty(Context c) {
        return sp(c).getInt(K_DIFFICULTY, 1);
    }

    public static void setDifficulty(Context c, int d) {
        sp(c).edit().putInt(K_DIFFICULTY, d).apply();
    }

    public static int getSensitivity(Context c) {
        return sp(c).getInt(K_SENSITIVITY, 100);
    }

    public static void setSensitivity(Context c, int percent) {
        sp(c).edit().putInt(K_SENSITIVITY, percent).apply();
    }

    /** 操作方式:0 相对拖动,1 跟随手指。 */
    public static int getControlMode(Context c) {
        return sp(c).getInt(K_CONTROL, 0);
    }

    public static void setControlMode(Context c, int mode) {
        sp(c).edit().putInt(K_CONTROL, mode).apply();
    }

    /** 玩家手动选择的语言标签;空字符串表示跟随系统。 */
    public static String getLanguage(Context c) {
        return sp(c).getString(K_LANGUAGE, "");
    }

    public static void setLanguage(Context c, String tag) {
        sp(c).edit().putString(K_LANGUAGE, tag).apply();
    }

    // ---------------- 金币与强化 ----------------

    public static long getCoins(Context c) {
        return Extras.get().coins(c, sp(c).getLong(K_COINS, 0));
    }

    public static void addCoins(Context c, long delta) {
        long v = sp(c).getLong(K_COINS, 0) + delta;
        if (v < 0) v = 0;
        sp(c).edit().putLong(K_COINS, v).apply();
    }

    public static long getDiamonds(Context c) {
        return Extras.get().diamonds(c, sp(c).getLong(K_DIAMONDS, 0));
    }

    public static void addDiamonds(Context c, long delta) {
        long v = sp(c).getLong(K_DIAMONDS, 0) + delta;
        if (v < 0) v = 0;
        sp(c).edit().putLong(K_DIAMONDS, v).apply();
    }

    private static String upKey(int kind) {
        switch (kind) {
            case 0: return K_UP_WEAPON;
            case 1: return K_UP_LIFE;
            case 2: return K_UP_BOMB;
            case 3: return K_UP_MAGNET;
            case 4: return K_UP_DMG;
            default: return K_UP_BOMBPOW;
        }
    }

    /** 强化等级。kind: 0 火力 1 装甲 2 炸弹 3 磁铁(以上钻石永久) 4 武器伤害 5 炸弹威力(金币局内) */
    public static int getUpgrade(Context c, int kind) {
        return sp(c).getInt(upKey(kind), 0);
    }

    public static void setUpgrade(Context c, int kind, int level) {
        sp(c).edit().putInt(upKey(kind), level).apply();
    }

    /** S 技能持续时间等级 0..4 → 8/12/16/20/24 秒。 */
    public static int getSkillDurLevel(Context c) {
        return sp(c).getInt(K_SKILL_DUR, 0);
    }

    public static void setSkillDurLevel(Context c, int lv) {
        sp(c).edit().putInt(K_SKILL_DUR, lv).apply();
    }

    /** 新游戏(进入战前准备时):清空全部强化等级(钻石/金币局内强化都归零)。 */
    public static void resetUpgrades(Context c) {
        sp(c).edit()
                .putInt(K_UP_WEAPON, 0)
                .putInt(K_UP_LIFE, 0)
                .putInt(K_UP_BOMB, 0)
                .putInt(K_UP_MAGNET, 0)
                .putInt(K_UP_DMG, 0)
                .putInt(K_UP_BOMBPOW, 0)
                .putInt(K_SKILL_DUR, 0)
                .apply();
    }

    /** 继续游戏:把存档里的强化等级快照恢复到当前生效值。 */
    public static void restoreRunUpgrades(Context c) {
        SharedPreferences p = sp(c);
        sp(c).edit()
                .putInt(K_UP_WEAPON, p.getInt("sv_up0", 0))
                .putInt(K_UP_LIFE, p.getInt("sv_up1", 0))
                .putInt(K_UP_BOMB, p.getInt("sv_up2", 0))
                .putInt(K_UP_MAGNET, p.getInt("sv_up3", 0))
                .putInt(K_UP_DMG, p.getInt("sv_up4", 0))
                .putInt(K_UP_BOMBPOW, p.getInt("sv_up5", 0))
                .putInt(K_SKILL_DUR, p.getInt("sv_skilldur", 0))
                .apply();
    }

    // ---------------- 机库 ----------------

    public static boolean isShipOwned(Context c, int idx) {
        return Extras.get().open(c, idx == 0 || (sp(c).getInt(K_SHIPS_OWNED, 1) & (1 << idx)) != 0);
    }

    public static void ownShip(Context c, int idx) {
        int m = sp(c).getInt(K_SHIPS_OWNED, 1) | (1 << idx);
        sp(c).edit().putInt(K_SHIPS_OWNED, m).apply();
    }

    public static int getSelectedShip(Context c) {
        int s = sp(c).getInt(K_SHIP_SEL, 0);
        return (s >= 0 && s < Ships.NAMES.length && isShipOwned(c, s)) ? s : 0;
    }

    public static void setSelectedShip(Context c, int idx) {
        sp(c).edit().putInt(K_SHIP_SEL, idx).apply();
    }

    public static boolean isWingOwned(Context c, int idx) {
        return Extras.get().open(c, idx == 0 || (sp(c).getInt(K_WINGS_OWNED, 1) & (1 << idx)) != 0);
    }

    public static void ownWing(Context c, int idx) {
        int m = sp(c).getInt(K_WINGS_OWNED, 1) | (1 << idx);
        sp(c).edit().putInt(K_WINGS_OWNED, m).apply();
    }

    public static int getSelectedWing(Context c) {
        int s = sp(c).getInt(K_WING_SEL, 0);
        return (s >= 0 && s < Ships.WING_NAMES.length && isWingOwned(c, s)) ? s : 0;
    }

    public static void setSelectedWing(Context c, int idx) {
        sp(c).edit().putInt(K_WING_SEL, idx).apply();
    }

    // ---------------- 游戏存档 ----------------

    /** 游戏进度快照,继续游戏时从所存波次开头恢复。 */
    public static class SaveData {
        public long score;
        public int lives;
        public int bombs;
        public int weapon;
        public int wave;
        public int difficulty;
        public int wings;
        public int skill;
        // 保底掉落波次计数(钻石/H/护盾/技能/炸弹),继续游戏恢复,不刷新
        public int cDia, cH, cShield, cSkill, cBomb;
        public int savedMax;   // 存档时的生命上限(防换机白嫖回血)
        public int revives;            // 本局已用复活次数
        public boolean downed;         // 存档时已被击坠,继续游戏回到复活界面
        public boolean waveBegun;      // 所存波次是否已开始(补给站内存档为 false)
        public int due;                // 已触发但还没掉落的保底(标志位)
    }

    /** 保存复活次数、击坠状态与待发保底(随存档持久化)。 */
    public static void saveRunFlags(Context c, int revives, boolean downed, boolean waveBegun, int due) {
        sp(c).edit()
                .putInt("sv_revives", revives).putBoolean("sv_downed", downed)
                .putBoolean("sv_begun", waveBegun).putInt("sv_due", due).apply();
    }

    /** 保存保底掉落波次计数(随存档持久化)。 */
    public static void saveCounters(Context c, int dia, int h, int shield, int skill, int bomb) {
        sp(c).edit()
                .putInt("sv_cdia", dia).putInt("sv_ch", h).putInt("sv_cshield", shield)
                .putInt("sv_cskill", skill).putInt("sv_cbomb", bomb).apply();
    }

    public static boolean hasSave(Context c) {
        return sp(c).getBoolean(K_HAS_SAVE, false);
    }

    public static void saveGame(Context c, long score, int lives, int bombs, int weapon, int wave, int difficulty, int wings, int skill, int hpMax) {
        SharedPreferences p = sp(c);
        p.edit()
                .putBoolean(K_HAS_SAVE, true)
                .putLong(K_SV_SCORE, score)
                .putInt(K_SV_LIVES, lives)
                .putInt("sv_hpmax", hpMax)
                .putInt(K_SV_BOMBS, bombs)
                .putInt(K_SV_WEAPON, weapon)
                .putInt(K_SV_WAVE, wave)
                .putInt(K_SV_DIFF, difficulty)
                .putInt("sv_wings", wings)
                .putInt("sv_skill", skill)
                // 强化等级快照(继续游戏恢复,避免被新游戏战前准备的归零波及)
                .putInt("sv_up0", p.getInt(K_UP_WEAPON, 0))
                .putInt("sv_up1", p.getInt(K_UP_LIFE, 0))
                .putInt("sv_up2", p.getInt(K_UP_BOMB, 0))
                .putInt("sv_up3", p.getInt(K_UP_MAGNET, 0))
                .putInt("sv_up4", p.getInt(K_UP_DMG, 0))
                .putInt("sv_up5", p.getInt(K_UP_BOMBPOW, 0))
                .putInt("sv_skilldur", p.getInt(K_SKILL_DUR, 0))
                .apply();
    }

    public static SaveData loadGame(Context c) {
        if (!hasSave(c)) return null;
        SharedPreferences p = sp(c);
        SaveData d = new SaveData();
        d.score = p.getLong(K_SV_SCORE, 0);
        d.lives = p.getInt(K_SV_LIVES, 3);
        d.savedMax = p.getInt("sv_hpmax", 0);
        d.bombs = p.getInt(K_SV_BOMBS, 2);
        d.weapon = p.getInt(K_SV_WEAPON, 1);
        d.wave = p.getInt(K_SV_WAVE, 1);
        d.difficulty = p.getInt(K_SV_DIFF, 1);
        d.wings = p.getInt("sv_wings", 0);
        d.skill = p.getInt("sv_skill", 0);
        d.cDia = p.getInt("sv_cdia", 0);
        d.cH = p.getInt("sv_ch", 0);
        d.cShield = p.getInt("sv_cshield", 0);
        d.cSkill = p.getInt("sv_cskill", 0);
        d.cBomb = p.getInt("sv_cbomb", 0);
        // 旧版存档没有以下字段,取默认值即可正常继续
        d.revives = p.getInt("sv_revives", 0);
        d.downed = p.getBoolean("sv_downed", false);
        d.waveBegun = p.getBoolean("sv_begun", true);
        d.due = p.getInt("sv_due", 0);
        return d;
    }

    public static void clearSave(Context c) {
        sp(c).edit().putBoolean(K_HAS_SAVE, false).apply();
    }

    // ---------------- 闯关 ----------------

    public static int getLevelStars(Context c, int level) {
        return sp(c).getInt(K_LEVEL_STARS + level, 0);
    }

    /** 记下这次拿到的星星(可分多次凑齐),返回其中第一次拿到的。 */
    public static int addLevelStars(Context c, int level, int stars) {
        int had = getLevelStars(c, level);
        sp(c).edit().putInt(K_LEVEL_STARS + level, had | stars).apply();
        return stars & ~had;
    }

    public static int getLevelView(Context c) {
        return sp(c).getInt(K_LEVEL_VIEW, 0);
    }

    public static void setLevelView(Context c, int level) {
        sp(c).edit().putInt(K_LEVEL_VIEW, level).apply();
    }

    // ---------------- 最高分 ----------------

    public static class ScoreEntry {
        public long score;
        public int wave;
        public long time;

        public String formatTime() {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(time));
        }
    }

    public static List<ScoreEntry> getScores(Context c) {
        List<ScoreEntry> list = new ArrayList<ScoreEntry>();
        String raw = sp(c).getString(K_SCORES, "");
        if (raw == null || raw.length() == 0) return list;
        String[] items = raw.split(";");
        for (String it : items) {
            String[] f = it.split(",");
            if (f.length < 3) continue;
            try {
                ScoreEntry e = new ScoreEntry();
                e.score = Long.parseLong(f[0]);
                e.wave = Integer.parseInt(f[1]);
                e.time = Long.parseLong(f[2]);
                list.add(e);
            } catch (NumberFormatException ignored) {
            }
        }
        return list;
    }

    /** 记录一局成绩,保留前十;返回该成绩名次(1 开始),未上榜返回 -1。 */
    public static int addScore(Context c, long score, int wave) {
        if (score <= 0) return -1;
        List<ScoreEntry> list = getScores(c);
        ScoreEntry e = new ScoreEntry();
        e.score = score;
        e.wave = wave;
        e.time = System.currentTimeMillis();

        int pos = list.size();
        for (int i = 0; i < list.size(); i++) {
            if (score > list.get(i).score) {
                pos = i;
                break;
            }
        }
        list.add(pos, e);
        while (list.size() > MAX_SCORES) list.remove(list.size() - 1);

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(';');
            ScoreEntry s = list.get(i);
            sb.append(s.score).append(',').append(s.wave).append(',').append(s.time);
        }
        sp(c).edit().putString(K_SCORES, sb.toString()).apply();
        return pos < MAX_SCORES ? pos + 1 : -1;
    }

    public static long getBestScore(Context c) {
        List<ScoreEntry> list = getScores(c);
        return list.isEmpty() ? 0 : list.get(0).score;
    }

    public static void clearScores(Context c) {
        sp(c).edit().remove(K_SCORES).apply();
    }
}
