package com.planeshooter.game;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;

import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.*;

/** 在 JVM 上用真实的 GameWorld + Prefs 验证存档、复活、换机与 Boss 残骸规则(绘制与音频为空实现)。 */
public class GameWorldRulesTest {
    private static final int PLAYING = 0, PAUSED = 1, GAMEOVER = 2, REVIVE = 3, SHOP = 4;
    private static final int DMG = 4, ARMOR = 1;

    private FakeContext ctx;

    @Before public void setUp() throws Exception {
        ctx = new FakeContext();
        // 跳过 SoundManager.init:它会合成并写出音频文件
        Constructor<SoundManager> c = SoundManager.class.getDeclaredConstructor();
        c.setAccessible(true);
        SoundManager silent = c.newInstance();
        set(silent, "app", ctx);
        Field f = SoundManager.class.getDeclaredField("instance");
        f.setAccessible(true);
        f.set(null, silent);
    }

    private GameWorld open(Prefs.SaveData save, boolean paused) {
        GameWorld w = new GameWorld(ctx, save, paused);
        w.resize(720, 1280, 0);
        return w;
    }

    private GameWorld newGame() { return open(null, false); }

    /** 退出到主菜单再点「继续游戏」。 */
    private GameWorld exitAndContinue(GameWorld w) {
        w.onActivityPause();
        Prefs.SaveData save = Prefs.loadGame(ctx);
        assertNotNull("run must be saved", save);
        return open(save, false);
    }

    // ---------------- 保底 ----------------

    @Test public void reenteringSameWaveNeverAdvancesGuaranteedDrops() throws Exception {
        String[] counters = {"waveDiaCounter", "waveHCounter", "waveShieldCounter", "waveSkillCounter", "waveBombCounter"};
        GameWorld w = newGame();
        int[] before = new int[counters.length];
        for (int i = 0; i < counters.length; i++) before[i] = (int) get(w, counters[i]);
        for (int n = 0; n < 30; n++) w = exitAndContinue(w);
        for (int i = 0; i < counters.length; i++) assertEquals(counters[i], before[i], get(w, counters[i]));
        assertEquals(false, get(w, "diaDue"));
        assertEquals(1, get(w, "wave"));
    }

    @Test public void pendingDropSurvivesExitButClaimedDropDoesNotReturn() throws Exception {
        GameWorld w = newGame();
        set(w, "diaDue", true);
        w = exitAndContinue(w);
        assertEquals(true, get(w, "diaDue"));
        set(w, "diaDue", false);
        w = exitAndContinue(w);
        assertEquals(false, get(w, "diaDue"));
    }

    @Test public void nextWaveStillAdvancesCountersOnceIncludingAfterShopExit() throws Exception {
        GameWorld w = newGame();
        set(w, "waveDiaCounter", 5);
        call(w, "startWave", 2);
        assertEquals(4, get(w, "waveDiaCounter"));
        // 补给站里退出:第 11 波还没开始,继续时要正常计一次
        set(w, "wave", 11);
        set(w, "state", SHOP);
        w = exitAndContinue(w);
        assertEquals(11, get(w, "wave"));
        assertEquals(3, get(w, "waveDiaCounter"));
        w = exitAndContinue(w);
        assertEquals(3, get(w, "waveDiaCounter"));
    }

    // ---------------- 复活 ----------------

    @Test public void revivesStayLimitedAcrossExits() throws Exception {
        Prefs.addDiamonds(ctx, 1000);
        GameWorld w = newGame();
        long[] costs = {20, 40, 80, 160};
        for (int i = 0; i < costs.length; i++) {
            die(w);
            assertEquals(REVIVE, get(w, "state"));
            w = exitAndContinue(w);          // 在复活界面退出
            assertEquals("must return to revive screen", REVIVE, get(w, "state"));
            long before = Prefs.getDiamonds(ctx);
            call(w, "doRevive");
            assertEquals(costs[i], before - Prefs.getDiamonds(ctx));
            assertEquals(PLAYING, get(w, "state"));
            assertEquals(get(w, "hpMax"), get(w, "hp"));
            w = exitAndContinue(w);          // 复活后退出
            assertEquals(PLAYING, get(w, "state"));
            assertEquals(i + 1, get(w, "revivesUsed"));
        }
        die(w);
        assertEquals(GAMEOVER, get(w, "state"));
        assertFalse(Prefs.hasSave(ctx));
    }

    @Test public void leavingDuringDeathAnimationIsNotAFreeRevive() throws Exception {
        GameWorld w = newGame();
        call(w, "playerHit", 999999f);
        w.advance(0.05f);
        w = exitAndContinue(w);
        assertEquals(REVIVE, get(w, "state"));

        set(w, "revivesUsed", 4);
        w = exitAndContinue(w);
        assertEquals("no revives left", GAMEOVER, get(w, "state"));
        assertFalse(Prefs.hasSave(ctx));
    }

    @Test public void systemRestoreKeepsReviveScreenAndOtherwisePauses() throws Exception {
        GameWorld w = newGame();
        w.onActivityPause();
        assertEquals(PAUSED, get(open(Prefs.loadGame(ctx), true), "state"));
        die(w = newGame());
        w.onActivityPause();
        assertEquals(REVIVE, get(open(Prefs.loadGame(ctx), true), "state"));
    }

    @Test public void saveFromPreviousVersionStillLoads() throws Exception {
        newGame().onActivityPause();
        ctx.prefs.edit().remove("sv_revives").remove("sv_downed").remove("sv_begun").remove("sv_due").apply();
        GameWorld w = open(Prefs.loadGame(ctx), false);
        assertEquals(PLAYING, get(w, "state"));
        assertEquals(0, get(w, "revivesUsed"));
        assertEquals(100f, get(w, "hp"));
    }

    // ---------------- 重开 ----------------

    @Test public void restartKeepsOldSaveIntactUntilNewRunStarts() throws Exception {
        GameWorld w = newGame();
        Prefs.setUpgrade(ctx, DMG, 7);
        set(w, "pendingBank", 50L);
        w.handleBack();
        call(w, "restartRun");
        Prefs.resetUpgrades(ctx);            // 战前准备页打开时会执行
        w.onActivityPause();                 // 旧页面收尾,不得用归零后的强化覆盖存档
        assertEquals(50, Prefs.getCoins(ctx));
        // 误触后返回主菜单继续原来那局
        assertEquals(1.7f, (float) get(open(Prefs.loadGame(ctx), false), "pDmgMult"), 0.001f);
        // 真正出战:全新一局
        Prefs.resetUpgrades(ctx);
        assertEquals(1f, (float) get(newGame(), "pDmgMult"), 0.001f);
    }

    @Test public void gameOverClearsRunUpgrades() throws Exception {
        GameWorld w = newGame();
        Prefs.setUpgrade(ctx, DMG, 3);
        Prefs.setUpgrade(ctx, ARMOR, 2);
        call(w, "gameOver");
        assertEquals(0, Prefs.getUpgrade(ctx, DMG));
        assertEquals(0, Prefs.getUpgrade(ctx, ARMOR));
    }

    // ---------------- 血量 ----------------

    @Test public void shopKeepsHealthRatioAndRepairPriceCannotBeGamed() throws Exception {
        for (int i = 0; i < Ships.HP.length; i++) Prefs.ownShip(ctx, i);
        GameWorld w = newGame();
        set(w, "state", SHOP);
        set(w, "shopPeakHpMax", 100f);
        select(w, 6);
        assertEquals("full stays full", 260f, get(w, "hp"));
        set(w, "hp", 130f);
        long price = (long) call(w, "repairPrice");
        assertEquals(2600, price);
        select(w, 0);
        assertEquals(50f, get(w, "hp"));
        assertEquals("same price in smaller ship", price, call(w, "repairPrice"));
        select(w, 6);
        assertEquals(130f, get(w, "hp"));
    }

    @Test public void continuingInAnotherShipKeepsRatio() throws Exception {
        for (int i = 0; i < Ships.HP.length; i++) Prefs.ownShip(ctx, i);
        GameWorld w = newGame();
        set(w, "hp", 50f);
        w.onActivityPause();
        Prefs.setSelectedShip(ctx, 6);
        assertEquals(130f, get(open(Prefs.loadGame(ctx), false), "hp"));
    }

    @Test public void bulletDamageUsesSoftenedHealthBase() throws Exception {
        assertBulletDamage(0, 10f, 25f);     // 初始战机:与原来一致
        assertBulletDamage(6, 18f, 45f);     // 260 血:按 180 计,原来是 26~65
    }

    private void assertBulletDamage(int ship, float min, float max) throws Exception {
        Prefs.ownShip(ctx, ship);
        Prefs.setSelectedShip(ctx, ship);
        GameWorld w = newGame();
        Object player = get(w, "player");
        float lo = Float.MAX_VALUE, hi = 0;
        for (int i = 0; i < 400; i++) {
            float full = (float) get(w, "hpMax");
            set(w, "hp", full);
            set(player, "invincible", 0f);
            call(w, "addEBullet", get(player, "x"), get(player, "y"), 0f, 0f, 1);
            call(w, "collide");
            float dmg = full - (float) get(w, "hp");
            lo = Math.min(lo, dmg);
            hi = Math.max(hi, dmg);
        }
        assertTrue("min " + lo, lo >= min - 0.01f && lo < min * 1.3f);
        assertTrue("max " + hi, hi <= max + 0.01f && hi > max * 0.9f);
    }

    // ---------------- Boss 残骸 ----------------

    @Test public void onlyALivingBossHurtsOnContact() throws Exception {
        GameWorld w = newGame();
        assertEquals("living boss still costs half", 50f, touchBoss(w, false), 0.001f);
        w = newGame();
        assertEquals("wreck is harmless", 100f, touchBoss(w, true), 0.001f);
    }

    private float touchBoss(GameWorld w, boolean dead) throws Exception {
        call(w, "startWave", 5);
        call(w, "spawnBoss");
        Object boss = get(w, "boss"), player = get(w, "player");
        set(boss, "entering", false);
        set(boss, "x", get(player, "x"));
        set(boss, "y", get(player, "y"));
        set(player, "invincible", 0f);
        if (dead) {
            set(boss, "dying", true);
            set(boss, "deathT", 2.5f);
            set(boss, "hp", 0f);
        }
        call(w, "collide");
        return (float) get(w, "hp");
    }

    // ---------------- 工具 ----------------

    private void die(GameWorld w) throws Exception {
        set(get(w, "player"), "invincible", 0f);
        call(w, "playerHit", 999999f);
        for (int i = 0; i < 40 && (int) get(w, "state") == PLAYING; i++) w.advance(0.05f);
    }

    private void select(GameWorld w, int ship) {
        Prefs.setSelectedShip(ctx, ship);
        w.onActivityResume();
    }

    private static Field field(Object o, String name) throws Exception {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static Object get(Object o, String name) throws Exception { return field(o, name).get(o); }
    private static void set(Object o, String name, Object v) throws Exception { field(o, name).set(o, v); }

    private static Object call(Object o, String name, Object... args) throws Exception {
        for (Method m : o.getClass().getDeclaredMethods()) {
            if (m.getName().equals(name) && m.getParameterTypes().length == args.length) {
                m.setAccessible(true);
                return m.invoke(o, args);
            }
        }
        throw new NoSuchMethodException(name);
    }

    private static final class FakeContext extends ContextWrapper {
        final FakePrefs prefs = new FakePrefs();
        FakeContext() { super(null); }
        @Override public Context getApplicationContext() { return this; }
        @Override public String getPackageName() { return "com.planeshooter.game"; }
        @Override public SharedPreferences getSharedPreferences(String name, int mode) { return prefs; }
    }

    private static final class FakePrefs implements SharedPreferences, SharedPreferences.Editor {
        private final Map<String, Object> map = new HashMap<>();
        @SuppressWarnings("unchecked") private <T> T read(String k, T def) {
            return map.containsKey(k) ? (T) map.get(k) : def;
        }
        private Editor write(String k, Object v) { map.put(k, v); return this; }
        @Override public Map<String, ?> getAll() { return map; }
        @Override public String getString(String k, String d) { return read(k, d); }
        @Override public Set<String> getStringSet(String k, Set<String> d) { return read(k, d); }
        @Override public int getInt(String k, int d) { return read(k, d); }
        @Override public long getLong(String k, long d) { return read(k, d); }
        @Override public float getFloat(String k, float d) { return read(k, d); }
        @Override public boolean getBoolean(String k, boolean d) { return read(k, d); }
        @Override public boolean contains(String k) { return map.containsKey(k); }
        @Override public Editor edit() { return this; }
        @Override public Editor putString(String k, String v) { return write(k, v); }
        @Override public Editor putStringSet(String k, Set<String> v) { return write(k, v); }
        @Override public Editor putInt(String k, int v) { return write(k, v); }
        @Override public Editor putLong(String k, long v) { return write(k, v); }
        @Override public Editor putFloat(String k, float v) { return write(k, v); }
        @Override public Editor putBoolean(String k, boolean v) { return write(k, v); }
        @Override public Editor remove(String k) { map.remove(k); return this; }
        @Override public Editor clear() { map.clear(); return this; }
        @Override public boolean commit() { return true; }
        @Override public void apply() { }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { }
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { }
    }
}
