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
    private static final int PLAYING = 0, PAUSED = 1, GAMEOVER = 2, REVIVE = 3, SHOP = 4, CLEAR = 6;
    private static final int DMG = 4, ARMOR = 1;

    private FakeContext ctx;

    @Before public void setUp() throws Exception {
        ctx = new FakeContext();
        silence(ctx);
    }

    /** 跳过 SoundManager.init:它会合成并写出音频文件。 */
    static void silence(Context ctx) throws Exception {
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

    // ---------------- 僚机位 ----------------

    @Test public void shipWithFewerSlotsTakesExtraWingmenBack() throws Exception {
        Prefs.ownShip(ctx, 6);
        Prefs.setSelectedShip(ctx, 6);
        GameWorld w = newGame();
        set(w, "wingStock", 8);
        call(w, "deployWingmen");
        assertEquals(4, ((java.util.List<?>) get(w, "wings")).size());
        select(w, 6);
        call(w, "enterShop", 11);
        select(w, 0);
        java.util.List<?> wings = (java.util.List<?>) get(w, "wings");
        assertEquals(2, wings.size());
        assertNotEquals(get(wings.get(0), "slot"), get(wings.get(1), "slot"));
        assertEquals("stock is kept", 8, get(w, "wingStock"));
        select(w, 6);
        assertEquals(4, ((java.util.List<?>) get(w, "wings")).size());
    }

    // ---------------- 新存档 ----------------

    @Test public void newPlayersStartWithNothingUnlocked() throws Exception {
        GameWorld w = newGame();
        assertEquals(0, get(w, "wingStock"));
        for (int i = 1; i < Ships.NAMES.length; i++) assertFalse(Prefs.isShipOwned(ctx, i));
        for (int i = 1; i < Ships.WING_NAMES.length; i++) assertFalse(Prefs.isWingOwned(ctx, i));
        Prefs.addCoins(ctx, 50);
        Prefs.addCoins(ctx, -20);
        assertEquals(30, Prefs.getCoins(ctx));
        call(w, "doBomb");
        assertEquals(2, get(w, "bombs"));
    }

    // ---------------- 闯关 ----------------

    @Test public void levelsNeverTouchTheEndlessRun() throws Exception {
        GameWorld endless = newGame();
        Prefs.setUpgrade(ctx, DMG, 7);
        call(endless, "startWave", 7);
        set(endless, "score", 4321L);
        endless.onActivityPause();

        GameWorld w = level(0);                                  // 过关
        assertEquals("endless upgrades do not count", 1f, (float) get(w, "pDmgMult"), 0.001f);
        w.onActivityPause();
        w.handleBack();
        win(w);
        w = level(1);                                            // 失败
        set(w, "pendingBank", 50L);
        call(w, "gameOver");
        assertEquals("picked coins are kept", 50, Prefs.getCoins(ctx));
        w = level(2);                                            // 重打、中途退出
        call(w, "restartRun");
        assertEquals(PLAYING, get(w, "state"));
        w.handleBack();
        w.onActivityPause();

        assertTrue(Prefs.getScores(ctx).isEmpty());
        w = open(Prefs.loadGame(ctx), false);
        assertEquals(7, get(w, "wave"));
        assertEquals(4321L, get(w, "score"));
        assertEquals(1.7f, (float) get(w, "pDmgMult"), 0.001f);
    }

    /** 开局:任何模式和难度都是 3 颗炸弹;战前准备只对无尽有效,闯关每关都从 1 级火力开始。 */
    @Test public void everyRunStartsWithThreeBombsAndLevelsIgnorePreparation() throws Exception {
        for (int difficulty = 0; difficulty < 3; difficulty++) {
            ctx = new FakeContext();
            Prefs.setDifficulty(ctx, difficulty);
            GameWorld w = newGame();
            assertEquals(3, get(w, "bombs"));
            assertEquals(1, get(w, "weapon"));
            float hpMax = (float) get(w, "hpMax"), magnet = (float) get(w, "magnetR");
            for (Levels.Level l : Levels.ALL) {
                for (int kind = 0; kind < 6; kind++) Prefs.setUpgrade(ctx, kind, 2);
                w = level(l.index);
                for (int again = 0; again < 2; again++) {
                    assertEquals(l.code() + " bombs", 3, get(w, "bombs"));
                    assertEquals(l.code() + " fire", 1, get(w, "weapon"));
                    assertEquals(l.code() + " fire floor", 1, get(w, "weaponFloor"));
                    assertEquals(l.code() + " armor", hpMax, (float) get(w, "hpMax"), 0.01f);
                    assertEquals(l.code() + " magnet", magnet, (float) get(w, "magnetR"), 0.01f);
                    set(w, "weapon", 5);
                    set(w, "bombs", 0);
                    call(w, "restartRun");               // 重打也回到初始状态
                }
            }
            for (int kind = 0; kind < 6; kind++) Prefs.setUpgrade(ctx, kind, 2);
            w = open(null, false);
            assertEquals("endless adds the bomb upgrade", 5, get(w, "bombs"));
            assertEquals("endless adds the fire upgrade", 3, get(w, "weapon"));
        }
    }

    /** 炸弹对 Boss:闯关每颗约四分之一血,无尽仍是 60%~75%(随波数略减)。 */
    @Test public void campaignBossesResistBombs() throws Exception {
        for (int i = 0; i < 12; i++) {
            GameWorld w;
            if (i < 6) {
                w = level(4 + i % 2);
                call(w, "enterSquad", Levels.ALL[4 + i % 2].squads.length - 1);
            } else {
                w = newGame();
                call(w, "startWave", i % 2 == 0 ? 5 : 10);
            }
            set(w, "toSpawn", 0);
            set(w, "bannerTimer", 0f);
            for (int s = 0; s < 600 && (get(w, "boss") == null || (boolean) get(get(w, "boss"), "entering")); s++) {
                set(get(w, "player"), "invincible", 5f);
                w.advance(1 / 60f);
            }
            Object boss = get(w, "boss");
            float max = (float) get(boss, "maxHp"), before = (float) get(boss, "hp");
            call(w, "doBomb");
            float share = (before - (float) get(boss, "hp")) / max;
            if (i < 6) assertTrue("campaign " + share, share >= 0.219f && share <= 0.281f);
            else assertTrue("endless " + share, share >= 0.53f && share <= 0.75f);
        }
    }

    @Test public void eachStarPaysOnceAndCanBeEarnedInSeparateRuns() throws Exception {
        Prefs.addDiamonds(ctx, 20);
        GameWorld w = level(0);
        die(w);
        call(w, "doRevive");
        set(w, "hp", 49f);
        win(w);
        assertEquals(Levels.STAR_CLEAR, Prefs.getLevelStars(ctx, 0));
        assertEquals(Levels.STAR_DIAMONDS, Prefs.getDiamonds(ctx));

        w = level(0);
        set(w, "hp", 50f);
        win(w);
        assertEquals(7, Prefs.getLevelStars(ctx, 0));
        assertEquals(3 * Levels.STAR_DIAMONDS, Prefs.getDiamonds(ctx));

        w = level(0);
        set(w, "hp", 1f);
        win(w);
        assertEquals("stars are never lost", 7, Prefs.getLevelStars(ctx, 0));
        assertEquals("no second payment", 3 * Levels.STAR_DIAMONDS, Prefs.getDiamonds(ctx));
        assertEquals(3, Levels.starCount(ctx));
    }

    @Test public void levelsOpenOneByOne() throws Exception {
        assertTrue(Levels.open(ctx, 0));
        assertFalse(Levels.open(ctx, 1));
        assertEquals(0, Levels.next(ctx));
        win(level(0));
        assertTrue(Levels.open(ctx, 1));
        assertFalse(Levels.open(ctx, 2));
        assertEquals(1, Levels.next(ctx));
        for (int i = 1; i < Levels.ALL.length; i++) win(level(i));
        assertEquals(-1, Levels.next(ctx));
    }

    /** 每一关都真的能打到结束,必掉道具一个不少,Boss 与关卡表一致。 */
    @Test public void everyLevelRunsToTheEnd() throws Exception {
        for (Levels.Level l : Levels.ALL) {
            GameWorld w = level(l.index);
            boolean boss = false;
            int steps = 0;
            float wait = 0;
            for (; (int) get(w, "state") == PLAYING && steps < 60 * 400; steps++) {
                wait = (float) get(w, "postBossWait");
                set(get(w, "player"), "invincible", 5f);
                java.util.List<?> enemies = (java.util.List<?>) get(w, "enemies");
                Object b = get(w, "boss");
                if (b != null) {
                    boss = true;
                    assertEquals(!l.bigBoss, get(b, "miniBoss"));
                    assertEquals((l.bigBoss ? Ships.BOSS_BIG_LOOK : Ships.BOSS_SMALL_LOOK)[l.bossName], get(b, "variant"));
                    if (!(boolean) get(b, "entering") && !(boolean) get(b, "dying")) call(w, "killEnemy", 0, b);
                } else if (steps % 40 == 0 && !enemies.isEmpty()) {
                    call(w, "killEnemy", 0, enemies.get(0));
                }
                w.advance(1 / 60f);
            }
            assertEquals(l.code() + " finished", CLEAR, get(w, "state"));
            // 还没等到超时就过关,说明场上的掉落已经全部吸完
            assertTrue(l.code() + " collected everything, wait left " + wait, wait > 1);
            assertEquals(l.code() + " boss", l.goal == Levels.BOSS, boss);
            assertEquals(l.code() + " gifts", l.gifts.length(), get(w, "giftsGiven"));
            if (l.goal == Levels.SURVIVE) assertTrue(l.code() + " time", steps / 60 >= l.seconds);
        }
    }

    /** 最后一架敌机倒下时,散在各处的金币、钻石和道具都要吸到手,残弹也不能再打中战机。 */
    @Test public void everythingLeftIsCollectedBeforeVictory() throws Exception {
        for (float height : new float[]{960, 1280, 1700}) {
            for (int corner = 0; corner < 4; corner++) {
                ctx = new FakeContext();
                GameWorld w = new GameWorld(ctx, null, false, 0);
                w.resize(720, (int) height, 0);
                call(w, "enterSquad", Levels.ALL[0].squads.length - 1);
                set(w, "bannerTimer", 0f);
                set(w, "toSpawn", 0);
                set(w, "hp", 20f);
                set(w, "waveW", 0);
                float[] xs = {30, 690, 30, 690, 360}, ys = {-30, -30, height - 5, height - 5, height / 2};
                for (int i = 0; i < 5; i++) {
                    call(w, "dropCoinBurst", xs[i], ys[i], 6, 5);
                    call(w, "dropDiamonds", xs[i], ys[i]);
                    call(w, "addEBullet", xs[i], ys[i], 0f, 0f, 0);
                }
                int[] kinds = {0, 1, 2, 3, 4, 5};
                for (int i = 0; i < kinds.length; i++) call(w, "dropPowerUpKind", xs[i % 5], ys[i % 5], kinds[i]);
                long stones = 0;
                for (Object c : (java.util.List<?>) get(w, "coins")) if ((boolean) get(c, "diamond")) stones += (int) get(c, "value");
                int bombs = (int) get(w, "bombs"), steps = 0;
                float wait = 0;
                long bank = Prefs.getDiamonds(ctx);
                Object p = get(w, "player");
                for (; (int) get(w, "state") == PLAYING && steps < 60 * 10; steps++) {
                    set(p, "invincible", 0f);
                    set(p, "x", corner % 2 == 0 ? 40f : 680f);
                    set(p, "y", corner < 2 ? height * 0.15f : height - 60);
                    wait = (float) get(w, "postBossWait");
                    w.advance(1 / 60f);
                }
                String at = height + " corner " + corner;
                assertEquals(at, CLEAR, get(w, "state"));
                assertTrue(at + " collected everything, wait left " + wait, wait > 1);
                assertTrue(at + " takes " + steps + " frames", steps < 60 * 2);
                assertEquals(at + " coins", 150f * (float) get(w, "coinGainMult"), (float) (long) get(w, "runCoins"), 1f);
                assertEquals(at + " diamonds and stars", bank + stones + 5 * Integer.bitCount((int) get(w, "starsNow")), Prefs.getDiamonds(ctx));
                assertEquals(at + " bomb", bombs + 1, get(w, "bombs"));
                assertEquals(at + " skill", 1, get(w, "skillStock"));
                assertEquals(at + " wingmen", 2, get(w, "wingStock"));
                assertEquals(at + " repaired, not hit", 20f + (float) get(w, "hpMax") * 0.4f, (float) get(w, "hp"), 0.1f);
            }
        }
    }

    /** 过关:奖励立刻入账,战机先飞出屏幕,期间点屏幕不会误触结算按钮;重打时战机回到场内。 */
    @Test public void clearedLevelFliesOffBeforeTheResult() throws Exception {
        for (float height : new float[]{960, 1280, 1700}) {
            ctx = new FakeContext();
            Prefs.ownShip(ctx, 6);
            Prefs.setSelectedShip(ctx, 6);       // 四个僚机位
            GameWorld w = new GameWorld(ctx, null, false, 0);
            w.resize(720, (int) height, 0);
            set(w, "wingStock", 4);
            Object p = get(w, "player");
            set(p, "y", height - 60);            // 最靠下的位置也要来得及飞出去
            for (int i = 0; i < 60; i++) w.advance(1 / 60f);
            assertEquals(4, size(w, "wings"));
            int bank = (int) Prefs.getDiamonds(ctx);
            call(w, "completeLevel");
            assertEquals(bank + 15, (int) Prefs.getDiamonds(ctx));
            float last = height, seconds = 0;
            float[] gap = null;
            while ((float) get(w, "resultT") == 0 && seconds < 5) {
                w.pointerDown(1, 360, height * 0.8f);
                w.pointerDragged(1, 200, height * 0.5f);
                w.pointerUp(1);
                w.advance(1 / 60f);
                seconds += 1 / 60f;
                float y = (float) get(p, "y");
                if (seconds > 0.5f) {            // 僚机与战机同速:加速后间距不变
                    float[] now = new float[4];
                    for (int i = 0; i < 4; i++) now[i] = (float) get(((java.util.List<?>) get(w, "wings")).get(i), "y") - y;
                    if (gap == null) gap = now;
                    assertArrayEquals("formation holds", gap, now, 2f);
                }
                if (seconds > 0.6f && (float) get(w, "resultT") == 0) assertTrue("keeps flying up", y < last);
                last = y;
            }
            assertEquals("length of the scene", 2.2f, seconds, 0.1f);
            assertTrue("ship has left", last < -100);
            for (Object g : (java.util.List<?>) get(w, "wings")) assertTrue("wingman has left", (float) get(g, "y") < -40);
            assertEquals(CLEAR, get(w, "state"));
            w.resize(720, (int) height, 0);
            assertTrue("still away after a resize", (float) get(p, "y") < -100);
            assertEquals("paid once", bank + 15, (int) Prefs.getDiamonds(ctx));
            call(w, "restartRun");
            assertEquals(PLAYING, get(w, "state"));
            assertEquals(height - 220, (float) get(p, "y"), 1f);
        }
    }

    private GameWorld level(int index) {
        GameWorld w = new GameWorld(ctx, null, false, index);
        w.resize(720, 1280, 0);
        return w;
    }

    private void win(GameWorld w) throws Exception {
        call(w, "completeLevel");
        assertEquals(CLEAR, get(w, "state"));
        w.onActivityPause();
    }

    // ---------------- 工具 ----------------

    private void die(GameWorld w) throws Exception {
        set(get(w, "player"), "invincible", 0f);
        call(w, "playerHit", 999999f);
        for (int i = 0; i < 40 && (int) get(w, "state") == PLAYING; i++) w.advance(0.05f);
    }

    private static java.util.List<?> list(GameWorld w, String name) throws Exception { return (java.util.List<?>) get(w, name); }
    private static int size(GameWorld w, String name) throws Exception { return list(w, name).size(); }

    private void select(GameWorld w, int ship) {
        Prefs.setSelectedShip(ctx, ship);
        w.onActivityResume();
    }

    static Field field(Object o, String name) throws Exception {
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

    static Object get(Object o, String name) throws Exception { return field(o, name).get(o); }
    static void set(Object o, String name, Object v) throws Exception { field(o, name).set(o, v); }

    static Object call(Object o, String name, Object... args) throws Exception {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) {
            for (Method m : c.getDeclaredMethods()) {
                if (m.getName().equals(name) && m.getParameterTypes().length == args.length) {
                    m.setAccessible(true);
                    return m.invoke(o, args);
                }
            }
        }
        throw new NoSuchMethodException(name);
    }

    // ---------------- 战机弹幕 ----------------

    private GameWorld withShip(int ship, int fire) throws Exception {
        Prefs.ownShip(ctx, ship);
        Prefs.setSelectedShip(ctx, ship);
        GameWorld w = newGame();
        set(w, "weapon", fire);
        set(w, "toSpawn", 0);
        set(w, "bannerTimer", 99f);
        list(w, "enemies").clear();
        return w;
    }

    /** 放一架打不死、不动、不开火的靶机。 */
    private static Object target(GameWorld w, float x, float y) throws Exception {
        call(w, "spawnEnemy", 1);
        Object e = list(w, "enemies").get(list(w, "enemies").size() - 1);
        for (String f : new String[]{"vy", "swayAmp"}) set(e, f, 0f);
        for (String f : new String[]{"hp", "maxHp"}) set(e, f, 10000f);
        set(e, "fireTimer", 999f);
        set(e, "x", x);
        set(e, "y", y);
        return e;
    }

    private static float lost(Object e) throws Exception { return 10000f - (float) get(e, "hp"); }

    /** 只换发射方式:子弹一律是原来的样子、原来的大小。 */
    @Test public void gunsStillUseTheOriginalBullet() throws Exception {
        float[] size = {1f, 1f, 1.5f, 1f, 1f, 2f, 1.6f};
        for (int ship = 0; ship < 7; ship++) {
            for (int fire = 1; fire <= 5; fire++) {
                GameWorld w = withShip(ship, fire);
                for (int i = 0; i < 6; i++) call(w, "firePlayer");
                for (Object b : list(w, "pBullets")) {
                    assertEquals("ship " + ship, 7 * (float) get(w, "S") * size[ship], (float) get(b, "r"), 0.01f);
                    assertEquals("ship colour", 0, get(b, "tint"));
                }
            }
        }
    }

    /** 换了发射方式,每架战机每秒打出的总伤害和原来一样。 */
    @Test public void newFiringKeepsEachShipsTotalDamage() throws Exception {
        for (int ship = 0; ship < 7; ship++) {
            for (int fire = 1; fire <= 5; fire++) {
                GameWorld w = withShip(ship, fire);
                float time = 0, sum = 0;
                for (int i = 0; i < 24; i++) {
                    call(w, "firePlayer");
                    time += (float) call(w, "gunInterval");
                }
                for (Object b : list(w, "pBullets")) sum += (float) get(b, "dmg");
                float[] old = {new float[]{1, 3, 5, 5, 7}[fire - 1], fire + 2, (1 + (fire + 1) / 2) * 2, fire + 3, fire + 3,
                        (fire + (fire >= 3 ? 3 : 1)) * 2, (fire + 2) * 2};
                assertEquals("ship " + ship + " fire " + fire, old[ship] / (float) call(w, "fireInterval"), sum / time, 0.5f);
            }
        }
    }

    /** 雷霆连打三排再停一下。 */
    @Test public void thunderFiresBurstsOfThree() throws Exception {
        GameWorld w = withShip(2, 1);
        for (int i = 0; i < 9; i++) {
            call(w, "firePlayer");
            float gap = (float) call(w, "gunInterval") / (float) call(w, "fireInterval");
            assertEquals(i % 3 == 2 ? 2.2f : 0.4f, gap, 0.01f);
        }
    }

    /** 湮灭者的弹排越飞越宽,而且贯穿:前后两架都打得到。 */
    @Test public void annihilatorRowSpreadsAndPierces() throws Exception {
        GameWorld w = withShip(5, 5);
        Object near = target(w, 375, 600), far = target(w, 375, 200);
        call(w, "firePlayer");
        set(get(w, "player"), "fireTimer", 99f);
        float start = width(w);
        for (int i = 0; i < 30; i++) w.advance(1 / 60f);
        assertTrue(width(w) > start * 1.3f);
        for (int i = 0; i < 60; i++) w.advance(1 / 60f);
        assertTrue(lost(near) > 0);
        assertTrue(lost(far) > 0);
    }

    private static float width(GameWorld w) throws Exception {
        float min = 1e9f, max = -1e9f;
        for (Object b : list(w, "pBullets")) {
            min = Math.min(min, (float) get(b, "x"));
            max = Math.max(max, (float) get(b, "x"));
        }
        return max - min;
    }

    // ---------------- 无尽后期掉落 ----------------

    private int[] itemsFrom(GameWorld w, int wave, int rolls) throws Exception {
        int[] n = new int[6];
        for (int i = 0; i < rolls; i++) {
            set(w, "wave", wave);
            set(w, "waveW", 0);
            call(w, "dropPowerUp", 100f, 100f);
            for (Object p : list(w, "powerUps")) n[(int) get(p, "kind")]++;
            list(w, "powerUps").clear();
        }
        return n;
    }

    @Test public void lateEndlessItemsAreRarerButLevelsAreNot() throws Exception {
        int rolls = 6000, P = 0, H = 2, W = 3;
        GameWorld w = newGame();
        ((java.util.Random) get(w, "rnd")).setSeed(20270102);      // 固定种子:否则几百次里会碰巧超出误差一次
        int[] early = itemsFrom(w, 15, rolls), late = itemsFrom(w, 50, rolls);
        assertEquals("nothing is lost early", rolls, early[P] + early[H] + early[W]);
        assertEquals(0.40f, late[P] / (float) early[P], 0.06f);
        assertEquals(0.40f, late[H] / (float) early[H], 0.06f);
        assertEquals(0.70f, late[W] / (float) early[W], 0.06f);
        int[] campaign = itemsFrom(level(0), 50, 500);
        assertEquals(500, campaign[P] + campaign[H] + campaign[W]);
    }

    /** 炸弹冷却 15 秒;冷却没好之前按了也不消耗。 */
    @Test public void bombNeedsFifteenSecondsToRecharge() throws Exception {
        for (GameWorld w : new GameWorld[]{newGame(), level(0)}) {
            call(w, "doBomb");
            assertEquals(2, get(w, "bombs"));
            float waited = 0;
            while ((int) get(w, "bombs") == 2 && waited < 30) {
                set(get(w, "player"), "invincible", 1f);
                ((java.util.List<?>) get(w, "powerUps")).clear();
                w.advance(1 / 60f);
                waited += 1 / 60f;
                call(w, "doBomb");
            }
            assertEquals(1, get(w, "bombs"));
            assertEquals(15f, waited, 0.1f);
        }
    }

    /** 无尽的保底炸弹:前期每 4~7 波一颗,后期间隔拉长。 */
    @Test public void endlessBombsComeEveryFourToSevenWaves() throws Exception {
        for (int late = 0; late < 2; late++) {
            GameWorld w = newGame();
            set(w, "wave", late == 0 ? 1 : 40);
            set(w, "waveBombCounter", 1);
            int gap = 0, seen = 0;
            for (int i = 0; i < 2000; i++) {
                call(w, "tickGuaranteedDrops");
                gap++;
                if (!(boolean) get(w, "bombDue")) continue;
                if (seen++ > 0) assertTrue("gap " + gap, late == 0 ? gap >= 4 && gap <= 7 : gap >= 6 && gap <= 10);
                set(w, "bombDue", false);
                gap = 0;
            }
            assertTrue(seen > 150);
        }
    }

    /** 停火时(Boss 进场、变身、爆炸)护盾不走时间,恢复开火后才继续倒数。 */
    @Test public void shieldTimeStopsWhileGunsAreSilent() throws Exception {
        GameWorld w = newGame();
        call(w, "startWave", 10);
        set(w, "toSpawn", 0);
        set(w, "bannerTimer", 0f);
        call(w, "applyPowerUp", GameWorld.PU_SHIELD);
        call(w, "spawnBoss");
        Object b = get(w, "boss");
        int silent = 0;
        for (; (boolean) get(b, "entering") && silent < 900; silent++) {
            assertEquals("entering", 6f, (float) get(w, "shieldT"), 0.001f);
            w.advance(1 / 60f);
        }
        assertTrue("entrance lasts a while", silent > 60 && silent < 900);
        for (int i = 0; i < 60; i++) w.advance(1 / 60f);
        assertEquals("runs again", 5f, (float) get(w, "shieldT"), 0.05f);

        set(b, "hp", (float) get(b, "maxHp") * 0.45f);
        w.advance(1 / 60f);
        assertTrue((boolean) get(b, "morphing"));
        call(w, "applyPowerUp", GameWorld.PU_SHIELD);       // 二阶段掉的 D,变身时就捡到
        for (silent = 0; (boolean) get(b, "morphing") && silent < 900; silent++) {
            assertEquals("morphing", 6f, (float) get(w, "shieldT"), 0.001f);
            w.advance(1 / 60f);
        }
        assertTrue(silent > 60 && silent < 900);

        call(w, "applyPowerUp", GameWorld.PU_SHIELD);
        call(w, "killEnemy", ((java.util.List<?>) get(w, "enemies")).indexOf(b), b);
        assertTrue((boolean) get(b, "dying"));
        for (int i = 0; i < 60; i++) w.advance(1 / 60f);
        assertEquals("exploding", 6f, (float) get(w, "shieldT"), 0.001f);
    }

    /** 无尽的 Boss 一个比一个厚,而且涨得比普通敌机快;头两个和闯关的不变。 */
    @Test public void endlessBossesGetThickerWithEveryWave() throws Exception {
        float[] last = new float[2];
        for (int wave = 5; wave <= 200; wave += 5) {
            GameWorld w = newGame();
            call(w, "startWave", wave);
            call(w, "spawnBoss");
            int big = wave % 10 == 0 ? 1 : 0;
            float hp = (float) get(get(w, "boss"), "maxHp");
            float before = (big == 1 ? 360 + wave * 30 : 210 + wave * 16) * (1 + (wave - 1) * 0.03f);
            assertEquals("wave " + wave, before * (1 + 0.02f * Math.max(0, wave - 10)), hp, hp * 0.001f);
            assertTrue("wave " + wave, hp > last[big] * 1.03f);
            last[big] = hp;
        }
        for (Levels.Level l : Levels.ALL) {
            if (l.bossName < 0) continue;
            GameWorld w = level(l.index);
            set(w, "wave", 30);
            call(w, "spawnBoss");
            assertEquals((l.bigBoss ? 1260 : 690) * 1.87f * l.bossHp, (float) get(get(w, "boss"), "maxHp"), 1f);
        }
    }

    /** 无尽:Boss 死后不掉任何东西,停一小会儿就进下一波或补给站。 */
    @Test public void endlessBossesDropNothingWhenTheyDie() throws Exception {
        for (int wave = 5; wave <= 100; wave += 5) {
            GameWorld w = newGame();
            call(w, "startWave", wave);
            set(w, "toSpawn", 0);
            set(w, "bannerTimer", 0f);
            call(w, "spawnBoss");
            Object b = get(w, "boss");
            set(b, "entering", false);
            long score = (long) get(w, "score");
            long diamonds = Prefs.getDiamonds(ctx);
            call(w, "killEnemy", 0, b);
            float dead = -1;
            for (int i = 0; i < 600 && (int) get(w, "wave") == wave && (int) get(w, "state") == PLAYING; i++) {
                w.advance(1 / 60f);
                if (get(w, "boss") == null && dead < 0) dead = 0;
                else if (dead >= 0) dead += 1 / 60f;
                assertEquals("wave " + wave, 0, size(w, "powerUps") + size(w, "coins"));
            }
            assertTrue("score counts", (long) get(w, "score") > score);
            assertEquals(diamonds, Prefs.getDiamonds(ctx));
            assertTrue("wave " + wave + " moved on after " + dead, dead > 0.9f && dead < 1.2f);
        }
    }

    /** 闯关的 Boss 也一样:死后什么都不掉;只有大 Boss 进二阶段时掉一个 D 和一个 P。 */
    @Test public void campaignBossesDropNothingWhenTheyDie() throws Exception {
        for (Levels.Level l : Levels.ALL) {
            if (l.goal != Levels.BOSS) continue;
            GameWorld w = level(l.index);
            set(w, "giftsGiven", l.gifts.length());       // 关卡安排的必掉道具不算 Boss 的
            set(w, "squad", l.squads.length - 1);
            set(w, "toSpawn", 0);
            set(w, "bannerTimer", 0f);
            set(get(w, "player"), "invincible", 99f);
            call(w, "spawnBoss");
            Object b = get(w, "boss");
            set(b, "entering", false);
            set(b, "y", 300f);
            set(b, "hp", (float) get(b, "maxHp") * 0.45f);
            w.advance(1 / 60f);
            assertEquals(l.code() + " at half health", l.bigBoss ? 2 : 0, size(w, "powerUps"));
            list(w, "powerUps").clear();
            long score = (long) get(w, "score");
            call(w, "killEnemy", 0, b);
            for (int i = 0; i < 600 && (int) get(w, "state") == PLAYING; i++) {
                w.advance(1 / 60f);
                assertEquals(l.code(), 0, size(w, "powerUps") + size(w, "coins"));
            }
            assertNull(l.code(), get(w, "boss"));
            assertTrue("score counts", (long) get(w, "score") > score);
            assertTrue(l.code() + " cleared", Levels.done(ctx, l.index));
        }
    }

    // ---------------- 光束僚机 ----------------

    private GameWorld withBeams(int fire) throws Exception {
        Prefs.ownWing(ctx, 3);
        Prefs.setSelectedWing(ctx, 3);
        GameWorld w = newGame();
        set(w, "weapon", fire);
        set(w, "wingStock", 2);
        set(w, "toSpawn", 5);
        set(w, "spawnTimer", 1e9f);
        return w;
    }

    /** 一分钟内光束僚机照射多少次;每次 0.8 秒,最长正好占屏幕的 60%,照完会收掉,不是一直亮着。 */
    private int beamsPerMinute(int fire) throws Exception {
        GameWorld w = withBeams(fire);
        int shots = 0, lit = 0;
        float longest = 0;
        boolean on = false;
        for (int i = 0; i < 3600; i++) {
            set(w, "weapon", fire);
            set(w, "wingStock", 2);
            set(get(w, "player"), "invincible", 99f);
            list(w, "powerUps").clear();
            w.advance(1 / 60f);
            boolean now = false;
            for (Object wing : list(w, "wings")) {
                if ((float) get(wing, "beamT") <= 0) continue;
                now = true;
                longest = Math.max(longest, (float) get(wing, "beamLen"));
            }
            if (now && !on) shots++;
            if (now) lit++;
            on = now;
        }
        assertEquals((int) get(w, "H") * 0.6f, longest, 1f);
        assertEquals("seconds per beam", 0.8f, lit / 60f / shots, 0.05f);
        return shots;
    }

    @Test public void beamWingmenFireFasterWithEveryFireLevel() throws Exception {
        int last = 0;
        for (int fire = 1; fire <= 5; fire++) {
            int n = beamsPerMinute(fire);
            assertTrue("level " + fire + ": " + n + " after " + last, n > last);
            last = n;
        }
    }

    /** 暴走时光束一直照着、反复造成伤害;暴走结束很快收掉,再按平时的节拍发射。 */
    @Test public void beamNeverStopsDuringOverdrive() throws Exception {
        GameWorld w = withBeams(5);
        for (int i = 0; i < 30; i++) w.advance(1 / 60f);
        list(w, "pBullets").clear();
        Object wing = list(w, "wings").get(0);
        float s = (float) get(w, "S");
        Object e = target(w, (float) get(wing, "x"), (float) get(wing, "y") - 400 * s);
        set(w, "overdriveT", 6f);
        int lit = 0, dark = 0;
        while ((float) get(w, "overdriveT") > 0) {
            set(get(w, "player"), "fireTimer", 9f);
            set(get(w, "player"), "missileTimer", 9f);
            w.advance(1 / 60f);
            assertTrue("frame " + lit, (float) get(wing, "beamT") > 0);
            if (++lit > 20) assertEquals("reaches the top of the screen", (float) get(wing, "y") - 16 * s, (float) get(wing, "beamLen"), 0.1f);
        }
        assertEquals(360, lit, 2);
        assertEquals("one hit of 10 every 0.35 s", 180f, lost(e), 10.1f);
        while ((float) get(wing, "beamT") > 0 && lit < 999) {
            w.advance(1 / 60f);
            lit++;
        }
        assertTrue("goes out quickly: " + lit, lit < 360 + 20);
        while ((float) get(wing, "beamT") <= 0 && dark < 999) {
            w.advance(1 / 60f);
            dark++;
        }
        assertEquals("then the normal pause", 2.4f - 0.2f, dark / 60f, 0.1f);
        for (int i = 0; i < 20; i++) w.advance(1 / 60f);
        assertEquals("and the normal length", (int) get(w, "H") * 0.6f, (float) get(wing, "beamLen"), 0.1f);

        set(w, "overdriveT", 6f);
        call(w, "spawnBoss");                   // Boss 进场时停火,光束也要停
        w.advance(1 / 60f);
        assertEquals(0f, (float) get(wing, "beamT"), 0f);
    }

    /** 光束连着僚机:僚机移动时光束跟着走;每次照射对同一架只伤一次,并抵消碰到的敌弹。 */
    @Test public void beamStaysOnTheWingmanPiercesOnceAndStopsBullets() throws Exception {
        GameWorld w = withBeams(1);
        for (int i = 0; i < 30; i++) w.advance(1 / 60f);
        Object wing = list(w, "wings").get(0);
        float x = (float) get(wing, "x"), y = (float) get(wing, "y"), s = (float) get(w, "S");
        list(w, "pBullets").clear();
        Object near = target(w, x, y - 400 * s), far = target(w, x, y - 700 * s), aside = target(w, x - 90 * s, y - 400 * s);
        call(w, "addEBullet", x, y - 250 * s, 0f, 0f, 1);
        call(w, "addEBullet", x - 200 * s, y - 250 * s, 0f, 0f, 1);
        set(w, "beamTimer", 0.01f);
        for (int i = 0; i < 15; i++) {
            set(get(w, "player"), "fireTimer", 9f);
            w.advance(1 / 60f);
        }
        assertEquals(5f, lost(near), 0.01f);
        assertEquals(5f, lost(far), 0.01f);
        assertEquals("not reached yet", 0f, lost(aside), 0.01f);
        assertEquals(1, size(w, "eBullets"));
        assertTrue((float) get(wing, "beamT") > 0);
        set(wing, "x", x - 90 * s);              // 照射途中僚机移过去,光束跟着扫到旁边那架
        set(get(w, "player"), "x", (float) get(get(w, "player"), "x") - 90 * s);
        for (int i = 0; i < 3; i++) {
            set(get(w, "player"), "fireTimer", 9f);
            w.advance(1 / 60f);
        }
        assertEquals(5f, lost(aside), 0.01f);
        assertEquals("still only once", 5f, lost(near), 0.01f);
    }

    /** 只有一架指定的僚机在场,主机不开火。 */
    private GameWorld withWing(int type, boolean overdrive) throws Exception {
        Prefs.ownWing(ctx, type);
        Prefs.setSelectedWing(ctx, type);
        GameWorld w = newGame();
        set(w, "wingStock", 1);
        set(w, "toSpawn", 5);
        set(w, "spawnTimer", 1e9f);
        for (int i = 0; i < 60; i++) quietStep(w, false);
        list(w, "pBullets").clear();
        list(w, "missiles").clear();
        set(w, "overdriveT", overdrive ? 9f : 0f);
        return w;
    }

    private void quietStep(GameWorld w, boolean hold) throws Exception {
        set(get(w, "player"), "fireTimer", 9f);
        set(get(w, "player"), "missileTimer", 9f);
        if (hold) set(w, "overdriveT", 9f);
        w.advance(1 / 60f);
    }

    /** 电弧僚机暴走:放电快一倍,而且打得到更远的敌机。 */
    @Test public void arcWingReachesFurtherAndFasterInOverdrive() throws Exception {
        for (int far = 0; far < 2; far++) {
            float[] hurt = new float[2];
            for (int od = 0; od < 2; od++) {
                GameWorld w = withWing(4, od == 1);
                Object wing = list(w, "wings").get(0);
                Object e = target(w, (float) get(wing, "x"), (float) get(wing, "y") - (far == 1 ? 780 : 400) * (float) get(w, "S"));
                for (int i = 0; i < 540; i++) quietStep(w, od == 1);
                hurt[od] = lost(e);
            }
            if (far == 1) assertEquals("out of reach", 0f, hurt[0], 0.01f);
            else assertEquals("10 shots of 4", 40f, hurt[0], 4.1f);
            assertEquals("20 shots of 8", 160f, hurt[1], 8.1f);
        }
    }

    /** 导弹僚机暴走:一次两枚,分别追两个目标;平时一次一枚。 */
    @Test public void missileWingFiresPairsInOverdrive() throws Exception {
        for (int od = 0; od < 2; od++) {
            GameWorld w = withWing(2, od == 1);
            Object wing = list(w, "wings").get(0);
            float x = (float) get(wing, "x"), y = (float) get(wing, "y"), s = (float) get(w, "S");
            target(w, x, y - 600 * s);
            target(w, x + 200 * s, y - 700 * s);
            for (int i = 0; i < 90 && size(w, "missiles") == 0; i++) quietStep(w, od == 1);
            java.util.List<?> m = list(w, "missiles");
            assertEquals(od + 1, m.size());
            if (od == 1) assertNotSame(get(m.get(0), "target"), get(m.get(1), "target"));
        }
    }

    /** 机库从便宜到贵排列,光束最贵;越贵血越厚(机库里就是这么写的)。 */
    @Test public void beamWingIsTheMostExpensiveAndToughest() {
        int[] order = Ships.WING_ORDER;
        assertEquals(Ships.WING_PRICES.length, order.length);
        for (int k = 1; k < order.length; k++) {
            int a = order[k - 1], b = order[k];
            assertTrue(Ships.WING_DIAMOND[b] || !Ships.WING_DIAMOND[a]);
            if (Ships.WING_DIAMOND[a] == Ships.WING_DIAMOND[b]) assertTrue(Ships.WING_PRICES[b] > Ships.WING_PRICES[a]);
            assertTrue(Ships.WING_HP[b] > Ships.WING_HP[a]);
        }
        assertEquals(3, order[order.length - 1]);
    }

    /** 直接召出指定外形的 Boss 并跳过进场;rage = 二阶段。 */
    private Object bossOf(GameWorld w, int shape, boolean rage) throws Exception {
        call(w, "startWave", 20);
        set(w, "toSpawn", 0);
        call(w, "spawnBoss");
        Object b = get(w, "boss");
        set(b, "variant", shape);
        for (int i = 0; i < 600 && (boolean) get(b, "entering"); i++) w.advance(1 / 60f);
        assertFalse((boolean) get(b, "entering"));
        set(b, "miniBoss", !rage);
        set(b, "enraged", rage);
        return b;
    }

    /** 20 个名号各有一种形象,互不重复;招式都从专属弹幕打起,没有两种搭配相同。 */
    @Test public void everyBossHasItsOwnLookAndMoves() throws Exception {
        java.util.Set<Integer> looks = new java.util.HashSet<>();
        for (int look : Ships.BOSS_SMALL_LOOK) looks.add(look);
        for (int look : Ships.BOSS_BIG_LOOK) looks.add(look);
        assertEquals(20, looks.size());
        assertEquals(20, BossArt.COUNT);
        for (int look : looks) assertTrue(look >= 0 && look < BossArt.COUNT);
        assertEquals(Ships.BOSS_SMALL.length, Ships.BOSS_SMALL_LOOK.length);
        assertEquals(Ships.BOSS_BIG.length, Ships.BOSS_BIG_LOOK.length);

        GameWorld game = newGame();
        int[][] moves = (int[][]) get(game, "BOSS_PATTERNS");
        int[] rage = (int[]) get(game, "BOSS_RAGE");
        assertEquals(BossArt.COUNT, moves.length);
        assertEquals(BossArt.COUNT, rage.length);
        java.util.Set<String> sets = new java.util.HashSet<>();
        for (int a = 0; a < moves.length; a++) {
            assertTrue("look " + a + " opens with a special move", moves[a][0] >= 7);
            for (int m : moves[a]) assertNotEquals(rage[a], m);
            int[] sorted = moves[a].clone();
            java.util.Arrays.sort(sorted);
            assertTrue("look " + a, sets.add(java.util.Arrays.toString(sorted)));
        }
    }

    /** 敌机外形:每种都有,机头朝着飞行方向;朝向只管画面,不影响飞行。 */
    @Test public void enemyPlanesPointWhereTheyFly() throws Exception {
        EnemyArt art = new EnemyArt();
        for (int type : new int[]{GameWorld.E_SMALL, GameWorld.E_MED, GameWorld.E_LARGE, GameWorld.E_SWOOP,
                GameWorld.E_DIVER, GameWorld.E_SHIELD, GameWorld.E_MINER}) assertTrue("type " + type, art.has(type));

        GameWorld w = newGame();
        call(w, "spawnSquadron");
        GameWorld.Enemy e = (GameWorld.Enemy) ((java.util.List<?>) get(w, "enemies")).get(0);
        for (int i = 0; i < 180; i++) {
            float x = e.x, y = e.y;
            e.update(1 / 60f);
            if (e.t <= 1 / 60f) continue;
            float want = (float) Math.toDegrees(Math.atan2(e.y - y, e.x - x)) - 90;
            float off = (e.heading() - want) % 360;
            if (off > 180) off -= 360; else if (off < -180) off += 360;
            assertEquals("frame " + i, 0, off, 4f);
        }

        ((java.util.List<?>) get(w, "enemies")).clear();
        call(w, "spawnDiver");
        e = (GameWorld.Enemy) ((java.util.List<?>) get(w, "enemies")).get(0);
        assertEquals(0, e.heading(), .01f);
        for (int i = 0; i < 600 && e.mode != 2; i++) e.update(1 / 60f);
        assertEquals(2, e.mode);
        float want = (float) Math.toDegrees(Math.atan2(e.dashVy, e.dashVx)) - 90;
        assertEquals(want, e.heading(), .01f);
    }

    /** 编队打完就飞走:哪怕放走一大半敌机,必掉道具照样全部拿到。 */
    @Test public void giftsComeEvenWhenMostEnemiesEscape() throws Exception {
        for (Levels.Level l : Levels.ALL) {
            GameWorld w = level(l.index);
            int seen = 0, killed = 0;
            for (int i = 0; i < 60 * 300 && (int) get(w, "state") == PLAYING && get(w, "boss") == null; i++) {
                set(get(w, "player"), "invincible", 5f);
                set(get(w, "player"), "fireTimer", 9f);
                set(w, "wingStock", 0);
                list(w, "wings").clear();
                for (int k = list(w, "enemies").size() - 1; k >= 0; k--) {
                    Object e = list(w, "enemies").get(k);
                    if ((float) get(e, "hitFlash") == -7f || (float) get(e, "t") < 1f) continue;
                    set(e, "hitFlash", -7f);           // 每架只判断一次:四架里打下一架
                    if (seen++ % 4 == 0) {
                        killed++;
                        call(w, "killEnemy", k, e);
                    }
                }
                w.advance(1 / 60f);
            }
            assertTrue(l.code() + " killed " + killed + " of " + seen, killed < seen / 2);
            assertEquals(l.code() + " gifts", l.gifts.length(), get(w, "giftsGiven"));
        }
    }

    /** 第二章每一关都有俯冲编队,第一章没有;敌机总数与关卡表一致。 */
    @Test public void chapterTwoBringsDiveSquadrons() throws Exception {
        assertEquals(Levels.CHAPTER_NAMES.length * Levels.PER_CHAPTER, Levels.ALL.length);
        assertEquals(Levels.CHAPTER_NAMES.length, Levels.CHAPTER_ENDS.length);
        for (Levels.Level l : Levels.ALL) {
            assertEquals(l.index, java.util.Arrays.asList(Levels.ALL).indexOf(l));
            if (l.chapter() > 1) continue;
            int swoop = 0, all = 0;
            for (int run = 0; run < 20; run++) {
                GameWorld w = level(l.index);
                int left = l.goal == Levels.SURVIVE ? 200 : l.squads[0];
                set(w, "toSpawn", left);
                while ((int) get(w, "toSpawn") > 0) call(w, "spawnSomething");
                assertEquals(0, (int) get(w, "toSpawn"));
                assertEquals(l.code(), left, size(w, "enemies"));
                for (Object e : list(w, "enemies")) if ((int) get(e, "type") == 4) swoop++;
                all += left;
            }
            if (l.chapter() == 0) assertEquals(l.code(), 0, swoop);
            else assertTrue(l.code() + " " + swoop + "/" + all, swoop > all / 5 && swoop < all * 9 / 10);
        }
    }

    @Test public void chaptersCountTheirOwnStarsAndOpenAtTheNextLevel() {
        assertEquals(0, Levels.firstOf(ctx, 0));
        assertEquals(6, Levels.firstOf(ctx, 1));
        for (int i = 0; i < 6; i++) Prefs.addLevelStars(ctx, i, Levels.STAR_CLEAR);
        Prefs.addLevelStars(ctx, 6, 7);
        assertEquals(6, Levels.starCount(ctx, 0));
        assertEquals(3, Levels.starCount(ctx, 1));
        assertEquals(9, Levels.starCount(ctx));
        assertEquals(0, Levels.firstOf(ctx, 0));
        assertEquals(7, Levels.firstOf(ctx, 1));
        assertEquals(7, Levels.next(ctx));
    }

    /** 闯关里没有两关的 Boss 长得一样。 */
    @Test public void campaignBossesNeverShareALook() {
        java.util.Set<Integer> looks = new java.util.HashSet<>();
        for (Levels.Level l : Levels.ALL) {
            if (l.goal == Levels.BOSS) assertTrue(l.code(), looks.add((l.bigBoss ? Ships.BOSS_BIG_LOOK : Ships.BOSS_SMALL_LOOK)[l.bossName]));
        }
        assertTrue(looks.size() >= 2);
    }

    /** 每种 Boss 两个阶段各打 20 秒:一直有弹幕,数量不失控。 */
    @Test public void everyBossKeepsFiringInBothPhases() throws Exception {
        for (int k = 0; k < BossArt.COUNT * 2; k++) {
            GameWorld w = newGame();
            Object b = bossOf(w, k / 2, k % 2 == 1);
            set(b, "ultTimer", 99f);
            int quiet = 0;
            for (int i = 0; i < 1200; i++) {
                set(b, "hp", (float) get(b, "maxHp") * (k % 2 == 1 ? 0.45f : 1f));
                set(w, "hp", (float) get(w, "hpMax"));
                w.advance(1 / 60f);
                int n = size(w, "eBullets");
                quiet = n == 0 ? quiet + 1 : 0;
                assertTrue("shape " + k / 2 + " quiet too long", quiet < 120);
                assertTrue("shape " + k / 2 + " bullets " + n, n < 260);
            }
        }
    }

    /** 无尽前 100 波的 20 个 Boss 形象全不相同,顺序每局不同;头两个总是好躲的;100 波以后才重复。 */
    @Test public void endlessShowsAllTwentyBossesBeforeRepeating() throws Exception {
        java.util.Set<String> orders = new java.util.HashSet<>();
        for (int run = 0; run < 40; run++) {
            GameWorld w = newGame();
            boolean[] gentle = (boolean[]) get(w, "GENTLE_BOSS");
            java.util.List<Integer> seen = new java.util.ArrayList<>();
            for (int wave = 5; wave <= 200; wave += 5) {
                set(w, "wave", wave);
                call(w, "spawnBoss");
                int look = (int) get(get(w, "boss"), "variant");
                if (wave <= 10) assertTrue("look " + look + " too hard for wave " + wave, gentle[look]);
                if (wave <= 100) assertFalse("wave " + wave + " repeats " + look, seen.contains(look));
                else assertEquals(seen.get(wave / 5 - 21), (Integer) look);
                seen.add(look);
                list(w, "enemies").clear();
            }
            orders.add(seen.toString());
        }
        assertTrue(orders.size() > 30);
    }

    /** 飞碟的旋环和战舰的齐射:到战机高度时,屏幕内始终有一个够宽的缺口。 */
    @Test public void gapPatternsAlwaysLeaveAWayThrough() throws Exception {
        for (int shape : new int[]{4, 6}) {
            for (int phase = 0; phase < 2; phase++) {
                GameWorld w = newGame();
                Object b = bossOf(w, shape, phase == 1);
                int pattern = ((int[][]) get(w, "BOSS_PATTERNS"))[shape][0];
                float width = (int) get(w, "W"), line = (int) get(w, "H") * 0.8f;
                for (int shot = 0; shot < 60; shot++) {
                    set(b, "x", width * (0.22f + 0.56f * shot / 59f));
                    list(w, "eBullets").clear();
                    call(b, "signature", pattern, 300f);
                    java.util.List<Float> cross = new java.util.ArrayList<>();
                    cross.add(0f);
                    cross.add(width);
                    for (Object s : list(w, "eBullets")) {
                        for (int i = 0; i < 900 && (float) get(s, "y") < line; i++) {
                            if ((int) get(s, "move") != 0) call(w, "steer", s, 1 / 60f);
                            set(s, "x", (float) get(s, "x") + (float) get(s, "vx") / 60f);
                            set(s, "y", (float) get(s, "y") + (float) get(s, "vy") / 60f);
                            if ((float) get(s, "y") < -2000) break;
                        }
                        float x = (float) get(s, "x");
                        if ((float) get(s, "y") >= line && x > 0 && x < width) cross.add(x);
                    }
                    java.util.Collections.sort(cross);
                    float gap = 0;
                    for (int i = 1; i < cross.size(); i++) gap = Math.max(gap, cross.get(i) - cross.get(i - 1));
                    assertTrue("shape " + shape + " gap " + gap / width, gap > width * 0.22f);
                }
            }
        }
    }

    static class FakeContext extends ContextWrapper {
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
