package com.planeshooter.game;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Random;

/**
 * 战斗世界:由 libGDX 调用更新、绘制和输入,不再持有 SurfaceView 或独立线程。
 * Canvas 绘制暂由 CanvasFrameRenderer 兼容,玩法与存档沿用原实现。
 * 玩法:弹幕射击 + 连击倍率 + 金币磁吸 + 跟踪导弹 + 敌机编队/俯冲
 *      + Boss 半血狂暴二阶段 + 强化系统加成。
 * 视觉:多层视差星云行星背景、机体倾斜、炮口火光、弹道光尾、
 *      多段爆炸(闪光/冲击环/碎片/烟雾)、屏幕震动。
 */
public class GameWorld {

    // ---- 游戏状态 ----
    private static final int ST_PLAYING = 0;
    private static final int ST_PAUSED = 1;
    private static final int ST_GAMEOVER = 2;
    private static final int ST_REVIVE = 3;
    private static final int ST_SHOP = 4;      // 友方补给站
    private static final int ST_DYING = 5;     // 战机被击落爆炸动画(1 秒)

    // ---- 复活(消耗钻石,递增)----
    private static final int REVIVE_MAX = 4;
    private static final long[] REVIVE_COSTS = {20, 40, 80, 160};

    // ---- 敌机类型 ----
    private static final int E_SMALL = 0;
    private static final int E_MED = 1;
    private static final int E_LARGE = 2;
    private static final int E_BOSS = 3;
    private static final int E_SWOOP = 4;   // 编队俯冲机
    private static final int E_DIVER = 5;   // 神风冲撞机
    private static final int E_SHIELD = 6;  // 护盾机(先破盾再伤身)
    private static final int E_MINER = 7;   // 布雷机(横穿布设漂浮地雷)

    // ---- 道具类型 ----
    private static final int PU_WEAPON = 0;
    private static final int PU_BOMB = 1;
    private static final int PU_LIFE = 2;
    private static final int PU_WING = 3;
    private static final int PU_SKILL = 4;
    private static final int PU_SHIELD = 5;   // 护盾 D

    // ---- 粒子类型 ----
    private static final int P_DEBRIS = 0;
    private static final int P_FLASH = 1;
    private static final int P_RING = 2;
    private static final int P_SMOKE = 3;
    private static final int P_TEXT = 4;
    private static final int P_STREAK = 5;  // 流星

    private static final int MAX_WEAPON = 5;   // 炸弹无上限可囤积

    private final Object lock = new Object();
    private final Context context;

    private int W, H;
    private float S = 1f;
    private float hudTop;       // 刘海/挖孔安全区偏移
    private boolean inited = false;

    // ---- 配置 ----
    private int difficulty;
    private float hpMult = 1f, spdMult = 1f, rateMult = 1f, scoreMult = 1f;
    private float sensitivity = 1.1f;
    private float magnetR = 150;
    private int controlMode;    // 0 相对拖动 1 跟随手指

    // ---- 局内状态 ----
    private int state = ST_PLAYING;
    private long score;
    private float hp, hpMax = 100;     // 生命值系统
    private int bombs, weapon, wave;
    private int revivesUsed;
    private boolean runClosed;         // 已离开本局去战前准备:不再存档,避免用归零后的强化覆盖存档
    private boolean newRecord;
    private Prefs.SaveData pendingContinue;

    // ---- 战机 / 僚机 ----
    private int shipIdx;
    private float shipScale = 1f;
    private int shipSlots = 2;
    private int wingType;
    private float pDmgMult = 1f;       // 武器伤害强化倍率(补给站无限升级)
    private float shipAtkMult = 1f;    // 战机基础攻击值倍率(ATK/100)
    private float bombPowMult = 1f;    // 炸弹威力强化倍率(补给站无限升级)
    private float skillDur = 8f;       // S 技能持续时间(8~24s,补给站升级)
    private int weaponFloor = 1;       // 初始火力等级(受击降火力不低于此)
    private int bombUpApplied;          // 已计入炸弹的「炸弹挂载」等级(基础补给增量补足用)
    private int skillStock;            // S 技能库存(上限 5)
    private float skillActiveT;        // 技能激活剩余时间(8 秒)
    private float beamTimer;           // 光束僚机统一节拍(所有光束同步开火/收束)
    private boolean beamFiringGlobal;
    private float postBossWait = -1;   // Boss 死后等金币/道具吸完再推进(秒)
    private float playerFireDmgMul = 1f;   // 主战机当前开火伤害倍率(大招/暴走)
    private static final int FULL_PIERCE = 999999;   // 完全贯穿
    private boolean skillDue;          // 本波保底掉落技能待发
    private int waveSkillCounter;      // 距下次保底技能的波数
    private static final int SKILL_CAP = 5;
    private int wingStock;             // 僚机库存(屏幕底部显示)
    private float redeployT;
    private float overdriveT;          // 武器暴走剩余时间
    private final ArrayList<Wing> wings = new ArrayList<Wing>();

    // ---- 保底掉落 / 护盾 / 钻石 ----
    private float shieldT;             // 护盾(D)剩余无敌时间
    private boolean shieldDue;         // 本波保底护盾待发
    private int waveShieldCounter;     // 距下次保底护盾(6~12 波)
    private boolean hDue;              // 本波保底 H 待发
    private int waveHCounter;          // 距下次保底 H(5~8 波)
    private boolean diaDue;            // 本波保底钻石待发
    private int waveDiaCounter;        // 距下次保底钻石(3~6 波)
    private boolean bombDue;           // 本波保底炸弹待发
    // 存档里「待发保底」的标志位
    private static final int DUE_SKILL = 1, DUE_SHIELD = 2, DUE_H = 4, DUE_DIAMOND = 8, DUE_BOMB = 16;
    private int waveBombCounter;       // 距下次保底炸弹(5~10 波)
    private float playerDeathT;        // 战机被击落爆炸动画(1 秒)

    // ---- 连击 ----
    private int comboCount;
    private float comboTimer;

    // ---- 本局统计 ----
    private int kills;
    private int maxCombo;
    private float playTime;

    // ---- 金币 / 钻石 ----
    private long runCoins;       // 本局拾取(展示用)
    private long runDiamonds;    // 本局拾取钻石(展示用)
    private long pendingBank;    // 待写入金库
    private float coinGainMult = 1f;   // 难度金币系数(简单 0.8 / 普通 1 / 困难 1.3)
    private float coinCarry;

    // ---- 波次 ----
    private float bannerTimer;
    private boolean bossWave, bossSpawned;
    private boolean bossBanner;     // 横幅是否显示 BOSS 警告(仅 Boss 真正登场时)
    private int toSpawn;
    private float spawnTimer, spawnInterval;
    private int waveP, waveB, waveW;   // 本波已掉落的火力/炸弹/僚机数(保底与上限用)

    // ---- 实体 ----
    private final Player player = new Player();
    private final ArrayList<Bullet> pBullets = new ArrayList<Bullet>();
    private final ArrayList<Bullet> eBullets = new ArrayList<Bullet>();
    private final ArrayList<Enemy> enemies = new ArrayList<Enemy>();
    private final ArrayList<PowerUp> powerUps = new ArrayList<PowerUp>();
    private final ArrayList<Particle> particles = new ArrayList<Particle>();
    private final ArrayList<Missile> missiles = new ArrayList<Missile>();
    private final ArrayList<Coin> coins = new ArrayList<Coin>();
    private Enemy boss;
    private float enrageFlash;
    private final int[] smallNameOrder = new int[10];   // 本局打乱的小 Boss 名号顺序
    private final int[] bigNameOrder = new int[10];      // 本局打乱的大 Boss 名号顺序
    private final ArrayList<float[]> zaps = new ArrayList<float[]>();  // 电弧闪电段 {x1,y1,x2,y2,life}

    // ---- 背景 ----
    private float[] starX, starY, starR, starV;
    private final Nebula[] nebulas = new Nebula[5];
    private Planet planet;
    private float streakTimer = 4f;
    private Shader bgShader;

    // ---- 特效 ----
    private float flashTimer;
    private float shakeTimer;
    private float bombRingT = -1;

    // ---- 输入 ----
    private int movePid = -1;
    private float lastTx, lastTy;
    private float bombCooldown;
    private boolean pendingBomb;
    private float moveDxFrame;
    private float coinSndCd;

    // ---- HUD / 覆盖层 ----
    private final RectF pauseBtn = new RectF();
    private final RectF bombBtn = new RectF();
    private final RectF[] pauseRects = {new RectF(), new RectF(), new RectF(),
            new RectF(), new RectF(), new RectF()};   // 继续 / 重开 / 相对拖动 / 跟随手指 / 帮助 / 保存退出
    private final RectF[] overRects = {new RectF(), new RectF()};
    private final RectF[] reviveRects = {new RectF(), new RectF()};
    private final RectF[] shopRects = {new RectF(), new RectF(), new RectF(), new RectF(),
            new RectF(), new RectF(), new RectF(), new RectF(), new RectF(), new RectF()};
    private float shopPeakHpMax;    // 本次进店用过的最大生命上限(维修计价用)
    private long repairPrice() {        // 维修回血:按缺失血量 × 20 金币
        float missing = Math.max(0, hpMax - hp);
        // 换机按比例保留血量,所以按本次进店用过的最大上限计价,不能先换小机修满再换回来省钱
        if (shopPeakHpMax > hpMax) missing *= shopPeakHpMax / hpMax;
        return (long) Math.ceil(missing) * 20L;
    }
    private final RectF skillBtn = new RectF();
    private long shopEnterNs;       // 补给站进入动画起始时刻
    private boolean shopMenu;       // 补给站:false=航母接近阶段,true=已进入光圈弹出菜单
    private boolean shopExiting;    // 航母退场动画中
    private float shopExitT;        // 退场动画剩余时间
    private float shopApproachT;    // 接近阶段计时
    private final RectF tmpRect = new RectF();

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Art art = new Art();
    private final Random rnd = new Random();
    private final SoundManager snd;
    private int shootTick;
    private float gameTime;

    private boolean startPausedPending;

    private final boolean rtl = Lang.isRtl();
    private String hintText;            // 已排版的说明文字(内容不变就不重排)
    private StaticLayout hintLayout;

    public GameWorld(Context c, Prefs.SaveData continueSave, boolean startPaused) {
        context = c;
        snd = SoundManager.get(c);
        pendingContinue = continueSave;
        startPausedPending = startPaused;
        art.rtl = rtl;
    }

    // ================= 生命周期 =================

    private Context getContext() {
        return context;
    }

    // ================= 文字 =================

    private String t(int id, Object... args) {
        return dir(Lang.text(context, id, args));
    }

    /** 阿拉伯语等:让以字母或数字开头的行也从右往左排。 */
    private String dir(String s) {
        return rtl ? "\u200F" + s : s;
    }

    /** 画一行居中文字:超过 maxW 就缩小,且不会伸出屏幕两侧。 */
    private void drawFitted(Canvas c, String text, float x, float y, float size, float maxW) {
        float half = UiUtil.fitText(paint, text, size, maxW) / 2f + 12 * S;
        c.drawText(text, clampF(x, half, W - half), y, paint);
    }

    /** 覆盖层里居中的说明文字:一行放不下时自动换行。 */
    private void drawHint(Canvas c, String text, float y, float size) {
        float maxW = 640;
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(size);
        if (paint.measureText(text) <= maxW) {
            c.drawText(text, 360, y, paint);
            return;
        }
        if (!text.equals(hintText)) {
            hintText = text;
            TextPaint tp = new TextPaint(paint);
            tp.setTextAlign(Paint.Align.LEFT);   // 居中由 StaticLayout 负责
            hintLayout = new StaticLayout(text, tp, (int) maxW, Layout.Alignment.ALIGN_CENTER, 1.1f, 0, false);
        }
        c.save();
        c.translate((720 - hintLayout.getWidth()) / 2f, y + paint.ascent());
        hintLayout.draw(c);
        c.restore();
    }

    public void resize(int width, int height, int safeTop) {
        synchronized (lock) {
            if (width <= 0 || height <= 0) return;
            W = width;
            H = height;
            S = W / 720f;
            hudTop = Math.max(0, safeTop);
            initBackground();
            layoutHud();
            if (!inited) {
                inited = true;
                startGame(pendingContinue);
                pendingContinue = null;
                if (startPausedPending) {
                    if (state == ST_PLAYING) state = ST_PAUSED;   // 系统重建后恢复:停在暂停菜单
                    startPausedPending = false;
                }
            } else {
                clampPlayer();
            }
        }
    }

    public void setSafeTop(int safeTop) {
        synchronized (lock) {
            hudTop = Math.max(0, safeTop);
            layoutHud();
        }
    }

    public void onActivityPause() {
        synchronized (lock) {
            cancelInput();
            if (state == ST_PLAYING) {
                state = ST_PAUSED;
            }
            if (inited) saveIfActive();
        }
    }

    public void onActivityResume() {
        synchronized (lock) {
            cancelInput();
            if (inited && state == ST_SHOP) applyLoadout();
        }
    }

    public boolean handleBack() {
        synchronized (lock) {
            if (state == ST_PLAYING) {
                state = ST_PAUSED;
                snd.play(SoundManager.CLICK);
                return true;
            }
            if (state == ST_PAUSED) {
                state = ST_PLAYING;
                return true;
            }
            if (state == ST_REVIVE) {
                gameOver();   // 复活界面按返回 = 放弃,进入结算
                return true;
            }
            if (state == ST_SHOP) {
                beginShopExit();  // 补给站按返回 = 航母退场后继续战斗
                return true;
            }
            return false;
        }
    }

    // ================= 开局 / 波次 =================

    private void startGame(Prefs.SaveData sv) {
        pBullets.clear();
        eBullets.clear();
        enemies.clear();
        powerUps.clear();
        particles.clear();
        missiles.clear();
        coins.clear();
        boss = null;
        flashTimer = 0;
        shakeTimer = 0;
        bombRingT = -1;
        bombCooldown = 0;
        pendingBomb = false;
        newRecord = false;
        comboCount = 0;
        comboTimer = 0;
        runCoins = 0;
        runDiamonds = 0;
        pendingBank = 0;
        coinCarry = 0;
        gameTime = 0;
        playTime = 0;
        kills = 0;
        maxCombo = 0;
        enrageFlash = 0;
        zaps.clear();
        shuffleBossNames();
        skillActiveT = 0;
        skillDue = false;
        waveSkillCounter = 3 + rnd.nextInt(4);   // 首个保底技能在 3~6 波内
        shieldT = 0;
        shieldDue = false;
        waveShieldCounter = 3 + rnd.nextInt(2);  // 护盾 3~4 波保底(每波最多 1)
        hDue = false;
        waveHCounter = 5 + rnd.nextInt(4);       // H 5~8 波保底
        diaDue = false;
        waveDiaCounter = 3 + rnd.nextInt(4);     // 钻石 3~6 波保底
        bombDue = false;
        waveBombCounter = 5 + rnd.nextInt(6);    // 炸弹 5~10 波保底
        playerDeathT = 0;
        // 继续游戏:恢复保底波次计数与未掉落的保底,退出重进不刷新
        if (sv != null) {
            skillDue = (sv.due & DUE_SKILL) != 0;
            shieldDue = (sv.due & DUE_SHIELD) != 0;
            hDue = (sv.due & DUE_H) != 0;
            diaDue = (sv.due & DUE_DIAMOND) != 0;
            bombDue = (sv.due & DUE_BOMB) != 0;
            if (sv.cDia > 0) waveDiaCounter = sv.cDia;
            if (sv.cH > 0) waveHCounter = sv.cH;
            if (sv.cShield > 0) waveShieldCounter = sv.cShield;
            if (sv.cSkill > 0) waveSkillCounter = sv.cSkill;
            if (sv.cBomb > 0) waveBombCounter = sv.cBomb;
        }

        Context ctx = getContext();
        // 继续游戏:先把存档里的强化等级快照恢复(新游戏的强化已由"战前准备"配置)
        if (sv != null) Prefs.restoreRunUpgrades(ctx);
        shipIdx = Prefs.getSelectedShip(ctx);
        shipScale = Ships.SCALE[shipIdx];
        shipSlots = Ships.SLOTS[shipIdx];
        wingType = Prefs.getSelectedWing(ctx);
        hpMax = HealthRules.maxHp(Ships.HP[shipIdx], Prefs.getUpgrade(ctx, 1));   // 战机基础 + 强化装甲
        weaponFloor = 1 + Prefs.getUpgrade(ctx, 0);                  // 初始火力等级(受击不低于此)
        bombUpApplied = Prefs.getUpgrade(ctx, 2);                    // 开局炸弹已含此等级
        shipAtkMult = Ships.ATK[shipIdx] / 100f;                     // 战机基础攻击倍率
        revivesUsed = sv != null ? Math.max(0, Math.min(sv.revives, REVIVE_MAX)) : 0;
        wings.clear();
        redeployT = 0;
        overdriveT = 0;
        if (sv != null) {
            difficulty = sv.difficulty;
            score = sv.score;
            // 继续游戏:按存档时的血量比例继承(换机不会变残血,也不能白嫖回血)
            float savedMax = sv.savedMax > 0 ? sv.savedMax : hpMax;
            hp = Math.max(1, HealthRules.rescale(sv.lives, savedMax, hpMax));
            bombs = sv.bombs;
            weapon = Math.max(sv.weapon, weaponFloor);
            wingStock = sv.wings;
            skillStock = sv.skill;     // 继续游戏:恢复 S 技能库存
        } else {
            difficulty = Prefs.getDifficulty(ctx);
            score = 0;
            hp = hpMax;
            bombs = 2 + Prefs.getUpgrade(ctx, 2);   // 炸弹挂载
            weapon = weaponFloor;                    // 初始火力
            wingStock = 0;       // 开局无僚机,靠击坠掉落
            skillStock = 0;
        }
        magnetR = (150 + 65 * Prefs.getUpgrade(ctx, 3)) * S;
        pDmgMult = 1f + 0.1f * Prefs.getUpgrade(ctx, 4);
        bombPowMult = 1f + 0.15f * Prefs.getUpgrade(ctx, 5);
        skillDur = skillDurForLevel(Prefs.getSkillDurLevel(ctx));

        switch (difficulty) {
            case 0:
                hpMult = 0.7f;
                spdMult = 0.85f;
                rateMult = 0.8f;
                scoreMult = 0.8f;
                coinGainMult = 0.8f;
                break;
            case 2:
                hpMult = 1.35f;
                spdMult = 1.18f;
                rateMult = 1.25f;
                scoreMult = 1.3f;
                coinGainMult = 1.3f;   // 困难:金币收益 +30%
                break;
            default:
                hpMult = 1f;
                spdMult = 1f;
                rateMult = 1f;
                scoreMult = 1f;
                coinGainMult = 1f;
                break;
        }
        sensitivity = Prefs.getSensitivity(ctx) / 100f * 1.15f;
        controlMode = Prefs.getControlMode(ctx);

        player.x = W / 2f;
        player.y = H - 220 * S;
        player.invincible = 2f;
        player.fireTimer = 0;
        player.missileTimer = 1f;
        player.bank = 0;

        // 存档时已被击坠:回到复活界面,不能靠退出重进免费复活
        boolean downed = sv != null && sv.downed;
        if (downed) hp = 0;
        else deployWingmen();
        state = downed ? ST_REVIVE : ST_PLAYING;
        if (sv != null && sv.waveBegun) enterWave(sv.wave);   // 这一波开始时已计过保底,重打不再计一次
        else startWave(sv != null ? sv.wave : 1);
        if (downed && revivesUsed >= REVIVE_MAX) gameOver();
    }

    /** 打乱本局 Boss 名号顺序(每局登场顺序不同)。 */
    private void shuffleBossNames() {
        for (int i = 0; i < 10; i++) {
            smallNameOrder[i] = i;
            bigNameOrder[i] = i;
        }
        for (int i = 9; i > 0; i--) {
            int j = rnd.nextInt(i + 1);
            int t = smallNameOrder[i]; smallNameOrder[i] = smallNameOrder[j]; smallNameOrder[j] = t;
            j = rnd.nextInt(i + 1);
            t = bigNameOrder[i]; bigNameOrder[i] = bigNameOrder[j]; bigNameOrder[j] = t;
        }
    }

    /** 每波难度渐增:敌机血量倍率。 */
    private float waveHpMul() {
        return 1f + (wave - 1) * 0.03f;
    }

    /** 每波难度渐增:弹幕速度倍率(封顶 1.5)。 */
    private float waveBvMul() {
        return Math.min(1f + (wave - 1) * 0.02f, 1.5f);
    }

    /** 新的一波:先推进保底计数,再进场。继续游戏重打同一波时只走 enterWave。 */
    private void startWave(int w) {
        tickGuaranteedDrops();
        enterWave(w);
    }

    /** 各类保底掉落的波次计数,每波只推进一次。 */
    private void tickGuaranteedDrops() {
        // 技能保底:每 3~6 波其中一波必掉 1 个 S(一窗一个,不管当前有几个,满 5 才不掉)
        if (--waveSkillCounter <= 0) {
            waveSkillCounter = 3 + rnd.nextInt(4);
            if (skillStock < SKILL_CAP) skillDue = true;
        }
        if (--waveShieldCounter <= 0) {          // 护盾 D 保底:每 2~3 波一个(提频)
            waveShieldCounter = 2 + rnd.nextInt(2);
            shieldDue = true;
        }
        if (--waveHCounter <= 0) {               // H 保底:每 4~7 波(提频)
            waveHCounter = 4 + rnd.nextInt(4);
            hDue = true;
        }
        if (--waveDiaCounter <= 0) {             // 钻石保底 3~6 波
            waveDiaCounter = 3 + rnd.nextInt(4);
            diaDue = true;
        }
        if (--waveBombCounter <= 0) {            // 炸弹保底 5~10 波(且 < 3 个才掉)
            waveBombCounter = 5 + rnd.nextInt(6);
            bombDue = true;
        }
    }

    private void enterWave(int w) {
        wave = w;
        bannerTimer = 2.2f;
        bossBanner = false;          // 波次开始横幅只显示"第 X 波",不显示 BOSS 警告
        bossWave = (w % 5 == 0);
        bossSpawned = false;
        waveP = 0;
        waveB = 0;
        waveW = 0;
        // Boss 波也先刷一批普通敌机(清完后波次末尾才召唤 Boss),数量加多
        if (bossWave) {
            toSpawn = Math.min(12 + (int) (w * 2.0f), 38);
        } else {
            toSpawn = Math.min(10 + (int) (w * 2.4f), 40);   // 敌机数量加量
        }
        spawnInterval = Math.max(1.1f - w * 0.045f, 0.40f);
        spawnTimer = 0.4f;
        persistGame();
    }

    private void persistGame() {
        flushCoins();
        Prefs.saveGame(getContext(), score, (int) Math.max(1, hp), bombs, weapon, wave, difficulty, wingStock, skillStock, (int) hpMax);
        Prefs.saveCounters(getContext(), waveDiaCounter, waveHCounter, waveShieldCounter, waveSkillCounter, waveBombCounter);
        int due = (skillDue ? DUE_SKILL : 0) | (shieldDue ? DUE_SHIELD : 0) | (hDue ? DUE_H : 0)
                | (diaDue ? DUE_DIAMOND : 0) | (bombDue ? DUE_BOMB : 0);
        boolean downed = state == ST_REVIVE || playerDeathT > 0;   // 已被击坠,等待复活
        Prefs.saveRunFlags(getContext(), revivesUsed, downed, state != ST_SHOP, due);   // 在补给站时下一波还没开始
    }

    private void saveIfActive() {
        if (runClosed) return;
        if (state == ST_PLAYING || state == ST_PAUSED || state == ST_SHOP || state == ST_REVIVE) {
            persistGame();
        }
    }

    /** 补给站购买后,重新读取机库/强化配置并立即生效。 */
    private void applyLoadout() {
        Context ctx = getContext();
        shipIdx = Prefs.getSelectedShip(ctx);
        shipScale = Ships.SCALE[shipIdx];
        shipSlots = Ships.SLOTS[shipIdx];
        shipAtkMult = Ships.ATK[shipIdx] / 100f;
        float newMax = HealthRules.maxHp(Ships.HP[shipIdx], Prefs.getUpgrade(ctx, 1));
        hp = HealthRules.rescale(hp, hpMax, newMax);   // 换机 / 加装甲:保持原血量比例
        hpMax = newMax;
        shopPeakHpMax = Math.max(shopPeakHpMax, hpMax);
        magnetR = (150 + 65 * Prefs.getUpgrade(ctx, 3)) * S;
        pDmgMult = 1f + 0.1f * Prefs.getUpgrade(ctx, 4);
        bombPowMult = 1f + 0.15f * Prefs.getUpgrade(ctx, 5);
        skillDur = skillDurForLevel(Prefs.getSkillDurLevel(ctx));
        // 基础补给中提升的「初始火力 / 炸弹挂载」立即生效
        weaponFloor = 1 + Prefs.getUpgrade(ctx, 0);
        if (weapon < weaponFloor) weapon = weaponFloor;
        int bombUp = Prefs.getUpgrade(ctx, 2);
        if (bombUp > bombUpApplied) {
            bombs += (bombUp - bombUpApplied);
            bombUpApplied = bombUp;
        }
        int newWing = Prefs.getSelectedWing(ctx);
        if (newWing != wingType) {
            wingType = newWing;
            wings.clear();   // 换型号:重新部署
        }
        deployWingmen();
        clampPlayer();
    }

    private void flushCoins() {
        if (pendingBank > 0) {
            Prefs.addCoins(getContext(), pendingBank);
            pendingBank = 0;
        }
    }

    // ================= libGDX 帧入口 =================

    public void advance(float deltaSeconds) {
        synchronized (lock) {
            float dt = Math.max(0f, Math.min(deltaSeconds, 0.05f));
            if (inited && state == ST_PLAYING) update(dt);
            else if (inited && state == ST_SHOP) updateShop(dt);
        }
    }

    public void draw(Canvas canvas) {
        synchronized (lock) {
            if (inited) render(canvas);
        }
    }

    // ================= 更新 =================

    private void update(float dt) {
        gameTime += dt;
        playTime += dt;
        updateBackground(dt);
        // 电弧闪电衰减
        for (int i = zaps.size() - 1; i >= 0; i--) {
            float[] z = zaps.get(i);
            z[4] -= dt;
            if (z[4] <= 0) zaps.remove(i);
        }
        if (flashTimer > 0) flashTimer -= dt;
        if (shakeTimer > 0) shakeTimer -= dt;
        if (bombCooldown > 0) bombCooldown -= dt;
        if (coinSndCd > 0) coinSndCd -= dt;
        if (enrageFlash > 0) enrageFlash -= dt;
        if (bombRingT >= 0) {
            bombRingT += dt;
            if (bombRingT > 0.6f) bombRingT = -1;
        }

        // 连击衰减
        if (comboTimer > 0) {
            comboTimer -= dt;
            if (comboTimer <= 0) comboCount = 0;
        }

        // 战机被击落爆炸动画(1 秒):期间敌机/子弹继续运动,玩家停火免伤
        if (playerDeathT > 0) {
            playerDeathT -= dt;
            // 前半段持续连环爆,后半段让位给升腾的烟,看得出"烟散去"
            if (playerDeathT > 0.7f && rnd.nextFloat() < 0.28f) {
                explosion(player.x + (rnd.nextFloat() - 0.5f) * 76 * S,
                        player.y + (rnd.nextFloat() - 0.5f) * 76 * S, 0xFF4FC3F7, 7, 1.1f);
            }
            if (playerDeathT <= 0) {
                if (revivesUsed < REVIVE_MAX) {
                    state = ST_REVIVE;
                    persistGame();      // 含金币入账;在复活界面退出,继续游戏仍回到这里
                } else {
                    gameOver();
                }
            }
        }

        // 玩家
        boolean hold = holdFire() || playerDeathT > 0;
        if (player.invincible > 0) player.invincible -= dt;
        if (shieldT > 0) shieldT -= dt;
        if (player.muzzle > 0) player.muzzle -= dt;
        // 停火期间(Boss 入场/变身/死亡爆炸)暴走与技能计时一并暂停,恢复开火才继续
        if (!hold) {
            if (overdriveT > 0) overdriveT -= dt;
            if (skillActiveT > 0) skillActiveT -= dt;
        }
        player.bank += (clampF(moveDxFrame * 0.03f, -1, 1) - player.bank) * Math.min(1f, dt * 10);
        moveDxFrame = 0;

        if (!hold) {
            player.fireTimer -= dt;
            while (player.fireTimer <= 0) {
                if (skillActiveT > 0) {
                    fireSkill();
                    // 幽灵·幻影分身沿用普通射速(本体+分身同频齐射),其余按专属节奏
                    player.fireTimer += (shipIdx == 3) ? fireInterval() : skillInterval();
                } else {
                    firePlayer();
                    player.fireTimer += fireInterval();
                }
            }
        } else if (player.fireTimer < 0.08f) {
            player.fireTimer = 0.08f;   // 停火期间不积攒射击
        }

        // 光束僚机统一节拍:2.5 秒蓄能 + 1.5 秒发射,所有光束同步
        if (holdFire()) {
            beamFiringGlobal = false;
        } else {
            // 每隔约 4 秒发射 1 秒激光(周期 5s,削弱超模)
            float beamPeriod = overdriveT > 0 ? 3.5f : 5f;
            beamTimer -= dt;
            if (beamTimer <= 0) beamTimer = beamPeriod;
            beamFiringGlobal = beamTimer <= 1.0f || overdriveT > 0;   // 暴走:光束连续直射,无蓄能间隔
        }

        // 僚机
        if (redeployT > 0) redeployT -= dt;
        else deployWingmen();
        for (int i = 0; i < wings.size(); i++) {
            wings.get(i).update(dt);
        }
        // 跟踪导弹(火力 3 级解锁)
        if (!hold && weapon >= 3) {
            player.missileTimer -= dt;
            if (player.missileTimer <= 0) {
                player.missileTimer = weapon >= 5 ? 0.75f : 1.1f;
                fireMissiles();
            }
        }

        if (pendingBomb) {
            pendingBomb = false;
            doBomb();
        }

        // 波次推进
        if (bannerTimer > 0) {
            bannerTimer -= dt;
        } else if (toSpawn > 0) {     // 普通波与 Boss 波都先刷普通敌机
            spawnTimer -= dt;
            if (spawnTimer <= 0) {
                spawnTimer = spawnInterval * (0.75f + rnd.nextFloat() * 0.5f);
                spawnSomething();
            }
        } else if (bossWave && !bossSpawned && enemies.isEmpty()) {
            // 普通敌机清完 → 波次末尾警告并召唤 Boss
            bannerTimer = 1.8f;       // 闪现 BOSS 警告
            bossBanner = true;        // 此时才显示 BOSS 警告
            spawnBoss();
        }

        // 敌机
        for (int i = enemies.size() - 1; i >= 0; i--) {
            Enemy e = enemies.get(i);
            e.update(dt);
            if (e.gone()) {
                e.alive = false;
                enemies.remove(i);
            }
        }

        // 子弹
        for (int i = pBullets.size() - 1; i >= 0; i--) {
            Bullet b = pBullets.get(i);
            if (b.homing) {
                homeBullet(b, dt);
                b.life -= dt;
            }
            b.x += b.vx * dt;
            b.y += b.vy * dt;
            boolean gone = b.homing
                    ? (b.life <= 0 || b.y > H + 60 * S || b.x < -80 * S || b.x > W + 80 * S)
                    : (b.y < -40 * S || b.x < -40 * S || b.x > W + 40 * S);
            if (gone) pBullets.remove(i);
        }
        for (int i = eBullets.size() - 1; i >= 0; i--) {
            Bullet b = eBullets.get(i);
            b.x += b.vx * dt;
            b.y += b.vy * dt;
            // 地雷:引信倒计时,超时自爆成放射弹片
            if (b.kind == 4) {
                b.life -= dt;
                if (b.life <= 0) {
                    float bv = 300 * S * spdMult * waveBvMul();
                    for (int k2 = 0; k2 < 6; k2++) {
                        double a = Math.PI * 2 * k2 / 6 + rnd.nextFloat();
                        addEBullet(b.x, b.y, (float) (Math.cos(a) * bv),
                                (float) (Math.sin(a) * bv), 1);
                    }
                    explosion(b.x, b.y, 0xFFFF7043, 8, 0.8f);
                    snd.play(SoundManager.HIT, 0.6f);
                    eBullets.remove(i);
                    continue;
                }
            }
            // 弹球:碰左右 / 顶部边缘反弹(有限次数)
            if (b.bounce && b.bounceLeft > 0) {
                if (b.x < b.r && b.vx < 0) { b.x = b.r; b.vx = -b.vx; b.bounceLeft--; }
                else if (b.x > W - b.r && b.vx > 0) { b.x = W - b.r; b.vx = -b.vx; b.bounceLeft--; }
                else if (b.y < b.r && b.vy < 0) { b.y = b.r; b.vy = -b.vy; b.bounceLeft--; }
            }
            boolean off = b.bounce
                    ? (b.y > H + 40 * S)   // 弹球只在落到底部时消失
                    : (b.y > H + 40 * S || b.y < -60 * S || b.x < -40 * S || b.x > W + 40 * S);
            if (off) {
                eBullets.remove(i);
            }
        }

        // 导弹
        for (int i = missiles.size() - 1; i >= 0; i--) {
            Missile m = missiles.get(i);
            m.update(dt);
            if (m.dead || m.y < -60 * S || m.x < -60 * S || m.x > W + 60 * S || m.y > H + 60 * S) {
                missiles.remove(i);
            }
        }

        // 金币(往下掉,掉出屏幕底部即消失,不反弹)
        for (int i = coins.size() - 1; i >= 0; i--) {
            Coin cn = coins.get(i);
            cn.update(dt);
            if (cn.y > H + 30 * S) {
                coins.remove(i);
                continue;
            }
            float rr = 44 * S;
            if (playerDeathT <= 0 && dist2(cn.x, cn.y, player.x, player.y) < rr * rr) {
                coins.remove(i);
                if (cn.diamond) {
                    Prefs.addDiamonds(getContext(), cn.value);
                    runDiamonds += cn.value;
                    textPop(player.x, player.y - 60 * S, t(R.string.pop_diamonds, cn.value), 0xFF40C4FF);
                    snd.play(SoundManager.POWERUP, 0.6f);
                } else {
                    gainCoins(cn.value);
                    if (coinSndCd <= 0) {
                        snd.play(SoundManager.COIN, 0.5f);
                        coinSndCd = 0.07f;
                    }
                }
            }
        }

        // 道具(碰边反弹,永不消失,直到被拾取)
        float pr = 26 * S;
        for (int i = powerUps.size() - 1; i >= 0; i--) {
            PowerUp p = powerUps.get(i);
            p.t += dt;
            if (playerDeathT <= 0 && !p.magnetized && dist2(p.x, p.y, player.x, player.y) < magnetR * magnetR) {
                p.magnetized = true;
                p.homeSpeed = 420 * S;
            }
            if (p.magnetized && playerDeathT <= 0) {
                // 锁定后必定送达
                p.homeSpeed += 2200 * S * dt;
                float d = (float) Math.sqrt(dist2(p.x, p.y, player.x, player.y)) + 0.001f;
                float step = Math.min(p.homeSpeed * dt, d);
                p.x += (player.x - p.x) / d * step;
                p.y += (player.y - p.y) / d * step;
            } else {
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                if (p.x < pr) { p.x = pr; p.vx = Math.abs(p.vx); }
                if (p.x > W - pr) { p.x = W - pr; p.vx = -Math.abs(p.vx); }
                if (p.y < pr) { p.y = pr; p.vy = Math.abs(p.vy); }
                if (p.y > H - pr) { p.y = H - pr; p.vy = -Math.abs(p.vy); }
            }
        }

        // 粒子
        for (int i = particles.size() - 1; i >= 0; i--) {
            Particle p = particles.get(i);
            p.life -= dt;
            if (p.life <= 0) {
                particles.remove(i);
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            if (p.kind == P_DEBRIS) {
                p.vx *= 0.98f;
                p.vy *= 0.98f;
            } else if (p.kind == P_SMOKE) {
                p.vy -= 30 * S * dt;
            }
        }

        collide();

        // Boss 波必须等 Boss 被召唤并击败后才算清场
        if (bannerTimer <= 0 && toSpawn == 0 && enemies.isEmpty() && !(bossWave && !bossSpawned)) {
            // Boss 清场后:等爆出的金币/道具被吸入(或超时)再推进
            if (postBossWait > 0f) {
                postBossWait -= dt;
                if ((!coins.isEmpty() || !powerUps.isEmpty()) && postBossWait > 0f) {
                    return;   // 仍在收集,暂不进入下一波 / 补给站
                }
                postBossWait = -1;
            }
            int next = wave + 1;
            if (isShopWave(next)) {
                // 友方补给站:35 波前每 10 波,之后每 5 波
                wave = next;
                state = ST_SHOP;
                shopPeakHpMax = hpMax;
                shopMenu = false;
                shopExiting = false;
                shopApproachT = 0;
                // 清空残留弹幕 / 导弹 / 漂浮文字 / 闪电,避免补给站滞留
                bulletsToSparks();
                eBullets.clear();
                pBullets.clear();
                missiles.clear();
                particles.clear();
                zaps.clear();
                // 场上金币直接入账后清场,不在补给站冻结
                for (int ci = 0; ci < coins.size(); ci++) {
                    Coin cc = coins.get(ci);
                    if (cc.diamond) {
                        Prefs.addDiamonds(getContext(), cc.value);
                        runDiamonds += cc.value;
                    } else {
                        gainCoins(cc.value);
                    }
                }
                coins.clear();
                saveIfActive();
                snd.play(SoundManager.POWERUP);
            } else {
                startWave(next);
            }
        }
    }

    /** 是否补给站波:第 35 波前每 10 波(11/21/31),之后每 5 波(36/41/46…)。 */
    private boolean isShopWave(int next) {
        if (next <= 1) return false;
        return next <= 80 ? (next % 10 == 1) : (next % 5 == 1);
    }

    /** Boss 停留高度:在顶部血条下方,并让开刘海。 */
    private float bossY() {
        return 280 * S + hudTop;
    }

    private static float clampF(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    // ---- 玩家武器 ----

    /** Boss 登场警告 / 入场 / 变身 / 死亡爆炸期间全军停火(波次开始的"第X波"横幅不停火)。 */
    private boolean holdFire() {
        if (bossBanner && bannerTimer > 0) return true;
        return boss != null && (boss.entering || boss.morphing || boss.dying);
    }

    /** 主战机弹幕输出倍率:技能按战机区分(幽灵 2x,其余 5x);否则暴走 2x、平时 1x。 */
    private float outMult() {
        if (skillActiveT > 0) return skillDmgMult();
        return odMult();
    }

    /** 暴走期间我方全体输出 ×2(主炮经 outMult;僚机子弹/导弹/光束/电弧经此独立通道)。 */
    private float odMult() {
        return overdriveT > 0 ? 2f : 1f;
    }

    /** 技能伤害倍率:幽灵分身 2x,其余战机大招一律 5 倍(子弹型技能经此路径)。 */
    private float skillDmgMult() {
        return shipIdx == 3 ? 2f : 5f;   // 幽灵=分身复制火力 2x;其余(含星河旗舰)5x
    }

    /** 该战机一发普通弹的命中伤害(= dmg×pDmgMult×攻击系数),用于把非子弹技能对齐成它的倍数。 */
    private float normalShotDmg() {
        int d = (shipIdx == 2 || shipIdx == 5 || shipIdx == 6) ? 2 : 1;   // 雷霆/湮灭者/堡垒 普通弹 dmg=2,其余 1
        return d * pDmgMult * shipAtkMult;
    }

    private Boolean cheatCached;

    /** 作弊版(包名以 .cheat 结尾):用于 S 技能无限等测试便利项;正式版恒 false。 */
    private boolean cheat() {
        if (cheatCached == null) cheatCached = getContext().getPackageName().endsWith(".cheat");
        return cheatCached;
    }

    /** 玩家是否免伤:受击无敌 / 护盾 / 阵亡爆炸 / 大招释放期间。 */
    private boolean playerInvuln() {
        return player.invincible > 0 || shieldT > 0 || playerDeathT > 0 || skillActiveT > 0
                || (boss != null && boss.entering);   // Boss 入场期间无敌:敌弹直接穿过,开打后解除
    }

    /** 编队(僚机)是否免伤:护盾 / 大招释放期间。 */
    private boolean wingInvuln() {
        return shieldT > 0 || skillActiveT > 0
                || (boss != null && boss.entering);   // Boss 入场期间僚机同样无敌
    }

    /** 各战机射速系数(配合专属弹幕:快射型 <1,重炮型 >1)。 */
    private static final float[] SHIP_FIRE = {1f, 0.85f, 1.3f, 1f, 1f, 1.25f, 1.35f};

    private float fireInterval() {
        float base;
        switch (weapon) {
            case 1:
                base = 0.15f;
                break;
            case 2:
                base = 0.14f;
                break;
            case 3:
                base = 0.125f;
                break;
            case 4:
                base = 0.115f;
                break;
            default:
                base = 0.10f;
                break;
        }
        base *= SHIP_FIRE[shipIdx];
        return overdriveT > 0 ? base * 0.7f : base;   // 暴走:略微加快射速
    }

    // ---------------- 僚机系统 ----------------

    /** 从库存部署僚机,填满当前战机的空闲僚机位。 */
    private void deployWingmen() {
        int max = Math.min(shipSlots, wingStock);
        while (wings.size() < max) {
            boolean[] used = new boolean[4];
            for (int i = 0; i < wings.size(); i++) used[wings.get(i).slot] = true;
            int slot = -1;
            for (int s = 0; s < shipSlots; s++) {
                if (!used[s]) {
                    slot = s;
                    break;
                }
            }
            if (slot < 0) break;
            Wing w = new Wing();
            w.slot = slot;
            w.type = wingType;
            w.hp = Ships.WING_HP[wingType];   // 僚机固定血量(按种类 100~250,无血条)
            w.x = player.x;
            w.y = player.y + 40 * S;
            wings.add(w);
        }
    }

    private void destroyWing(int idx) {
        Wing w = wings.get(idx);
        explosion(w.x, w.y, 0xFF4DD0E1, 16, 1f);
        snd.play(SoundManager.EXPLODE, 0.5f);
        wings.remove(idx);
        wingStock = Math.max(0, wingStock - 1);
        redeployT = 1.2f;
    }

    /** 主机被击坠:所有僚机一并爆炸并扣除库存。 */
    private void explodeWings() {
        for (int i = 0; i < wings.size(); i++) {
            Wing w = wings.get(i);
            explosion(w.x, w.y, 0xFF4DD0E1, 16, 1f);
        }
        wingStock = Math.max(0, wingStock - wings.size());
        wings.clear();
        redeployT = 1.5f;
    }

    private class Wing {
        int slot;       // 双僚机:0 左 1 右;四僚机:0 左上 1 右上 2 左下 3 右下
        int type;
        float x, y, hp;
        float fireTimer = 0.3f;
        float beamTick;
        boolean beamFiring;

        void update(float dt) {
            float tx, ty;
            float ss = shipScale;
            if (shipSlots >= 4) {
                // 梯形护航阵:上排窄、下排宽
                switch (slot) {
                    case 1:
                        tx = player.x + 52 * S * ss;
                        ty = player.y - 70 * S;
                        break;
                    case 2:
                        tx = player.x - 98 * S * ss;
                        ty = player.y + 50 * S;
                        break;
                    case 3:
                        tx = player.x + 98 * S * ss;
                        ty = player.y + 50 * S;
                        break;
                    default:
                        tx = player.x - 52 * S * ss;
                        ty = player.y - 70 * S;
                        break;
                }
            } else {
                tx = player.x + (slot == 1 ? 96 : -96) * S * ss;
                ty = player.y + 10 * S;
            }
            // 幽灵·幻影分身期间:僚机让位,退到两个镜像分身的更外侧
            if (skillActiveT > 0 && shipIdx == 3) {
                float wo = 205 * S * ss;
                tx = player.x + (slot == 1 ? wo : -wo);
                ty = player.y + 18 * S;
            }
            float k = Math.min(1f, dt * 8);
            x += (tx - x) * k;
            y += (ty - y) * k;

            // 补给站期间:只跟随移动,不开火、不放光束
            if (state == ST_SHOP) {
                beamFiring = false;
                return;
            }
            // Boss 入场仪式:僚机同样停火
            if (holdFire()) {
                beamFiring = false;
                if (fireTimer < 0.2f) fireTimer = 0.2f;
                return;
            }

            float od = overdriveT > 0 ? 0.5f : 1f;        // 机炮/散射/穿甲/导弹僚机:暴走射速加强(2x 频率)
            float odArc = overdriveT > 0 ? 0.78f : 1f;    // 电弧僚机:暴走仅略微提频
            if (type == 4) {
                // 电弧:链式闪电,跳劈最多 3 个目标
                fireTimer -= dt;
                if (fireTimer <= 0) {
                    fireTimer = 0.9f * odArc;
                    Enemy t1 = nearestEnemy(x, y);
                    float range = 640 * S;
                    if (t1 != null && dist2(x, y, t1.x, t1.y) < range * range) {
                        zap(x, y - 20 * S, t1.x, t1.y);
                        zapHit(t1, 4 * pDmgMult * odMult());
                        Enemy t2 = nearestTo(t1.x, t1.y, 300 * S, t1, null);
                        if (t2 != null) {
                            zap(t1.x, t1.y, t2.x, t2.y);
                            zapHit(t2, 3 * pDmgMult * odMult());
                            Enemy t3 = nearestTo(t2.x, t2.y, 300 * S, t1, t2);
                            if (t3 != null) {
                                zap(t2.x, t2.y, t3.x, t3.y);
                                zapHit(t3, 2 * pDmgMult * odMult());
                            }
                        }
                        snd.play(SoundManager.HIT, 0.5f);
                    }
                }
                return;
            }
            if (type == 3) {
                // 光束:所有光束僚机统一节拍(共享 beamTimer),同步开火/收束
                fireTimer = beamTimer;       // 供绘制蓄能预警
                beamFiring = beamFiringGlobal;
                if (beamFiring) {
                    for (int i = eBullets.size() - 1; i >= 0; i--) {
                        Bullet b = eBullets.get(i);
                        if (b.y < y && Math.abs(b.x - x) < 15 * S + b.r) {
                            spark(b.x, b.y);
                            eBullets.remove(i);
                        }
                    }
                    beamTick -= dt;
                    if (beamTick <= 0) {
                        beamTick = 0.07f;
                        for (int j = enemies.size() - 1; j >= 0; j--) {
                            Enemy e = enemies.get(j);
                            if (e.y < y && Math.abs(e.x - x) < e.r * 0.8f + 8 * S) {
                                hurtEnemy(e, 2 * pDmgMult * odMult());
                                if (e.hp <= 0) killEnemy(j, e);
                            }
                        }
                    }
                }
                return;
            }
            int wc = Ships.WING_COLORS[type];
            fireTimer -= dt;
            if (fireTimer <= 0) {
                if (type == 1) {
                    fireTimer = 0.30f * od;   // 射速略快(仅比机炮 0.28 稍慢一点点)
                    float sp = 950 * S;
                    for (int k2 = -1; k2 <= 1; k2++) {
                        double a = k2 * 0.18;   // 散射角再收窄
                        addWingBullet(x, y - 20 * S, (float) Math.sin(a) * sp, (float) -Math.cos(a) * sp, 1, 1f, 0, wc);
                    }
                } else if (type == 2) {
                    fireTimer = 1.15f * od;   // 导弹僚机:发射频率提升(原 1.6s)
                    if (missiles.size() < 10) {
                        Missile m = new Missile();
                        m.x = x;
                        m.y = y;
                        m.vx = 0;
                        m.vy = -1;
                        m.target = nearestEnemy(x, y);
                        missiles.add(m);
                        snd.play(SoundManager.MISSILE, 0.35f);
                    }
                } else if (type == 5) {
                    // 穿甲僚机:完全贯穿的重弹(射速略加,但仍慢于机炮)
                    fireTimer = 0.46f * od;
                    addWingBullet(x, y - 22 * S, 0, -1000 * S, 2, 1.6f, FULL_PIERCE, wc);
                } else {
                    // 机炮僚机:双发紧贴齐射,射速略快
                    fireTimer = 0.28f * od;
                    addWingBullet(x - 4 * S, y - 22 * S, 0, -1050 * S, 1, 1f, 0, wc);
                    addWingBullet(x + 4 * S, y - 22 * S, 0, -1050 * S, 1, 1f, 0, wc);
                }
            }
        }
    }

    private void firePlayer() {
        firePattern(player.x);
        player.muzzle = 0.05f;
        shootTick++;
        if (shootTick % 2 == 0) snd.play(SoundManager.SHOOT, 0.4f);
    }

    /** 各战机专属弹幕风格(7 架互不相同),以 cx 为中心(幽灵分身复用同一套弹幕)。 */
    private void firePattern(float cx) {
        float bs = -1180 * S;   // 子弹初速
        float x = cx, y = player.y - 40 * S * shipScale;
        switch (shipIdx) {
            case 1: { // 赤焰:窄距速射多管机炮(细密直流,交错)
                int n = Math.min(weapon + 2, 7);
                float gap = 13 * S;
                float x0 = x - gap * (n - 1) / 2f;
                for (int i = 0; i < n; i++) {
                    addPBullet(x0 + i * gap, y - (i % 2) * 10 * S, 0, bs * 1.08f);
                }
                break;
            }
            case 2: { // 雷霆:重型磁轨炮,少而痛(单发伤害 x2,不贯穿)
                int n = 1 + (weapon + 1) / 2;
                float gap = 32 * S;
                float x0 = x - gap * (n - 1) / 2f;
                for (int i = 0; i < n; i++) {
                    addPBullet(x0 + i * gap, y, 0, bs * 0.92f, 2, 1.5f);
                }
                break;
            }
            case 3: { // 幽灵:扇形散射(收窄一点,从各自方向偏移出膛,绝不交叉)
                int n = weapon + 3;
                for (int i = 0; i < n; i++) {
                    double a = (i - (n - 1) / 2.0) * 0.10;   // 收窄散射角(原 0.14 太散)
                    float vx = (float) (Math.sin(a) * -bs);
                    float vy = (float) (Math.cos(a) * bs);
                    float ox = x + (float) Math.sin(a) * 22 * S;   // 出膛点与方向同侧
                    addPBullet(ox, y, vx, vy);
                }
                break;
            }
            case 4: { // 星河旗舰:宽幅弹幕墙(招牌——一整排平行直射)
                int n = weapon + 3;
                float gap = 30 * S;
                float x0 = x - gap * (n - 1) / 2f;
                for (int i = 0; i < n; i++) {
                    addPBullet(x0 + i * gap, y, 0, bs);
                }
                break;
            }
            case 5: { // 湮灭者:贯穿波动炮(加强——多道宽厚完全贯穿波 + 侧波)
                int n = weapon + 1;               // 2~6 道
                float gap = 44 * S;
                float x0 = x - gap * (n - 1) / 2f;
                for (int i = 0; i < n; i++) {
                    addPBullet(x0 + i * gap, y, 0, bs * 0.85f, 2, 2.0f, FULL_PIERCE);
                }
                if (weapon >= 3) {
                    addPBullet(x - 60 * S, y, bs * -0.28f, bs * 0.8f, 2, 1.6f, FULL_PIERCE);
                    addPBullet(x + 60 * S, y, bs * 0.28f, bs * 0.8f, 2, 1.6f, FULL_PIERCE);
                }
                break;
            }
            case 6: { // 堡垒轰炸机:重型弹幕横排,慢而狠(单发伤害 x2)
                int n = Math.min(weapon + 2, 7);
                float gap = 34 * S;
                float x0 = x - gap * (n - 1) / 2f;
                for (int i = 0; i < n; i++) {
                    addPBullet(x0 + i * gap, y, 0, bs * 0.85f, 2, 1.6f);
                }
                break;
            }
            default: { // 苍隼:均衡聚焦(中心直射 + 对称斜射,窄)
                addPBullet(x, y, 0, bs);
                if (weapon >= 2) {
                    addPBullet(x - 15 * S, y, 0, bs);
                    addPBullet(x + 15 * S, y, 0, bs);
                }
                if (weapon >= 3) {
                    addPBullet(x - 26 * S, y, bs * -0.16f, bs * 0.99f);
                    addPBullet(x + 26 * S, y, bs * 0.16f, bs * 0.99f);
                }
                if (weapon >= 5) {
                    addPBullet(x - 36 * S, y, bs * -0.3f, bs * 0.95f);
                    addPBullet(x + 36 * S, y, bs * 0.3f, bs * 0.95f);
                }
                break;
            }
        }
    }

    // ---------------- S 技能(激活 8 秒,弹幕替换为专属技能)----------------

    private float skillInterval() {
        switch (shipIdx) {
            case 0: return 0.35f;   // 苍隼:每 0.35s 射出一批锁敌羽刃
            case 2: return 0.12f;   // 雷霆:全屏连锁闪电重铸间隔
            case 6: return 1.0f;    // 堡垒:每 1s 一波 24 导弹(削弱,原 0.5s)
            default: return 0.05f;  // 赤焰火焰 / 湮灭者激光:持续伤害 tick;星河旗舰弹幕
        }
    }

    private int skillTick;

    /**
     * 各战机专属大招(v4.2 重做,激活时长 8~24s),每架机制独立:
     * 苍隼锁敌羽刃 / 赤焰火焰锥 / 雷霆全屏连锁闪电 / 幽灵幻影分身 /
     * 星河旗舰原版弹幕墙 / 湮灭者贯穿激光柱 / 堡垒 24 导弹饱和轰炸。
     * 伤害统一为普通弹幕的 5 倍(幽灵分身 2x、星河旗舰沿用原版 2x),且随武器强化加强。
     * 技能期间战机与僚机全程无敌(playerInvuln/wingInvuln 已含 skillActiveT)。
     */
    private void fireSkill() {
        skillTick++;
        switch (shipIdx) {
            case 1: fireFlame(); break;             // 赤焰·熔火喷流
            case 2: fireChainLightning(); break;    // 雷霆·雷暴过载
            case 3: {                               // 幽灵·幻影分身:本体 + 两侧镜像同频齐射
                float off = 130 * S * shipScale;
                firePattern(player.x);
                firePattern(player.x - off);
                firePattern(player.x + off);
                player.muzzle = 0.05f;
                shootTick++;
                if (shootTick % 2 == 0) snd.play(SoundManager.SHOOT, 0.4f);
                break;
            }
            case 4: {                               // 星河旗舰·星海弹幕(保持原版)
                float bs = -1280 * S, y = player.y - 40 * S * shipScale;
                int n = 13;
                float gap = W * 0.9f / (n - 1);
                float ofs = (skillTick % 2) * gap * 0.5f;
                float x0 = player.x - W * 0.45f + ofs;
                for (int i = 0; i < n; i++) addPBullet(x0 + i * gap, y, 0, bs);
                player.muzzle = 0.06f;
                if (skillTick % 3 == 0) snd.play(SoundManager.SHOOT, 0.5f);
                break;
            }
            case 5: fireAnnihilateBeam(); break;    // 湮灭者·湮灭射线
            case 6: fireSaturationBombing(); break; // 堡垒·饱和轰炸
            default: fireHomingDarts(); break;      // 苍隼·锁定猎杀
        }
    }

    /** 苍隼·锁定猎杀:每 0.35s 从两侧射出一批自动锁敌羽刃(5x,随武器强化)。 */
    private void fireHomingDarts() {
        float y = player.y - 30 * S * shipScale;
        float sp = 760 * S;
        int perSide = 5;
        for (int side = -1; side <= 1; side += 2) {
            float ox = player.x + side * 30 * S;
            for (int i = 0; i < perSide; i++) {
                double a = side * (0.45 + i * 0.16);   // 朝斜上扇形出膛,随后归向锁敌
                Bullet b = new Bullet();
                b.x = ox;
                b.y = y;
                b.vx = (float) Math.sin(a) * sp;
                b.vy = -(float) Math.cos(a) * sp;
                b.r = 7 * S;
                b.dmg = 1;
                b.homing = true;
                b.dart = true;
                b.life = 3f;
                pBullets.add(b);
            }
        }
        player.muzzle = 0.06f;
        snd.play(SoundManager.SHOOT, 0.55f);
    }

    /** 羽刃归向:朝最近敌机平滑转向,保持速率不变。 */
    private void homeBullet(Bullet b, float dt) {
        if (b.homeTarget == null || !b.homeTarget.alive || b.homeTarget.y < 0) {
            b.homeTarget = nearestEnemy(b.x, b.y);
        }
        float sp = (float) Math.sqrt(b.vx * b.vx + b.vy * b.vy);
        if (sp < 1) sp = 760 * S;
        if (b.homeTarget != null) {
            double want = Math.atan2(b.homeTarget.y - b.y, b.homeTarget.x - b.x);
            double cur = Math.atan2(b.vy, b.vx);
            double diff = want - cur;
            while (diff > Math.PI) diff -= Math.PI * 2;
            while (diff < -Math.PI) diff += Math.PI * 2;
            double maxTurn = 7.0 * dt;
            if (diff > maxTurn) diff = maxTurn;
            if (diff < -maxTurn) diff = -maxTurn;
            double na = cur + diff;
            b.vx = (float) Math.cos(na) * sp;
            b.vy = (float) Math.sin(na) * sp;
        }
    }

    /** 赤焰·熔火喷流:机头前向半屏火焰锥,持续灼烧锥内敌机(单目标 5x DPS,随武器强化)并烧毁路径敌弹。 */
    private void fireFlame() {
        float topY = player.y - H * 0.55f;
        float baseHalf = 32 * S, tipHalf = 72 * S;
        // 每 tick 伤害换算:DPS = dmg/tick间隔 = 5×(普通弹/普通射击间隔) → 恰为 5 倍单目标 DPS
        float dmg = 5f * normalShotDmg() * skillInterval() / fireInterval();
        float span = player.y - topY;
        for (int j = enemies.size() - 1; j >= 0; j--) {
            Enemy e = enemies.get(j);
            if (e.y < topY || e.y > player.y) continue;
            float t = (player.y - e.y) / span;
            float halfW = baseHalf + (tipHalf - baseHalf) * t;
            if (Math.abs(e.x - player.x) < halfW + e.r * 0.6f) {
                hurtEnemy(e, dmg);
                e.hitFlash = 0.05f;
                if (e.hp <= 0) killEnemy(j, e);
            }
        }
        for (int i = eBullets.size() - 1; i >= 0; i--) {
            Bullet b = eBullets.get(i);
            if (b.y < topY || b.y > player.y) continue;
            float t = (player.y - b.y) / span;
            float halfW = baseHalf + (tipHalf - baseHalf) * t;
            if (Math.abs(b.x - player.x) < halfW) {
                spark(b.x, b.y);
                eBullets.remove(i);
            }
        }
        player.muzzle = 0.06f;
        if (skillTick % 5 == 0) snd.play(SoundManager.SHOOT, 0.4f);
    }

    /** 雷霆·雷暴过载:不发子弹,从最近敌机起在全场敌人间反复跳劈(5x,随武器强化)。 */
    private void fireChainLightning() {
        if (enemies.isEmpty()) return;
        float dmg = 5f * normalShotDmg();   // 每跳 = 5 倍普通弹单发
        ArrayList<Enemy> chain = new ArrayList<Enemy>();
        Enemy cur = nearestEnemy(player.x, player.y);
        float fx = player.x, fy = player.y - 30 * S;
        int maxJumps = 18;
        for (int n = 0; n < maxJumps && cur != null; n++) {
            zap(fx, fy, cur.x, cur.y);
            fx = cur.x;
            fy = cur.y;
            chain.add(cur);
            hurtEnemy(cur, dmg);
            Enemy next = null;
            float bd = Float.MAX_VALUE;
            for (int k = 0; k < enemies.size(); k++) {
                Enemy e = enemies.get(k);
                if (e.y < 0 || chain.contains(e)) continue;
                float d = dist2(fx, fy, e.x, e.y);
                if (d < bd) {
                    bd = d;
                    next = e;
                }
            }
            cur = next;
        }
        for (int j = enemies.size() - 1; j >= 0; j--) {
            Enemy e = enemies.get(j);
            if (e.hp <= 0 && chain.contains(e)) killEnemy(j, e);
        }
        if (skillTick % 2 == 0) snd.play(SoundManager.HIT, 0.5f);
    }

    /** 湮灭者·湮灭射线:机头向上的贯穿巨型激光柱,持续灼烧列内全部敌机(单目标 5x DPS,随武器强化)。 */
    private void fireAnnihilateBeam() {
        float topGun = player.y - 36 * S * shipScale;
        float halfW = 30 * S;
        // 单目标 5x DPS(与赤焰同口径)
        float dmg = 5f * normalShotDmg() * skillInterval() / fireInterval();
        for (int j = enemies.size() - 1; j >= 0; j--) {
            Enemy e = enemies.get(j);
            if (e.y > topGun) continue;
            if (Math.abs(e.x - player.x) < halfW + e.r * 0.7f) {
                hurtEnemy(e, dmg);
                e.hitFlash = 0.05f;
                if (e.hp <= 0) killEnemy(j, e);
            }
        }
        for (int i = eBullets.size() - 1; i >= 0; i--) {
            Bullet b = eBullets.get(i);
            if (b.y < topGun && Math.abs(b.x - player.x) < halfW) {
                spark(b.x, b.y);
                eBullets.remove(i);
            }
        }
        player.muzzle = 0.06f;
        if (skillTick % 5 == 0) snd.play(SoundManager.SHOOT, 0.4f);
    }

    /** 堡垒·饱和轰炸:每 1s 以 8×3 阵列齐射 24 枚跟踪导弹(分摊至多 6 个目标,5x + 范围爆炸)。 */
    private void fireSaturationBombing() {
        if (missiles.size() > 120) return;
        int cols = 8, rows = 3;
        float spread = W * 0.42f;
        float x0 = player.x - spread;
        float dx = spread * 2 / (cols - 1);
        ArrayList<Enemy> targets = pickTargets(6);
        int ti = 0;
        for (int r = 0; r < rows; r++) {
            for (int col = 0; col < cols; col++) {
                Missile m = new Missile();
                m.x = x0 + col * dx;
                m.y = player.y - 24 * S - r * 26 * S;
                m.vx = (col - (cols - 1) / 2f) * 0.05f;
                m.vy = -1;
                m.skillDmg = 5f * normalShotDmg();   // 直击 = 5 倍普通弹单发
                if (!targets.isEmpty()) {
                    m.target = targets.get(ti % targets.size());
                    ti++;
                } else {
                    m.target = nearestEnemy(m.x, m.y);
                }
                missiles.add(m);
            }
        }
        player.muzzle = 0.06f;
        snd.play(SoundManager.MISSILE, 0.6f);
    }

    /** 取屏内至多 max 个敌机作为饱和轰炸的分摊目标。 */
    private ArrayList<Enemy> pickTargets(int max) {
        ArrayList<Enemy> list = new ArrayList<Enemy>();
        for (int i = 0; i < enemies.size() && list.size() < max; i++) {
            Enemy e = enemies.get(i);
            if (e.y >= 0) list.add(e);
        }
        return list;
    }

    private void fireMissiles() {
        // 堡垒轰炸机:火力满级 4 颗、次级 2 颗;其余战机:满级 2 颗、否则 1 颗
        int n;
        if (shipIdx == 6) {
            n = weapon >= 5 ? 4 : (weapon >= 4 ? 2 : 1);
        } else {
            n = weapon >= 5 ? 2 : 1;
        }
        if (missiles.size() >= 12) return;
        snd.play(SoundManager.MISSILE, 0.6f);
        for (int i = 0; i < n; i++) {
            Missile m = new Missile();
            // 沿水平方向均匀铺开发射,自动锁敌
            float spread = (n == 1) ? 0 : ((i / (float) (n - 1)) - 0.5f);   // -0.5~0.5
            m.x = player.x + spread * 80 * S;
            m.y = player.y;
            double a = -Math.PI / 2 + spread * 1.0;
            m.vx = (float) Math.cos(a);
            m.vy = (float) Math.sin(a);
            m.target = nearestEnemy(m.x, m.y);
            missiles.add(m);
        }
    }

    /** 电弧命中(通过引用定位下标后击杀)。 */
    private void zapHit(Enemy e, float dmg) {
        hurtEnemy(e, dmg);
        if (e.hp <= 0) {
            int idx = enemies.indexOf(e);
            if (idx >= 0) killEnemy(idx, e);
        }
    }

    private void zap(float x1, float y1, float x2, float y2) {
        zaps.add(new float[]{x1, y1, x2, y2, 0.12f});
    }

    /** 距 (x,y) 最近且在 maxR 内的敌机(可排除两个目标)。 */
    private Enemy nearestTo(float x, float y, float maxR, Enemy ex1, Enemy ex2) {
        Enemy best = null;
        float bd = maxR * maxR;
        for (int i = 0; i < enemies.size(); i++) {
            Enemy e = enemies.get(i);
            if (e == ex1 || e == ex2 || e.y < 0) continue;
            float d = dist2(x, y, e.x, e.y);
            if (d < bd) {
                bd = d;
                best = e;
            }
        }
        return best;
    }

    private Enemy nearestEnemy(float x, float y) {
        Enemy best = null;
        float bd = Float.MAX_VALUE;
        for (int i = 0; i < enemies.size(); i++) {
            Enemy e = enemies.get(i);
            if (e.y < 0) continue;
            float d = dist2(x, y, e.x, e.y);
            if (d < bd) {
                bd = d;
                best = e;
            }
        }
        return best;
    }

    private void addPBullet(float x, float y, float vx, float vy) {
        addPBullet(x, y, vx, vy, 1, 1f);
    }

    private void addPBullet(float x, float y, float vx, float vy, int dmg, float rScale) {
        addPBullet(x, y, vx, vy, dmg, rScale, 0);
    }

    private void addPBullet(float x, float y, float vx, float vy, int dmg, float rScale, int pierce) {
        Bullet b = new Bullet();
        b.x = x;
        b.y = y;
        b.vx = vx;
        b.vy = vy;
        b.r = 7 * S * rScale;
        b.kind = 0;
        b.dmg = dmg;
        b.pierce = pierce;
        pBullets.add(b);
    }

    /** 圆形弹体的主战机子弹(雷霆磁轨弹 / 轰炸机大圆炸弹)。 */
    private void addPlayerOrb(float x, float y, float vx, float vy, int dmg, float rScale, int pierce) {
        Bullet b = new Bullet();
        b.x = x;
        b.y = y;
        b.vx = vx;
        b.vy = vy;
        b.r = 7 * S * rScale;
        b.kind = 0;
        b.dmg = dmg;
        b.pierce = pierce;
        b.orb = true;
        pBullets.add(b);
    }

    /** 僚机子弹:使用僚机自身配色(tint),不随战机颜色变化。 */
    private void addWingBullet(float x, float y, float vx, float vy, int dmg, float rScale, int pierce, int tint) {
        Bullet b = new Bullet();
        b.x = x;
        b.y = y;
        b.vx = vx;
        b.vy = vy;
        b.r = 7 * S * rScale;
        b.kind = 0;
        b.dmg = dmg;
        b.pierce = pierce;
        b.tint = tint;
        pBullets.add(b);
    }

    private void addEBullet(float x, float y, float vx, float vy, int kind) {
        addEBullet(x, y, vx, vy, kind, false);
    }

    private void addEBullet(float x, float y, float vx, float vy, int kind, boolean fromBoss) {
        Bullet b = new Bullet();
        b.x = x;
        b.y = y;
        b.vx = vx;
        b.vy = vy;
        b.r = 9 * S;
        b.kind = kind;
        b.fromBoss = fromBoss;
        eBullets.add(b);
    }

    // ---- 敌机生成 ----

    private void spawnSomething() {
        // 编队俯冲(第 2 波起)
        if (wave >= 2 && toSpawn >= 4 && rnd.nextFloat() < 0.20f) {
            spawnSquadron();
            return;
        }
        // 神风冲撞机(第 4 波起)
        if (wave >= 4 && rnd.nextFloat() < 0.12f) {
            toSpawn--;
            spawnDiver();
            return;
        }
        // 布雷机(第 8 波起)
        if (wave >= 8 && rnd.nextFloat() < 0.10f) {
            toSpawn--;
            spawnMiner();
            return;
        }
        // 护盾机(第 12 波起)
        if (wave >= 12 && rnd.nextFloat() < 0.12f) {
            toSpawn--;
            spawnShieldEnemy();
            return;
        }
        toSpawn--;
        spawnEnemy();
    }

    private void spawnMiner() {
        Enemy e = new Enemy();
        e.type = E_MINER;
        e.r = 40 * S;
        e.hp = e.maxHp = (6 + wave * 0.9f) * hpMult * waveHpMul();
        boolean fromLeft = rnd.nextBoolean();
        e.x = fromLeft ? -e.r - 20 * S : W + e.r + 20 * S;
        e.hvx = (110 + rnd.nextFloat() * 50) * S * spdMult * (fromLeft ? 1 : -1);
        e.baseY = H * (0.12f + rnd.nextFloat() * 0.16f);
        e.y = e.baseY;
        e.fireTimer = 1.0f;
        enemies.add(e);
    }

    private void spawnShieldEnemy() {
        Enemy e = new Enemy();
        e.type = E_SHIELD;
        e.r = 44 * S;
        e.hp = e.maxHp = (5 + wave * 0.9f) * hpMult * waveHpMul();
        e.shield = e.maxShield = e.maxHp * 0.8f;
        float m = 80 * S;
        e.x = m + rnd.nextFloat() * (W - 2 * m);
        e.baseX = e.x;
        e.y = -e.r - 10 * S;
        e.vy = (85 + rnd.nextFloat() * 30) * S * spdMult;
        e.fireTimer = 1.5f / rateMult;
        enemies.add(e);
    }

    private void spawnSquadron() {
        int n = 4;
        toSpawn -= n;
        boolean fromLeft = rnd.nextBoolean();
        float y0 = (80 + rnd.nextFloat() * 80) * S;
        float midY = H * (0.38f + rnd.nextFloat() * 0.18f);
        for (int i = 0; i < n; i++) {
            Enemy e = new Enemy();
            e.type = E_SWOOP;
            e.r = 26 * S;
            e.hp = e.maxHp = (1.5f + wave * 0.25f) * hpMult;
            e.p0x = fromLeft ? -90 * S : W + 90 * S;
            e.p0y = y0;
            e.p1x = W / 2f + (rnd.nextFloat() - 0.5f) * 120 * S;
            e.p1y = midY;
            e.p2x = fromLeft ? W + 140 * S : -140 * S;
            e.p2y = y0 + H * 0.22f;
            e.swoopDur = 3.4f;
            e.t = -i * 0.28f;   // 编队间隔
            e.x = e.p0x;
            e.y = e.p0y;
            enemies.add(e);
        }
    }

    private void spawnDiver() {
        Enemy e = new Enemy();
        e.type = E_DIVER;
        e.r = 30 * S;
        e.hp = e.maxHp = (2 + wave * 0.3f) * hpMult;
        float m = 90 * S;
        e.x = m + rnd.nextFloat() * (W - 2 * m);
        e.baseX = e.x;
        e.y = -e.r - 10 * S;
        e.vy = 320 * S * spdMult;
        e.mode = 0;
        enemies.add(e);
    }

    private void spawnEnemy() {
        float m = 70 * S;
        float x = m + rnd.nextFloat() * (W - 2 * m);
        float pLarge = Math.min(0.08f + wave * 0.012f, 0.26f);
        float pMed = Math.min(0.26f + wave * 0.014f, 0.4f);
        float roll = rnd.nextFloat();
        Enemy e = new Enemy();
        float wm = waveHpMul();
        if (roll < pLarge) {
            e.type = E_LARGE;
            e.r = 62 * S;
            e.hp = e.maxHp = (12 + wave * 1.6f) * hpMult * wm;
            e.vy = (70 + rnd.nextFloat() * 30) * S * spdMult;
            e.fireTimer = 1.2f / rateMult;
        } else if (roll < pLarge + pMed) {
            e.type = E_MED;
            e.r = 42 * S;
            e.hp = e.maxHp = (4 + wave * 0.8f) * hpMult * wm;
            e.vy = (120 + rnd.nextFloat() * 50) * S * spdMult;
            e.fireTimer = (0.8f + rnd.nextFloat()) / rateMult;
        } else {
            e.type = E_SMALL;
            e.r = 28 * S;
            e.hp = e.maxHp = (1 + wave * 0.25f) * hpMult * wm;
            e.vy = (240 + rnd.nextFloat() * 110) * S * spdMult;
            e.swayAmp = rnd.nextBoolean() ? (60 + rnd.nextFloat() * 90) * S : 0;
            e.swayW = 2 + rnd.nextFloat() * 3;
            e.fireTimer = (1.6f + rnd.nextFloat() * 2f) / rateMult;
        }
        e.x = x;
        e.baseX = x;
        e.y = -e.r - 20 * S;
        enemies.add(e);
    }

    // 各 Boss 外形(variant)的专属弹幕组合(pattern id:0环形 1双螺旋 2瞄准扇 3弹雨 4弹球 5十字旋转 6正反双螺旋)
    private static final int[][] BOSS_PATTERNS = {
            {0, 2, 6},      // 0 魔翼
            {1, 5},         // 1 蝠翼
            {3, 0, 4},      // 2 甲虫
            {5, 1, 2},      // 3 六角晶体
            {4, 0, 2},      // 4 飞碟
            {3, 5, 4},      // 5 巨蛛
            {2, 6, 1},      // 6 棱形战舰
            {0, 3, 5},      // 7 巨炮台
    };

    /** Boss 名号(按本局打乱的顺序取,小/大各自不重复)。 */
    private String bossNameForWave(int w) {
        boolean big = w % 10 == 0;
        int idx = big ? (w / 10 - 1) : ((w - 5) / 10);
        idx = ((idx % 10) + 10) % 10;
        return Lang.text(context, big ? Ships.BOSS_BIG[bigNameOrder[idx]] : Ships.BOSS_SMALL[smallNameOrder[idx]]);
    }

    private void spawnBoss() {
        bossSpawned = true;
        Enemy e = new Enemy();
        e.type = E_BOSS;
        boolean big = wave % 10 == 0;
        e.miniBoss = !big;
        e.r = (big ? 120 : 92) * S;
        int bossNum = wave / 5;                        // 第几个 Boss(小/大统一计数)
        e.variant = ((bossNum - 1) % 8 + 8) % 8;       // 连续 Boss 外形必不同(8 种轮换)
        e.bossName = bossNameForWave(wave);            // 打乱后的名号
        // 小 Boss 一管血;大 Boss 两管血(总量更高,半血进二阶段)
        e.hp = e.maxHp = (big ? 360 + wave * 30 : 210 + wave * 16) * hpMult * waveHpMul();
        e.x = W / 2f;
        e.baseX = W / 2f;
        e.y = -e.r;
        e.entering = true;
        e.enterWarnT = 1.65f;      // 第一声后隔 1.65s 再响第二声警告(共两声)
        e.fireTimer = 1f;
        enemies.add(e);
        boss = e;
        snd.play(SoundManager.WARNING);   // 第一声
    }

    // ---- 碰撞 ----

    /** 对敌伤害统一入口:护盾机先破盾(护盾期间本体无伤)。 */
    private void hurtEnemy(Enemy e, float dmg) {
        if (e.type == E_BOSS && (e.morphing || e.entering)) return;   // 进场 / 二阶段变身期间无敌
        if (e.type == E_SHIELD && e.shield > 0) {
            e.shield -= dmg;
            e.hitFlash = 0.06f;
            if (e.shield <= 0) {
                e.shield = 0;
                explosion(e.x, e.y, 0xFF64FFDA, 10, 0.9f);
                snd.play(SoundManager.HIT, 0.7f);
                textPop(e.x, e.y, t(R.string.pop_shield_break), 0xFF64FFDA);
            }
            return;
        }
        e.hp -= dmg;
        e.hitFlash = 0.06f;
    }

    private void collide() {
        // 我方子弹 vs 敌机
        for (int i = pBullets.size() - 1; i >= 0; i--) {
            Bullet b = pBullets.get(i);
            for (int j = enemies.size() - 1; j >= 0; j--) {
                Enemy e = enemies.get(j);
                if (e.y < -10 * S) continue;
                float rr = e.r * 0.8f + b.r;
                if (dist2(b.x, b.y, e.x, e.y) < rr * rr) {
                    if (e == b.lastHit) continue;   // 贯穿弹不重复命中同一目标
                    // 僚机子弹:吃武器伤害(pDmgMult)与暴走 2x(odMult),但不吃技能倍率/战机攻击系数;主战机子弹全吃
                    float m = (b.tint != 0) ? odMult() : outMult() * shipAtkMult;
                    hurtEnemy(e, b.dmg * pDmgMult * m);
                    spark(b.x, b.y);
                    if (e.hp <= 0) killEnemy(j, e);
                    if (b.pierce > 0) {
                        b.pierce--;
                        b.lastHit = e;
                    } else {
                        pBullets.remove(i);
                    }
                    break;
                }
            }
        }

        // 导弹 vs 敌机
        for (int i = missiles.size() - 1; i >= 0; i--) {
            Missile mi = missiles.get(i);
            for (int j = enemies.size() - 1; j >= 0; j--) {
                Enemy e = enemies.get(j);
                if (e.y < -10 * S) continue;
                float rr = e.r * 0.85f + 12 * S;
                if (dist2(mi.x, mi.y, e.x, e.y) < rr * rr) {
                    boolean big = mi.skillDmg > 0;   // 技能导弹:直击 5x 普通弹,溅射半价,爆炸圈更大
                    missiles.remove(i);
                    explosion(mi.x, mi.y, 0xFFFFB74D, big ? 16 : 10, big ? 1.3f : 0.9f);
                    snd.play(SoundManager.HIT, 0.6f);
                    // 直接命中 + 范围溅射
                    hurtEnemy(e, big ? mi.skillDmg : 3.5f * pDmgMult * odMult());   // 普通导弹直击(暴走 2x)
                    if (e.hp <= 0) killEnemy(j, e);
                    float aoe = (big ? 135 : 95) * S;
                    for (int k = enemies.size() - 1; k >= 0; k--) {
                        Enemy e2 = enemies.get(k);
                        if (e2.y < -10 * S) continue;
                        if (dist2(mi.x, mi.y, e2.x, e2.y) < aoe * aoe) {
                            hurtEnemy(e2, big ? mi.skillDmg * 0.5f : 2.5f * pDmgMult * odMult());   // 普通导弹溅射(暴走 2x)
                            if (e2.hp <= 0) killEnemy(k, e2);
                        }
                    }
                    break;
                }
            }
        }

        if (state != ST_PLAYING) return;

        // 敌方子弹 vs 玩家
        if (shieldT > 0) {
            // 护盾:范围内敌弹被吸收消失(波纹效果),不伤战机
            float sr = 70 * S;
            for (int i = eBullets.size() - 1; i >= 0; i--) {
                Bullet b = eBullets.get(i);
                if (dist2(b.x, b.y, player.x, player.y) < sr * sr) {
                    eBullets.remove(i);
                    shieldRipple(b.x, b.y);
                }
            }
        } else if (!playerInvuln()) {
            // 普通弹 10%~25%,Boss 弹 20%~50%
            float pr = player.hitR();
            for (int i = eBullets.size() - 1; i >= 0; i--) {
                Bullet b = eBullets.get(i);
                float rr = pr + b.r * 0.8f;
                if (dist2(b.x, b.y, player.x, player.y) < rr * rr) {
                    boolean fromBoss = b.fromBoss;
                    eBullets.remove(i);
                    float pct = fromBoss ? 0.20f + rnd.nextFloat() * 0.30f
                            : 0.10f + rnd.nextFloat() * 0.15f;
                    playerHit(HealthRules.damageBase(hpMax) * pct);
                    break;
                }
            }
        }

        // 敌方子弹 vs 僚机
        if (shieldT > 0) {
            // 护盾护住整个编队:僚机周围敌弹同样吸收消失(波纹)
            for (int i = eBullets.size() - 1; i >= 0; i--) {
                Bullet b = eBullets.get(i);
                for (int j = wings.size() - 1; j >= 0; j--) {
                    Wing wg = wings.get(j);
                    float sr = 36 * S;
                    if (dist2(b.x, b.y, wg.x, wg.y) < sr * sr) {
                        eBullets.remove(i);
                        shieldRipple(b.x, b.y);
                        break;
                    }
                }
            }
        } else if (!wingInvuln()) {
            for (int i = eBullets.size() - 1; i >= 0; i--) {
                Bullet b = eBullets.get(i);
                for (int j = wings.size() - 1; j >= 0; j--) {
                    Wing wg = wings.get(j);
                    float rr = 26 * S + b.r * 0.8f;
                    if (dist2(b.x, b.y, wg.x, wg.y) < rr * rr) {
                        // 僚机固定血量 → 固定伤害(Boss 弹更痛),更耐打
                        float dmg = b.fromBoss ? 50 : 25;
                        eBullets.remove(i);
                        wg.hp -= dmg;
                        spark(b.x, b.y);
                        if (wg.hp <= 0) destroyWing(j);
                        break;
                    }
                }
            }
        }

        // Boss 激光必杀:碰到直接清空生命(僚机同样秒杀;护盾 / 大招期间编队免疫)
        if (state == ST_PLAYING && boss != null && boss.ultPhase == 2) {
            if (!wingInvuln()) {
                for (int j = wings.size() - 1; j >= 0; j--) {
                    Wing wg = wings.get(j);
                    if (Math.abs(wg.x - boss.ultX) < 38 * S + 20 * S && wg.y > boss.y) {
                        destroyWing(j);
                    }
                }
            }
            if (!playerInvuln()) {
                float halfW = 38 * S + player.hitR() * 0.6f;
                if (Math.abs(player.x - boss.ultX) < halfW && player.y > boss.y) {
                    playerHit(999999);
                }
            }
        }

        // 敌机撞机(普通敌机 20%~30%,Boss 机体 50%)
        if (state == ST_PLAYING && !playerInvuln()) {
            for (int j = enemies.size() - 1; j >= 0; j--) {
                Enemy e = enemies.get(j);
                if (e.dying) continue;   // Boss 已击败,爆炸动画期间的残骸不再伤人
                float rr = e.r * 0.7f + player.hitR() * 1.4f;
                if (dist2(e.x, e.y, player.x, player.y) < rr * rr) {
                    float dmg = HealthRules.damageBase(hpMax)
                            * (e.type == E_BOSS ? 0.5f : 0.20f + rnd.nextFloat() * 0.10f);
                    hurtEnemy(e, 6);
                    if (e.hp <= 0) killEnemy(j, e);
                    playerHit(dmg);
                    break;
                }
            }
        }

        // 道具拾取(坠机爆炸期间不拾取)
        for (int i = powerUps.size() - 1; i >= 0; i--) {
            PowerUp p = powerUps.get(i);
            float rr = 55 * S;
            if (playerDeathT <= 0 && dist2(p.x, p.y, player.x, player.y) < rr * rr) {
                powerUps.remove(i);
                applyPowerUp(p.kind);
            }
        }
    }

    private float comboMult() {
        if (comboCount >= 40) return 3f;
        if (comboCount >= 20) return 2f;
        if (comboCount >= 8) return 1.5f;
        return 1f;
    }

    private void killEnemy(int idx, Enemy e) {
        // Boss 死亡:进入 2.5 秒爆炸动画(不立即移除,动画结束由 finalizeBossDeath 结算)
        if (e.type == E_BOSS) {
            if (!e.dying) {
                e.dying = true;
                e.deathT = 2.5f;
                e.hp = 0;
                e.morphing = false;
                e.ultPhase = 0;
                bulletsToSparks();   // Boss 死亡:清空全屏敌方弹幕
                snd.play(SoundManager.EXPLODE, 1f);
            }
            return;
        }
        e.alive = false;
        enemies.remove(idx);

        kills++;
        comboCount++;
        if (comboCount > maxCombo) maxCombo = comboCount;
        comboTimer = 3.0f;

        long base;
        int color;
        switch (e.type) {
            case E_MED:
                base = 300;
                color = 0xFFFFA726;
                break;
            case E_LARGE:
                base = 800;
                color = 0xFFAB47BC;
                break;
            case E_BOSS:
                base = e.miniBoss ? 3000 + wave * 200L : 5000 + wave * 300L;
                color = 0xFFFF5252;
                break;
            case E_SWOOP:
                base = 150;
                color = 0xFF26C6DA;
                break;
            case E_DIVER:
                base = 220;
                color = 0xFFFFEE58;
                break;
            case E_SHIELD:
                base = 400;
                color = 0xFF00BFA5;
                break;
            case E_MINER:
                base = 350;
                color = 0xFFAFB42B;
                break;
            default:
                base = 100;
                color = 0xFFEF5350;
                break;
        }
        long sc = (long) (base * scoreMult * comboMult());
        score += sc;

        explosion(e.x, e.y, color, e.type == E_BOSS ? 60 : (e.type == E_LARGE ? 30 : 14),
                e.type == E_BOSS ? 2.6f : (e.type == E_LARGE ? 1.6f : 1f));
        textPop(e.x, e.y, "+" + sc, 0xFFFFF176);
        dropLoot(e);
        snd.play(SoundManager.EXPLODE, e.type == E_BOSS ? 1f : 0.65f);

        // Boss 死亡走 killEnemy 顶部 dying 分支 + finalizeBossDeath,这里只处理普通敌机
        // 保底掉落:本波待发的特殊道具,在击坠时陆续掉出
        if (skillDue && skillStock < SKILL_CAP) {
            skillDue = false;
            dropPowerUpKind(e.x, e.y - 40 * S, PU_SKILL);
        } else if (shieldDue) {
            shieldDue = false;
            dropPowerUpKind(e.x, e.y - 40 * S, PU_SHIELD);
        } else if (hDue) {
            hDue = false;
            dropPowerUpKind(e.x, e.y - 40 * S, PU_LIFE);
        } else if (diaDue) {
            diaDue = false;
            dropDiamonds(e.x, e.y);
        } else if (bombDue) {     // 炸弹保底:每 5~10 波其中一波必掉 1 个,一窗一个,不管当前库存
            bombDue = false;
            dropPowerUpKind(e.x, e.y - 40 * S, PU_BOMB);
        }
        float p = e.type == E_LARGE ? 0.45f : (e.type == E_MED ? 0.18f : 0.04f);
        if (rnd.nextFloat() < p) dropPowerUp(e.x, e.y);
        // 每波保底:临近清波若还没出过火力 / 僚机,强制掉落
        int remaining = toSpawn + enemies.size();
        if (waveP < 1 && remaining <= 4 && wave % 4 == 0) {   // P 保底:每 4 波必掉 1 个,其余波靠随机
            dropPowerUpKind(e.x, e.y - 30 * S, PU_WEAPON);
        } else if (waveW < 1 && remaining <= 2) {
            dropPowerUpKind(e.x, e.y - 30 * S, PU_WING);
        }
    }

    /**
     * 三级货币掉落:铜币=1 / 银币=10 / 金币=100。
     * 普通敌机:必掉铜币,50% 掉银币,30% 掉金币;Boss:必掉大量金币 + 铜银。
     */
    /** Boss 死亡结算:移除、计分、掉落,并把全场金币/道具吸向战机。 */
    private void finalizeBossDeath(Enemy e) {
        enemies.remove(e);
        if (boss == e) boss = null;
        kills++;
        comboCount++;
        if (comboCount > maxCombo) maxCombo = comboCount;
        comboTimer = 3.0f;
        long base = e.miniBoss ? 3000 + wave * 200L : 5000 + wave * 300L;
        long sc = (long) (base * scoreMult * comboMult());
        score += sc;
        textPop(e.x, e.y, "+" + sc, 0xFFFFF176);
        explosion(e.x, e.y, 0xFFFFA726, 80, 3.0f);
        snd.play(SoundManager.EXPLODE, 1f);
        snd.vibrate(400);
        dropPowerUpKind(e.x - 90 * S, e.y, PU_WEAPON);
        dropPowerUpKind(e.x + 90 * S, e.y, PU_BOMB);
        dropPowerUpKind(e.x, e.y - 50 * S, PU_WING);
        dropPowerUp(e.x, e.y + 60 * S);
        if (skillStock < SKILL_CAP && rnd.nextFloat() < 0.25f) dropPowerUpKind(e.x, e.y - 80 * S, PU_SKILL);   // 任意 Boss:25% 掉 S(满 5 不掉)
        if (!e.miniBoss && rnd.nextFloat() < 0.30f) {                                 // 大 Boss:额外 30% 掉炸弹
            dropPowerUpKind(e.x + 40 * S, e.y - 30 * S, PU_BOMB);
        }
        dropLoot(e);
        for (int i = 0; i < coins.size(); i++) {
            Coin c = coins.get(i);
            c.magnetized = true;
            if (c.homeSpeed < 600 * S) c.homeSpeed = 600 * S;
        }
        for (int i = 0; i < powerUps.size(); i++) {
            PowerUp p = powerUps.get(i);
            p.magnetized = true;
            if (p.homeSpeed < 520 * S) p.homeSpeed = 520 * S;
        }
        postBossWait = 4f;   // 等金币/道具吸入(最多 4 秒)再推进/进补给站
    }

    private void dropLoot(Enemy e) {
        int copper, silver = 0, gold = 0;
        switch (e.type) {
            case E_MED:
                copper = 5 + rnd.nextInt(3);
                if (rnd.nextFloat() < 0.6f) silver = 1 + rnd.nextInt(3);
                if (rnd.nextFloat() < 0.38f) gold = 1 + rnd.nextInt(2);
                break;
            case E_LARGE:
                copper = 8 + rnd.nextInt(4);
                if (rnd.nextFloat() < 0.62f) silver = 2 + rnd.nextInt(3);
                if (rnd.nextFloat() < 0.42f) gold = 1 + rnd.nextInt(2);
                break;
            case E_BOSS:
                if (e.miniBoss) {
                    copper = 8 + rnd.nextInt(4);
                    silver = 4 + rnd.nextInt(3);
                    gold = 4 + rnd.nextInt(3);      // 小 Boss 必掉金币(略少)
                } else {
                    copper = 12 + rnd.nextInt(5);
                    silver = 6 + rnd.nextInt(4);
                    gold = 8 + rnd.nextInt(5);      // 大 Boss 必掉大量金币
                }
                break;
            case E_DIVER:
                copper = 4 + rnd.nextInt(2);
                if (rnd.nextFloat() < 0.58f) silver = 1 + rnd.nextInt(2);
                if (rnd.nextFloat() < 0.36f) gold = 1;
                break;
            case E_SHIELD:
            case E_MINER:
                copper = 6 + rnd.nextInt(3);
                if (rnd.nextFloat() < 0.6f) silver = 1 + rnd.nextInt(2);
                if (rnd.nextFloat() < 0.38f) gold = 1;
                break;
            default: // 小型机 / 编队机
                copper = 3 + rnd.nextInt(2);
                if (rnd.nextFloat() < 0.55f) silver = 1;
                if (rnd.nextFloat() < 0.35f) gold = 1;
                break;
        }
        dropCoinBurst(e.x, e.y, copper, 1);
        dropCoinBurst(e.x, e.y, silver, 10);
        dropCoinBurst(e.x, e.y, gold, 100);
    }

    /** 金币入账(难度系数 + 40 波后额外加成,缓解后期补给站消耗)。 */
    private void gainCoins(int value) {
        float lateMul = wave > 40 ? 1.8f : 1f;
        coinCarry += value * coinGainMult * lateMul;
        long g = (long) coinCarry;
        coinCarry -= g;
        runCoins += g;
        pendingBank += g;
    }

    private void dropCoinBurst(float x, float y, int n, int value) {
        for (int i = 0; i < n; i++) {
            // 屏上钱币太多时直接入账,不再生成实体
            if (coins.size() >= 170) {
                gainCoins(value);
                continue;
            }
            Coin c = new Coin();
            c.x = x;
            c.y = y;
            double a = rnd.nextDouble() * Math.PI * 2;
            float v = (60 + rnd.nextFloat() * 200) * S;
            c.vx = (float) Math.cos(a) * v;
            c.vy = (float) Math.sin(a) * v - 80 * S;
            c.value = value;
            coins.add(c);
        }
    }

    /** 钻石掉落:一颗钻石宝石,价值 5~15(每 5~8 波保底)。 */
    private void dropDiamonds(float x, float y) {
        Coin c = new Coin();
        c.x = x;
        c.y = y;
        double a = rnd.nextDouble() * Math.PI * 2;
        float v = (50 + rnd.nextFloat() * 120) * S;
        c.vx = (float) Math.cos(a) * v;
        c.vy = (float) Math.sin(a) * v - 80 * S;
        c.diamond = true;
        c.value = 10 + rnd.nextInt(11);   // 10~20
        coins.add(c);
    }

    private void dropPowerUp(float x, float y) {
        // 随机掉落不再产出炸弹(炸弹改为每 5~10 波保底 + Boss + 补给站)
        float roll = rnd.nextFloat();
        int kind;
        if (roll < 0.36f) kind = PU_WEAPON;        // P 占比再次下调(0.52→0.44→0.36)
        else if (roll < 0.74f) kind = PU_WING;     // W(0.38)
        else kind = PU_LIFE;                         // H(0.26)
        dropPowerUpKind(x, y, kind);
    }

    private void dropPowerUpKind(float x, float y, int kind) {
        if (kind == PU_WING && waveW >= 2) kind = PU_WEAPON;   // 每波僚机至多 2 个
        if (kind == PU_WING) waveW++;
        if (kind == PU_WEAPON) waveP++;
        PowerUp p = new PowerUp();
        p.x = x;
        p.y = y;
        p.vy = 150 * S;
        p.kind = kind;
        powerUps.add(p);
    }

    private void applyPowerUp(int kind) {
        snd.play(SoundManager.POWERUP);
        score += (long) (50 * scoreMult);
        switch (kind) {
            case PU_WEAPON:
                if (weapon < MAX_WEAPON) {
                    weapon++;
                    textPop(player.x, player.y - 70 * S, t(R.string.pop_fire_up), 0xFF40C4FF);
                } else {
                    overdriveT = 6f;    // 满级再捡:6 秒暴走
                    textPop(player.x, player.y - 90 * S, t(R.string.pop_overdrive), 0xFFFFD740);
                    snd.play(SoundManager.WARNING, 0.7f);
                }
                break;
            case PU_WING:
                wingStock += 2;   // 无上限,可无限堆叠
                textPop(player.x, player.y - 70 * S, t(R.string.pop_wing), 0xFF4DD0E1);
                deployWingmen();
                break;
            case PU_SKILL:
                if (skillStock < SKILL_CAP) {
                    skillStock++;
                    textPop(player.x, player.y - 70 * S, t(R.string.pop_skill), 0xFFE040FB);
                } else {
                    score += (long) (450 * scoreMult);
                    textPop(player.x, player.y - 70 * S, "+500", 0xFFFFF176);
                }
                break;
            case PU_BOMB:
                bombs++;   // 无限囤积
                textPop(player.x, player.y - 70 * S, t(R.string.pop_bomb), 0xFFFFA726);
                break;
            case PU_SHIELD:
                shieldT = 6f;   // 护盾:6 秒无敌
                textPop(player.x, player.y - 70 * S, t(R.string.pop_shield), 0xFF40C4FF);
                snd.play(SoundManager.WARNING, 0.5f);
                break;
            default:
                if (hp < hpMax) {
                    float heal = hpMax * 0.4f;
                    hp = Math.min(hpMax, hp + heal);
                    textPop(player.x, player.y - 70 * S, t(R.string.pop_repair, (int) heal), 0xFF00E676);
                } else {
                    score += (long) (950 * scoreMult);
                    textPop(player.x, player.y - 70 * S, "+1000", 0xFFFFF176);
                }
                break;
        }
    }

    private void playerHit(float dmg) {
        comboCount = 0;
        comboTimer = 0;
        hp -= dmg;
        weapon = Math.max(weaponFloor, weapon - 1);   // 受伤降火力,但不低于初始火力等级
        explosion(player.x, player.y, 0xFF4FC3F7, 26, 1.5f);
        snd.play(SoundManager.EXPLODE);
        snd.vibrate(180);
        shakeTimer = 0.35f;
        if (hp <= 0) {
            hp = 0;
            playerExplode();                    // 大爆炸 + 升腾浓烟收尾
            explodeWings();                     // 主机阵亡,僚机全部殉爆并扣除库存
            snd.vibrate(350);
            playerDeathT = 1.5f;                // 播爆炸动画 + 留出烟散去的收尾,再弹复活/结算
            return;
        }
        player.invincible = 2.0f;               // 2 秒无敌
        clearBulletsNear(player.x, player.y, 300 * S);   // 只清除附近弹幕
    }

    /** 战机被击坠的大爆炸 + 升腾浓烟(爆炸过程 + 烟逐渐散去的收尾)。 */
    private void playerExplode() {
        explosion(player.x, player.y, 0xFF4FC3F7, 54, 2.7f);   // 主爆(蓝白)
        explosion(player.x, player.y, 0xFFFFB74D, 30, 1.9f);   // 橙色火球叠加
        shakeTimer = 0.5f;
        flashTimer = 0.25f;
        // 升腾浓烟:寿命长、缓慢上飘并扩散 → 逐渐散去的"爆炸结果"
        for (int i = 0; i < 16; i++) {
            Particle p = new Particle();
            p.kind = P_SMOKE;
            p.x = player.x + (rnd.nextFloat() - 0.5f) * 64 * S;
            p.y = player.y + (rnd.nextFloat() - 0.5f) * 54 * S;
            p.vx = (rnd.nextFloat() - 0.5f) * 44 * S;
            p.vy = -(18 + rnd.nextFloat() * 52) * S;            // 向上飘
            p.maxLife = p.life = 1.3f + rnd.nextFloat() * 0.9f;
            p.size = (20 + rnd.nextFloat() * 22) * S;
            p.color = (i % 3 == 0) ? 0xFF37474F : 0xFF546E7A;
            particles.add(p);
        }
    }

    /** 清除指定范围内的敌方弹幕(受击保护,不再全屏清空)。 */
    private void clearBulletsNear(float cx, float cy, float radius) {
        float r2 = radius * radius;
        for (int i = eBullets.size() - 1; i >= 0; i--) {
            Bullet b = eBullets.get(i);
            if (dist2(b.x, b.y, cx, cy) < r2) {
                spark(b.x, b.y);
                eBullets.remove(i);
            }
        }
    }

    private void doRevive() {
        long cost = REVIVE_COSTS[revivesUsed];
        if (Prefs.getDiamonds(getContext()) < cost) return;
        Prefs.addDiamonds(getContext(), -cost);
        revivesUsed++;
        hp = hpMax;
        // 复活在初始位置(屏幕底部中央),不在死亡点
        player.x = W / 2f;
        player.y = H - 220 * S;
        player.bank = 0;
        player.invincible = 3f;
        bulletsToSparks();
        deployWingmen();   // 用剩余库存重新部署僚机
        textPop(player.x, player.y - 80 * S, t(R.string.pop_revive), 0xFF00E676);
        snd.play(SoundManager.POWERUP);
        state = ST_PLAYING;
        movePid = -1;
        persistGame();   // 钻石已扣,立即记下复活次数
    }

    private void bulletsToSparks() {
        for (int i = 0; i < eBullets.size(); i++) {
            Bullet b = eBullets.get(i);
            spark(b.x, b.y);
        }
        eBullets.clear();
    }

    private static final float BOMB_COOLDOWN = 5f;

    private void doBomb() {
        if (bombs <= 0 || bombCooldown > 0 || state != ST_PLAYING) return;
        if (boss != null && (boss.entering || boss.morphing)) return;   // Boss 进场 / 二阶段变身期间炸弹不可用
        bombs--;
        bombCooldown = BOMB_COOLDOWN;
        flashTimer = 0.3f;
        shakeTimer = 0.45f;
        bombRingT = 0;
        snd.play(SoundManager.BOMB);
        snd.vibrate(260);
        bulletsToSparks();   // 清空全部敌方弹幕
        // 炸弹威力随波数衰减(波数越高难度越大),受"炸弹威力"强化加成
        float decay = Math.max(0.45f, 1f - (wave - 1) * 0.012f) * bombPowMult;
        for (int j = enemies.size() - 1; j >= 0; j--) {
            Enemy e = enemies.get(j);
            if (e.type == E_BOSS) {
                float dmg = e.maxHp * (0.60f + rnd.nextFloat() * 0.15f) * decay;
                e.hp -= dmg;
                e.hitFlash = 0.2f;
                textPop(e.x, e.y - e.r * 0.5f, "-" + (int) dmg, 0xFFFF8A80);
            } else {
                hurtEnemy(e, 100 * decay);
            }
            explosion(e.x, e.y, 0xFFFFA726, 5, 0.8f);
            if (e.hp <= 0) killEnemy(j, e);
        }
    }

    private void gameOver() {
        state = ST_GAMEOVER;
        long best = Prefs.getBestScore(getContext());
        newRecord = score > best;
        Prefs.addScore(getContext(), score, wave);
        Prefs.clearSave(getContext());
        Prefs.resetUpgrades(getContext());   // 本局结束,强化随之归零
        flushCoins();
        snd.play(SoundManager.GAMEOVER);
        snd.vibrate(420);
        explosion(player.x, player.y, 0xFF4FC3F7, 50, 2.4f);
    }

    // ---- 粒子 ----

    private void explosion(float x, float y, int color, int count, float scale) {
        boolean room = particles.size() < 420;
        int n = room ? count : count / 3;
        for (int i = 0; i < n; i++) {
            Particle p = new Particle();
            p.kind = P_DEBRIS;
            p.x = x;
            p.y = y;
            double a = rnd.nextDouble() * Math.PI * 2;
            float v = (60 + rnd.nextFloat() * 320) * S * scale;
            p.vx = (float) Math.cos(a) * v;
            p.vy = (float) Math.sin(a) * v;
            p.maxLife = p.life = 0.35f + rnd.nextFloat() * 0.45f;
            p.size = (3 + rnd.nextFloat() * 6) * S * scale;
            p.color = i % 3 == 0 ? 0xFFFFF176 : color;
            particles.add(p);
        }
        // 烟雾
        if (room) {
            for (int i = 0; i < n / 3; i++) {
                Particle p = new Particle();
                p.kind = P_SMOKE;
                p.x = x + (rnd.nextFloat() - 0.5f) * 30 * S * scale;
                p.y = y + (rnd.nextFloat() - 0.5f) * 30 * S * scale;
                p.vx = (rnd.nextFloat() - 0.5f) * 50 * S;
                p.vy = (rnd.nextFloat() - 0.5f) * 50 * S;
                p.maxLife = p.life = 0.7f + rnd.nextFloat() * 0.5f;
                p.size = (14 + rnd.nextFloat() * 14) * S * scale;
                p.color = 0xFF546E7A;
                particles.add(p);
            }
        }
        // 闪光
        Particle f = new Particle();
        f.kind = P_FLASH;
        f.x = x;
        f.y = y;
        f.maxLife = f.life = 0.16f;
        f.size = 52 * S * scale;
        f.color = 0xFFFFFFFF;
        particles.add(f);
        // 冲击环
        Particle r = new Particle();
        r.kind = P_RING;
        r.x = x;
        r.y = y;
        r.maxLife = r.life = 0.35f;
        r.size = 110 * S * scale;
        r.color = color;
        particles.add(r);
    }

    /** 护盾吸收敌弹时的小波纹(扩散环)+ 火花。 */
    private void shieldRipple(float x, float y) {
        if (particles.size() > 430) return;
        Particle r = new Particle();
        r.kind = P_RING;
        r.x = x;
        r.y = y;
        r.maxLife = r.life = 0.22f;
        r.size = 22 * S;
        r.color = 0xFF40C4FF;   // 护盾蓝
        particles.add(r);
        Particle f = new Particle();
        f.kind = P_FLASH;
        f.x = x;
        f.y = y;
        f.maxLife = f.life = 0.1f;
        f.size = 14 * S;
        f.color = 0xFF80D8FF;
        particles.add(f);
    }

    private void spark(float x, float y) {
        if (particles.size() > 440) return;
        for (int i = 0; i < 3; i++) {
            Particle p = new Particle();
            p.kind = P_DEBRIS;
            p.x = x;
            p.y = y;
            double a = rnd.nextDouble() * Math.PI * 2;
            float v = (40 + rnd.nextFloat() * 120) * S;
            p.vx = (float) Math.cos(a) * v;
            p.vy = (float) Math.sin(a) * v;
            p.maxLife = p.life = 0.18f + rnd.nextFloat() * 0.15f;
            p.size = (2 + rnd.nextFloat() * 3) * S;
            p.color = 0xFFB3E5FC;
            particles.add(p);
        }
    }

    private void textPop(float x, float y, String text, int color) {
        Particle p = new Particle();
        p.kind = P_TEXT;
        p.x = x;
        p.y = y;
        p.vy = -90 * S;
        p.maxLife = p.life = 0.9f;
        p.size = 30 * S;
        p.color = color;
        p.text = text;
        particles.add(p);
    }

    private static float dist2(float x1, float y1, float x2, float y2) {
        float dx = x1 - x2, dy = y1 - y2;
        return dx * dx + dy * dy;
    }

    // ================= 实体类 =================

    private class Player {
        float x, y;
        float invincible;
        float fireTimer;
        float missileTimer;
        float muzzle;
        float bank;        // -1..1 倾斜

        float hitR() {
            return 14 * S;
        }
    }

    private class Bullet {
        float x, y, vx, vy, r;
        int kind;        // 敌弹:1红 2品红 3青 4地雷;我方:0
        int dmg = 1;
        float dmgMul = 1f;   // 伤害倍率(大招 2x / 暴走 1.5x)
        int pierce;      // 贯穿次数(湮灭者波动炮);FULL_PIERCE 表示完全贯穿
        int tint;        // 我方子弹专属配色(0=用战机配色,非 0=僚机自身配色)
        float life;      // 地雷引信
        boolean fromBoss;
        boolean bounce;  // 弹球:碰屏幕边缘反弹
        int bounceLeft;  // 剩余反弹次数
        boolean orb;     // 我方:true=圆形弹体(雷霆/轰炸机),false=矩形长条
        Enemy lastHit;
        boolean homing;  // 苍隼羽刃大招:自动追踪敌机
        boolean dart;    // 羽刃外形(自定义绘制)
        Enemy homeTarget;
    }

    private class Missile {
        float x, y;
        float vx, vy;       // 单位方向
        float speed = 760 * GameWorld.this.S;
        float smoke;
        boolean dead;
        Enemy target;
        float skillDmg;     // >0 = 技能导弹直击伤害(堡垒·饱和轰炸 = 5x 普通弹);0 = 普通导弹走默认

        void update(float dt) {
            if (target == null || !target.alive) {
                target = nearestEnemy(x, y);
            }
            if (target != null) {
                double want = Math.atan2(target.y - y, target.x - x);
                double cur = Math.atan2(vy, vx);
                double diff = want - cur;
                while (diff > Math.PI) diff -= Math.PI * 2;
                while (diff < -Math.PI) diff += Math.PI * 2;
                double maxTurn = 5.2 * dt;
                if (diff > maxTurn) diff = maxTurn;
                if (diff < -maxTurn) diff = -maxTurn;
                double na = cur + diff;
                vx = (float) Math.cos(na);
                vy = (float) Math.sin(na);
            }
            x += vx * speed * dt;
            y += vy * speed * dt;
            smoke -= dt;
            if (smoke <= 0 && particles.size() < 430) {
                smoke = 0.035f;
                Particle p = new Particle();
                p.kind = P_SMOKE;
                p.x = x - vx * 14 * S;
                p.y = y - vy * 14 * S;
                p.vx = 0;
                p.vy = 0;
                p.maxLife = p.life = 0.3f;
                p.size = 7 * S;
                p.color = 0xFF90A4AE;
                particles.add(p);
            }
        }
    }

    private class Coin {
        float x, y, vx, vy, t;
        int value = 1;
        boolean diamond;        // true=钻石宝石(入钻石库),false=金币
        boolean magnetized;     // 一旦进入磁吸范围即锁定
        float homeSpeed;

        void update(float dt) {
            t += dt;
            if (playerDeathT > 0) {       // 坠机爆炸期间:金币只自然下落,不磁吸、不被吸取
                vx *= Math.pow(0.25, dt);
                vy += (215 * S - vy) * Math.min(1, dt * 2.2f);
                x += vx * dt;
                y += vy * dt;
                return;
            }
            if (!magnetized && dist2(x, y, player.x, player.y) < magnetR * magnetR) {
                magnetized = true;
                homeSpeed = 520 * S;
            }
            if (magnetized) {
                // 锁定后直线追踪玩家当前位置,持续加速,步长截断防过冲——必定收到
                homeSpeed += 2800 * S * dt;
                float d = (float) Math.sqrt(dist2(x, y, player.x, player.y)) + 0.001f;
                float step = Math.min(homeSpeed * dt, d);
                x += (player.x - x) / d * step;
                y += (player.y - y) / d * step;
            } else {
                // 金币:微快下落,不反弹,掉出屏幕即消失
                vx *= Math.pow(0.25, dt);
                vy += (215 * S - vy) * Math.min(1, dt * 2.2f);
                x += vx * dt;
                y += vy * dt;
            }
        }
    }

    private class PowerUp {
        float x, y, vx, vy, t;
        int kind;
        boolean magnetized;
        float homeSpeed;
    }

    private class Particle {
        int kind;
        float x, y, vx, vy, life, maxLife, size;
        int color;
        String text;
    }

    private class Nebula {
        float x, y, r, vy;
        RadialGradient shader;
    }

    private class Planet {
        float x, y, r, vy;
        RadialGradient shader;
        int ringColor;
    }

    private class Enemy {
        int type;
        float x, y, vy, r;
        float baseX, baseY, swayAmp, swayW, t;
        float hp, maxHp;
        float shield, maxShield;   // 护盾机
        float hvx;                 // 布雷机横向速度
        float fireTimer;
        float hitFlash;
        boolean alive = true;
        // Boss
        boolean entering;
        float enterWarnT;         // 入场第二声警告倒计时(第一声后 1.65s)
        float attackDelayT;       // 第二声响完后再等 0.6s 才开打
        boolean enraged;          // 大 Boss 第一管血打空 = 二阶段
        boolean miniBoss;         // 每 5 波小 Boss(一管血);每 10 波大 Boss(两管血)
        int pattern;
        float patternTimer;
        float spiralA;
        float moveT;        // 入场完成后从 0 开始计,保证从屏幕中间平滑起步
        float ultTimer;     // 距下次必杀
        int ultPhase;       // 0 无 1 蓄力警示 2 激光发射
        float ultT;
        float ultX;         // 激光锁定的 x
        int variant;        // Boss 外形(0 魔翼 1 蝠翼 2 甲虫)
        String bossName;    // Boss 名号
        boolean dying;      // 死亡爆炸动画中(2.5s)
        float deathT;
        boolean morphing;   // 二阶段变身动画中(1.5~3s)
        float morphT, morphDur, morphScale = 1f;
        // 编队(贝塞尔路径)
        float p0x, p0y, p1x, p1y, p2x, p2y;
        float swoopDur;
        boolean swoopFired;
        // 冲撞机
        int mode;
        float aimTimer;
        float dashVx, dashVy;

        boolean gone() {
            if (type == E_SWOOP) return t > swoopDur;
            if (type == E_BOSS) return false;
            return y > H + 130 * S || x < -220 * S || x > W + 220 * S;
        }

        void update(float dt) {
            t += dt;
            if (hitFlash > 0) hitFlash -= dt;
            if (type == E_BOSS) {
                updateBoss(dt);
                return;
            }
            if (type == E_SWOOP) {
                float k = t / swoopDur;
                if (k < 0) return;     // 编队延迟入场
                if (k > 1) k = 1;
                float ik = 1 - k;
                x = ik * ik * p0x + 2 * ik * k * p1x + k * k * p2x;
                y = ik * ik * p0y + 2 * ik * k * p1y + k * k * p2y;
                if (!swoopFired && k > 0.42f && k < 0.55f) {
                    swoopFired = true;
                    aimed(330 * S * spdMult * waveBvMul(), 3);
                }
                return;
            }
            if (type == E_MINER) {
                x += hvx * dt;
                y = baseY + (float) Math.sin(t * 2.2) * 18 * S;
                fireTimer -= dt;
                if (fireTimer <= 0 && x > 50 * S && x < W - 50 * S) {
                    fireTimer = 1.5f / rateMult;
                    Bullet m = new Bullet();
                    m.x = x;
                    m.y = y + r * 0.55f;
                    m.vx = 0;
                    m.vy = 60 * S;
                    m.r = 15 * S;
                    m.kind = 4;
                    m.fromBoss = true;   // 地雷伤害按高额档计算
                    m.life = 6f;
                    eBullets.add(m);
                }
                return;
            }
            if (type == E_SHIELD) {
                y += vy * dt;
                fireTimer -= dt;
                if (fireTimer <= 0 && y > 30 * S && y < H * 0.7f) {
                    fireTimer = 1.8f / rateMult;
                    float bv = 330 * S * spdMult * waveBvMul();
                    double base = Math.atan2(player.y - y, player.x - x);
                    for (int k = 0; k < 2; k++) {
                        double a = base + (k == 0 ? -0.1 : 0.1);
                        addEBullet(x, y + r * 0.4f,
                                (float) (Math.cos(a) * bv), (float) (Math.sin(a) * bv), 2);
                    }
                }
                return;
            }
            if (type == E_DIVER) {
                if (mode == 0) {
                    y += vy * dt;
                    if (y >= H * 0.20f) {
                        mode = 1;
                        aimTimer = 0.5f;
                    }
                } else if (mode == 1) {
                    aimTimer -= dt;
                    if (aimTimer <= 0) {
                        mode = 2;
                        double a = Math.atan2(player.y - y, player.x - x);
                        float sp = 850 * S * spdMult;
                        dashVx = (float) Math.cos(a) * sp;
                        dashVy = (float) Math.sin(a) * sp;
                        snd.play(SoundManager.MISSILE, 0.5f);
                    }
                } else {
                    x += dashVx * dt;
                    y += dashVy * dt;
                }
                return;
            }

            y += vy * dt;
            if (swayAmp > 0) {
                x = baseX + (float) Math.sin(t * swayW) * swayAmp;
                if (x < r) x = r;
                if (x > W - r) x = W - r;
            }
            fireTimer -= dt;
            if (fireTimer <= 0 && y > 30 * S && y < H * 0.75f) {
                fire();
            }
        }

        void fire() {
            float bv = 320 * S * spdMult * waveBvMul();
            if (type == E_SMALL) {
                if (wave >= 3) {
                    aimed(bv * 1.05f, 2);
                }
                fireTimer = (2.5f + rnd.nextFloat() * 2f) / rateMult;
            } else if (type == E_MED) {
                aimed(bv, 1);
                fireTimer = (1.5f + rnd.nextFloat() * 0.7f) / rateMult;
            } else if (type == E_LARGE) {
                double base = Math.atan2(player.y - y, player.x - x);
                for (int k = -1; k <= 1; k++) {
                    double a = base + k * 0.32;
                    addEBullet(x, y + r * 0.5f,
                            (float) Math.cos(a) * bv, (float) Math.sin(a) * bv, 1);
                }
                fireTimer = (2.0f + rnd.nextFloat() * 0.6f) / rateMult;
            }
        }

        void aimed(float speed, int kind) {
            double a = Math.atan2(player.y - y, player.x - x);
            addEBullet(x, y + r * 0.4f,
                    (float) Math.cos(a) * speed, (float) Math.sin(a) * speed, kind);
        }

        void updateBoss(float dt) {
            // 入场第二声警告(独立计时,第一声后 1.65s);响完即启动 0.8s 开打倒计时
            if (enterWarnT > 0) {
                enterWarnT -= dt;
                if (enterWarnT <= 0) {
                    snd.play(SoundManager.WARNING);   // 第二声
                    attackDelayT = 0.8f;              // 第二声响完再过 0.8s 才开打
                }
            }
            // 死亡爆炸动画:连环爆炸,期间不行动,结束才结算
            if (dying) {
                deathT -= dt;
                fireTimer -= dt;
                if (fireTimer <= 0) {
                    fireTimer = 0.16f;
                    float ex = x + (rnd.nextFloat() - 0.5f) * r * 1.6f;
                    float ey = y + (rnd.nextFloat() - 0.5f) * r * 1.3f;
                    int col = rnd.nextBoolean() ? 0xFFFFA726 : 0xFFFF5252;
                    explosion(ex, ey, col, 14, 1.5f);
                    snd.play(SoundManager.EXPLODE, 0.5f);
                }
                if (deathT <= 0) finalizeBossDeath(this);
                return;
            }
            if (entering) {
                // 下移到位后停在 bossY(),保持无敌/不开火;第二声警告(见上方独立计时)响完再过 0.6s 才开打
                if (y < bossY()) {
                    y += 150 * S * dt;
                    if (y > bossY()) y = bossY();
                }
                if (enterWarnT <= 0 && attackDelayT > 0) {
                    attackDelayT -= dt;
                    if (attackDelayT <= 0) {
                        entering = false;                  // 开始攻击
                        patternTimer = 0;
                        pattern = 0;
                        moveT = 0;          // 从中间平滑起步,不瞬移
                        ultTimer = 12f + rnd.nextFloat() * 6f;   // 开打前 12 秒绝不放大招
                    }
                }
                return;
            }
            // 大 Boss:第一管血打空 → 二阶段变身(小 Boss 无二阶段)
            if (!miniBoss && !enraged && hp <= maxHp * 0.5f) {
                enraged = true;
                morphing = true;
                morphDur = morphT = 1.5f + rnd.nextFloat() * 1.5f;   // 1.5~3 秒
                // 锁血进入二阶段;但若被炸弹一击打穿一阶段,允许溢出伤害带入二阶段(最多扣 10% 总血,避免一炸跳过二阶段)
                hp = Math.max(maxHp * 0.40f, hp);
                enrageFlash = 1.2f;
                explosion(x, y, 0xFFFF1744, 36, 2.0f);
                shakeTimer = 0.5f;
                bulletsToSparks();          // 进二阶段:清空屏幕敌方弹幕
                snd.play(SoundManager.WARNING);
                snd.vibrate(260);
                dropPowerUpKind(x - 60 * S, y, PU_SHIELD);   // 第一管血打空:必掉 D + P
                dropPowerUpKind(x + 60 * S, y, PU_WEAPON);
            }
            // 变身动画:回到屏幕中央初始位置 + 体型脉冲 + 我方停火(holdFire)
            if (morphing) {
                morphT -= dt;
                x += (W / 2f - x) * Math.min(1f, dt * 4f);
                y += (bossY() - y) * Math.min(1f, dt * 4f);
                float prog = 1f - morphT / morphDur;   // 0→1
                morphScale = 1f + 0.28f * (float) Math.sin(prog * Math.PI)
                        + 0.10f * (float) Math.sin(gameTime * 28);
                fireTimer -= dt;
                if (fireTimer <= 0) {
                    fireTimer = 0.18f;
                    explosion(x + (rnd.nextFloat() - 0.5f) * r,
                            y + (rnd.nextFloat() - 0.5f) * r, 0xFFFF5252, 10, 1.3f);
                }
                if (morphT <= 0) {
                    morphing = false;
                    morphScale = 1f;
                    patternTimer = 0;
                    moveT = 0;              // 从中央重新开始游弋
                    fireTimer = 0.4f;
                }
                return;
            }
            float spd = enraged ? 1.15f : 1f;

            // ---- 必杀技:贯穿激光(碰到直接清空生命) ----
            if (ultPhase == 1) {            // 蓄力警示,悬停
                ultT -= dt;
                if (ultT <= 0) {
                    ultPhase = 2;
                    ultT = 1.5f;
                    ultX = x;
                    snd.play(SoundManager.BOMB, 0.9f);
                }
                return;
            }
            if (ultPhase == 2) {            // 激光发射中,悬停
                ultT -= dt;
                if (ultT <= 0) {
                    ultPhase = 0;
                    // 后续大招间隔随机,不固定节奏
                    ultTimer = enraged ? 7f + rnd.nextFloat() * 6f : 10f + rnd.nextFloat() * 8f;
                }
                return;
            }
            ultTimer -= dt;
            if (ultTimer <= 0) {
                ultPhase = 1;
                ultT = 1.2f;
                snd.play(SoundManager.WARNING);
            }

            // 攻击阶段:左右 + 上下游弋
            moveT += dt;
            x = baseX + (float) Math.sin(moveT * 0.55 * spd) * W * 0.28f;
            y = bossY() + (float) Math.sin(moveT * 0.9 * spd) * 55 * S;

            // 每个 Boss 用各自外形的专属弹幕组合(轮换)
            int[] rot = BOSS_PATTERNS[variant];
            patternTimer += dt;
            float cycle = miniBoss ? 7f : (enraged ? 4.6f : 6.5f);
            if (patternTimer > cycle) {
                patternTimer = 0;
                pattern = (pattern + 1) % rot.length;
                fireTimer = 0.5f;
            }
            int pat = rot[pattern % rot.length];

            fireTimer -= dt;
            float bv = 270 * S * spdMult * (enraged ? 1.12f : 1f) * waveBvMul()
                    * (miniBoss ? 0.9f : 1f);
            switch (pat) {
                case 0: // 环形爆发
                    if (fireTimer <= 0) {
                        fireTimer = (enraged ? 0.95f : 1.15f) / rateMult;
                        int n = 22 + wave / 2;
                        for (int i = 0; i < n; i++) {
                            double a = Math.PI * 2 * i / n + t * 0.3;
                            addEBullet(x, y, (float) Math.cos(a) * bv,
                                    (float) Math.sin(a) * bv, 1, true);
                        }
                    }
                    break;
                case 1: // 双臂螺旋
                    if (fireTimer <= 0) {
                        fireTimer = 0.07f;
                        spiralA += 0.26f;
                        for (int arm = 0; arm < 2; arm++) {
                            double a = spiralA + arm * Math.PI;
                            addEBullet(x, y, (float) Math.cos(a) * bv * 0.92f,
                                    (float) Math.sin(a) * bv * 0.92f, 3, true);
                        }
                    }
                    break;
                case 2: // 瞄准扇形
                    if (fireTimer <= 0) {
                        fireTimer = (enraged ? 0.7f : 0.9f) / rateMult;
                        double base = Math.atan2(player.y - y, player.x - x);
                        for (int k = -3; k <= 3; k++) {
                            double a = base + k * 0.16;
                            addEBullet(x, y, (float) Math.cos(a) * bv * 1.25f,
                                    (float) Math.sin(a) * bv * 1.25f, 2, true);
                        }
                    }
                    break;
                case 3: // 弹雨
                    if (fireTimer <= 0) {
                        fireTimer = 0.07f;
                        float bx = x + (rnd.nextFloat() - 0.5f) * r * 2.2f;
                        addEBullet(bx, y + r * 0.4f,
                                (rnd.nextFloat() - 0.5f) * 60 * S,
                                bv * (1.05f + rnd.nextFloat() * 0.4f), 1, true);
                    }
                    break;
                case 4: // 弹球:斜向发射,碰屏幕边缘反弹
                    if (fireTimer <= 0) {
                        fireTimer = 0.5f / rateMult;
                        for (int k = -2; k <= 2; k++) {
                            double a = Math.PI / 2 + k * 0.34;
                            Bullet b = new Bullet();
                            b.x = x;
                            b.y = y + r * 0.4f;
                            b.vx = (float) Math.cos(a) * bv * 0.8f;
                            b.vy = (float) Math.sin(a) * bv * 0.8f;
                            b.r = 11 * S;
                            b.kind = 3;
                            b.fromBoss = true;
                            b.bounce = true;
                            b.bounceLeft = 4;
                            eBullets.add(b);
                        }
                    }
                    break;
                case 5: // 十字旋转
                    if (fireTimer <= 0) {
                        fireTimer = 0.11f;
                        spiralA += 0.18f;
                        for (int arm = 0; arm < 4; arm++) {
                            double a = spiralA + arm * Math.PI / 2;
                            addEBullet(x, y, (float) Math.cos(a) * bv,
                                    (float) Math.sin(a) * bv, 2, true);
                        }
                    }
                    break;
                default: // 狂暴专属:正反双螺旋
                    if (fireTimer <= 0) {
                        fireTimer = 0.08f;
                        spiralA += 0.3f;
                        for (int arm = 0; arm < 2; arm++) {
                            double a1 = spiralA + arm * Math.PI;
                            double a2 = -spiralA + arm * Math.PI + Math.PI / 2;
                            addEBullet(x, y, (float) Math.cos(a1) * bv * 0.9f,
                                    (float) Math.sin(a1) * bv * 0.9f, 3, true);
                            addEBullet(x, y, (float) Math.cos(a2) * bv * 0.8f,
                                    (float) Math.sin(a2) * bv * 0.8f, 2, true);
                        }
                    }
                    break;
            }
        }
    }

    // ================= 输入 =================

    public void pointerDown(int pid, float x, float y) {
        synchronized (lock) {
            if (!inited) return;
            if (state == ST_PLAYING) {
                if (pauseBtn.contains(x, y)) {
                    state = ST_PAUSED;
                    snd.play(SoundManager.CLICK);
                } else if (bombBtn.contains(x, y)) {
                    pendingBomb = true;
                } else if (skillBtn.contains(x, y)) {
                    if ((cheat() || skillStock > 0) && skillActiveT <= 0 && !holdFire()) {
                        if (!cheat()) skillStock--;   // 作弊版:S 无限,不扣库存
                        skillActiveT = skillDur;
                        snd.play(SoundManager.POWERUP);
                        snd.vibrate(60);
                    }
                } else if (movePid == -1) {
                    movePid = pid;
                    lastTx = x;
                    lastTy = y;
                }
            } else if (state == ST_PAUSED) {
                handlePauseMenuTap(x, y);
            } else if (state == ST_REVIVE) {
                handleReviveTap(x, y);
            } else if (state == ST_SHOP) {
                if (shopMenu) {
                    handleShopTap(x, y);
                } else if (movePid == -1) {   // 接近阶段:拖动战机飞入光圈
                    movePid = pid;
                    lastTx = x;
                    lastTy = y;
                }
            } else {
                handleGameOverTap(x, y);
            }
        }
    }

    public void pointerDragged(int pid, float mx, float my) {
        synchronized (lock) {
            if (!inited || pid != movePid) return;
            if (((state == ST_PLAYING && playerDeathT <= 0) || (state == ST_SHOP && !shopMenu)) && movePid != -1) {
                if (controlMode == 1) {
                    // 跟随手指:战机吸附在手指上方
                    float tx = mx;
                    float ty = my - 130 * S;
                    moveDxFrame += tx - player.x;
                    player.x = tx;
                    player.y = ty;
                } else {
                    // 相对拖动
                    float dx = (mx - lastTx) * sensitivity;
                    player.x += dx;
                    player.y += (my - lastTy) * sensitivity;
                    moveDxFrame += dx;
                }
                clampPlayer();
                lastTx = mx;
                lastTy = my;
            }
        }
    }

    public void pointerUp(int pid) {
        synchronized (lock) {
            if (pid == movePid) movePid = -1;
        }
    }

    public void cancelInput() {
        synchronized (lock) {
            movePid = -1;
            pendingBomb = false;
            moveDxFrame = 0;
        }
    }

    private void clampPlayer() {
        float m = 30 * S;
        if (player.x < m) player.x = m;
        if (player.x > W - m) player.x = W - m;
        if (player.y < H * 0.15f) player.y = H * 0.15f;
        if (player.y > H - 60 * S) player.y = H - 60 * S;
    }

    private void handlePauseMenuTap(float x, float y) {
        if (hit(pauseRects[0], x, y)) {               // 继续
            snd.play(SoundManager.CLICK);
            state = ST_PLAYING;
            movePid = -1;
        } else if (hit(pauseRects[1], x, y)) {        // 重新开始
            snd.play(SoundManager.CLICK);
            restartRun();
        } else if (hit(pauseRects[2], x, y) || hit(pauseRects[3], x, y)) {   // 选择操作方式(即时生效)
            snd.play(SoundManager.CLICK);
            controlMode = hit(pauseRects[2], x, y) ? 0 : 1;
            Prefs.setControlMode(getContext(), controlMode);
        } else if (hit(pauseRects[4], x, y)) {        // 帮助
            snd.play(SoundManager.CLICK);
            openActivity(new android.content.Intent(getContext(), HelpActivity.class));
        } else if (hit(pauseRects[5], x, y)) {        // 保存并退出
            snd.play(SoundManager.CLICK);
            saveIfActive();
            finishActivity();
        }
    }

    private void handleGameOverTap(float x, float y) {
        if (hit(overRects[0], x, y)) {
            snd.play(SoundManager.CLICK);
            restartRun();
        } else if (hit(overRects[1], x, y)) {
            snd.play(SoundManager.CLICK);
            finishActivity();
        }
    }

    /**
     * 重新开始 = 主菜单「新游戏」:回到战前准备,强化归零后重新配置。
     * 暂停中重开会先存档,点「出战」才会覆盖它;误触可返回主菜单继续原来那局。
     */
    private void restartRun() {
        saveIfActive();
        runClosed = true;
        if (context instanceof Activity) {
            final Activity activity = (Activity) context;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing()) return;   // 连点只响应一次
                activity.startActivity(new android.content.Intent(activity, PrebattleActivity.class));
                activity.finish();
            });
        }
    }

    private void finishActivity() {
        if (context instanceof Activity) {
            final Activity activity = (Activity) context;
            activity.runOnUiThread(activity::finish);
        }
    }

    /** 引擎输入在 GL 线程执行,Android 页面切换交回主线程。 */
    private void openActivity(final android.content.Intent intent) {
        if (context instanceof Activity) {
            ((Activity) context).runOnUiThread(() -> context.startActivity(intent));
        }
    }

    // ================= 背景 =================

    private void initBackground() {
        bgShader = new LinearGradient(0, 0, 0, H,
                0xFF0A1026, 0xFF05060C, Shader.TileMode.CLAMP);

        int n = 90;
        starX = new float[n];
        starY = new float[n];
        starR = new float[n];
        starV = new float[n];
        for (int i = 0; i < n; i++) {
            starX[i] = rnd.nextFloat() * W;
            starY[i] = rnd.nextFloat() * H;
            int layer = i % 3;
            starR[i] = (layer == 0 ? 1f : layer == 1 ? 1.8f : 2.8f) * S * (0.7f + rnd.nextFloat() * 0.6f);
            starV[i] = (layer == 0 ? 90 : layer == 1 ? 170 : 280) * S;
        }

        int[] colors = {0x2E7C4DFF, 0x2E4DD0E1, 0x2EAB47BC, 0x265C6BC0, 0x2C26A69A};
        for (int i = 0; i < nebulas.length; i++) {
            Nebula nb = new Nebula();
            nb.r = (240 + rnd.nextFloat() * 220) * S;
            nb.x = rnd.nextFloat() * W;
            nb.y = rnd.nextFloat() * H;
            nb.vy = (16 + rnd.nextFloat() * 14) * S;
            int col = colors[i % colors.length];
            nb.shader = new RadialGradient(0, 0, nb.r,
                    col, col & 0x00FFFFFF, Shader.TileMode.CLAMP);
            nebulas[i] = nb;
        }

        planet = new Planet();
        resetPlanet(true);
    }

    private void resetPlanet(boolean randomY) {
        planet.r = (90 + rnd.nextFloat() * 60) * S;
        planet.x = (0.15f + rnd.nextFloat() * 0.7f) * W;
        planet.y = randomY ? rnd.nextFloat() * H * 0.5f : -planet.r * 2.2f;
        planet.vy = (48 + rnd.nextFloat() * 26) * S;
        int[][] palettes = {
                {0xFF7E92B8, 0xFF2C3E5E}, {0xFFC08F6E, 0xFF5E3A2C},
                {0xFF6EAF9C, 0xFF24523F}, {0xFF9C7EB8, 0xFF44295E},
        };
        int[] pal = palettes[rnd.nextInt(palettes.length)];
        planet.shader = new RadialGradient(-planet.r * 0.35f, -planet.r * 0.35f, planet.r * 1.9f,
                pal[0], pal[1], Shader.TileMode.CLAMP);
        planet.ringColor = (pal[0] & 0x00FFFFFF) | 0x55000000;
    }

    private void updateBackground(float dt) {
        for (int i = 0; i < starX.length; i++) {
            starY[i] += starV[i] * dt;
            if (starY[i] > H + 4) {
                starY[i] = -4;
                starX[i] = rnd.nextFloat() * W;
            }
        }
        for (Nebula nb : nebulas) {
            nb.y += nb.vy * dt;
            if (nb.y - nb.r > H) {
                nb.y = -nb.r;
                nb.x = rnd.nextFloat() * W;
            }
        }
        planet.y += planet.vy * dt;
        if (planet.y - planet.r * 1.4f > H) {
            resetPlanet(false);
        }
        // 流星
        streakTimer -= dt;
        if (streakTimer <= 0) {
            streakTimer = 4 + rnd.nextFloat() * 6;
            Particle p = new Particle();
            p.kind = P_STREAK;
            p.x = W * (0.2f + rnd.nextFloat() * 0.7f);
            p.y = -20 * S;
            p.vx = (rnd.nextFloat() - 0.7f) * 500 * S;
            p.vy = (600 + rnd.nextFloat() * 300) * S;
            p.maxLife = p.life = 0.8f;
            p.size = 2.5f * S;
            p.color = 0xFFE3F2FD;
            particles.add(p);
        }
    }

    private void drawBackground(Canvas c) {
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(bgShader);
        c.drawRect(0, 0, W, H, paint);
        paint.setShader(null);

        // 星云
        for (Nebula nb : nebulas) {
            c.save();
            c.translate(nb.x, nb.y);
            paint.setShader(nb.shader);
            c.drawCircle(0, 0, nb.r, paint);
            paint.setShader(null);
            c.restore();
        }

        // 行星
        c.save();
        c.translate(planet.x, planet.y);
        paint.setShader(planet.shader);
        c.drawCircle(0, 0, planet.r, paint);
        paint.setShader(null);
        // 行星暗带
        paint.setColor(planet.ringColor);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(planet.r * 0.1f);
        for (int i = -1; i <= 1; i++) {
            tmpRect.set(-planet.r * 0.95f, planet.r * (0.25f * i) - planet.r * 0.45f,
                    planet.r * 0.95f, planet.r * (0.25f * i) + planet.r * 0.45f);
            c.drawArc(tmpRect, 20, 140, false, paint);
        }
        c.restore();
        paint.setStyle(Paint.Style.FILL);

        // 星星
        for (int i = 0; i < starX.length; i++) {
            int a = i % 3 == 2 ? 220 : (i % 3 == 1 ? 150 : 90);
            paint.setColor(Color.argb(a, 190, 215, 255));
            c.drawCircle(starX[i], starY[i], starR[i], paint);
        }
    }

    // ================= 渲染 =================

    private void layoutHud() {
        float pb = 86 * S;
        pauseBtn.set(W - pb - 18 * S, 18 * S + hudTop, W - 18 * S, 18 * S + pb + hudTop);
        float br = 78 * S;
        bombBtn.set(24 * S, H - 24 * S - br * 2, 24 * S + br * 2, H - 24 * S);
        // 技能键:右下角(炸弹键镜像)
        skillBtn.set(W - 24 * S - br * 2, H - 24 * S - br * 2, W - 24 * S, H - 24 * S);
    }

    private void render(Canvas c) {
        c.save();
        if (shakeTimer > 0) {
            float k = shakeTimer / 0.45f * 9 * S;
            c.translate((rnd.nextFloat() - 0.5f) * 2 * k, (rnd.nextFloat() - 0.5f) * 2 * k);
        }

        drawBackground(c);
        drawCoins(c);
        drawPowerUps(c);
        drawEnemies(c);
        drawMissiles(c);
        drawBullets(c);
        drawWingmen(c);
        drawZaps(c);
        if (skillActiveT > 0) drawSkillFx(c);     // 火焰锥 / 激光柱 / 幻影分身(在机身之下)
        if (state != ST_GAMEOVER && state != ST_REVIVE && playerDeathT <= 0) drawPlayer(c);
        if (skillActiveT > 0) drawSkillBubble(c);  // 护体能量罩(在机身之上)
        drawParticles(c);

        if (bombRingT >= 0) {
            float p = bombRingT / 0.6f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(10 * S * (1 - p));
            paint.setColor(Color.argb((int) (200 * (1 - p)), 255, 240, 180));
            c.drawCircle(player.x, player.y, p * W * 0.9f, paint);
        }

        c.restore();

        drawHud(c);
        drawBanner(c);

        if (flashTimer > 0) {
            int a = (int) (170 * (flashTimer / 0.3f));
            c.drawColor(Color.argb(a, 255, 255, 255));
        }
        if (enrageFlash > 0) {
            int a = (int) (70 * (enrageFlash / 1.2f) * (0.5 + 0.5 * Math.sin(gameTime * 25)));
            c.drawColor(Color.argb(a, 255, 30, 30));
        }

        if (state == ST_PAUSED) drawPauseMenu(c);
        else if (state == ST_GAMEOVER) drawGameOver(c);
        else if (state == ST_REVIVE) drawRevive(c);
        else if (state == ST_SHOP) drawShop(c);
    }

    /** 僚机绘制(小三角战机,光束僚机额外画激光柱)。 */
    private void drawWingmen(Canvas c) {
        for (int i = 0; i < wings.size(); i++) {
            Wing w = wings.get(i);
            int color = Ships.WING_COLORS[w.type];

            // 护盾:护住整个编队,给每架僚机也画上蓝色护罩
            if (shieldT > 0) {
                float br = 34 * S * (0.9f + 0.1f * (float) Math.sin(gameTime * 8));
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0x2240C4FF);
                c.drawCircle(w.x, w.y, br, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(3 * S);
                paint.setColor(0xAA40C4FF);
                c.drawCircle(w.x, w.y, br, paint);
                paint.setStyle(Paint.Style.FILL);
            }

            // 光束(发射窗口才显示;临发射前有蓄能光点)
            if (w.type == 3) {
                paint.setStyle(Paint.Style.FILL);
                if (w.beamFiring) {
                    float pulse = 0.8f + 0.2f * (float) Math.sin(gameTime * 30);
                    paint.setColor(0x331DE9B6);
                    c.drawRect(w.x - 10 * S * pulse, 0, w.x + 10 * S * pulse, w.y - 16 * S, paint);
                    paint.setColor(0xAA1DE9B6);
                    c.drawRect(w.x - 4 * S * pulse, 0, w.x + 4 * S * pulse, w.y - 16 * S, paint);
                } else if (w.fireTimer <= 2.1f) {
                    float chg = (2.1f - w.fireTimer) / 0.6f;
                    if (chg > 1) chg = 1;
                    paint.setColor(Color.argb((int) (180 * chg), 29, 233, 182));
                    c.drawCircle(w.x, w.y - 26 * S, (3 + 5 * chg) * S, paint);
                }
            }

            float r = 24 * S;
            paint.setStyle(Paint.Style.FILL);
            // 尾焰
            paint.setColor(0x88FFA726);
            path.reset();
            path.moveTo(w.x - r * 0.18f, w.y + r * 0.5f);
            path.lineTo(w.x, w.y + r * (0.9f + 0.2f * (float) Math.sin(gameTime * 35 + i)));
            path.lineTo(w.x + r * 0.18f, w.y + r * 0.5f);
            path.close();
            c.drawPath(path, paint);
            art.wing(c, w.x, w.y, r, color);
        }
    }

    /** 电弧闪电:抖动折线,每帧随机偏移更有电感。 */
    private void drawZaps(Canvas c) {
        if (zaps.isEmpty()) return;
        paint.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < zaps.size(); i++) {
            float[] z = zaps.get(i);
            float k = z[4] / 0.12f;
            float mx1 = (z[0] * 2 + z[2]) / 3 + (rnd.nextFloat() - 0.5f) * 24 * S;
            float my1 = (z[1] * 2 + z[3]) / 3 + (rnd.nextFloat() - 0.5f) * 24 * S;
            float mx2 = (z[0] + z[2] * 2) / 3 + (rnd.nextFloat() - 0.5f) * 24 * S;
            float my2 = (z[1] + z[3] * 2) / 3 + (rnd.nextFloat() - 0.5f) * 24 * S;
            path.reset();
            path.moveTo(z[0], z[1]);
            path.lineTo(mx1, my1);
            path.lineTo(mx2, my2);
            path.lineTo(z[2], z[3]);
            paint.setStrokeWidth(7 * S);
            paint.setColor(Color.argb((int) (90 * k), 255, 238, 88));
            c.drawPath(path, paint);
            paint.setStrokeWidth(2.5f * S);
            paint.setColor(Color.argb((int) (235 * k), 255, 255, 214));
            c.drawPath(path, paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawPlayer(Canvas c) {
        float x = player.x, y = player.y, size = 52 * S * shipScale;

        c.save();
        c.rotate(player.bank * 9, x, y);
        c.scale(1 - 0.22f * Math.abs(player.bank), 1, x, y);

        art.flame(c, shipIdx, x, y, size, 0.5f + 0.5f * (float) Math.sin(gameTime * 40));
        art.ship(c, shipIdx, x, y, size, false);

        // 翼灯
        float tipX = size * Art.tipX(shipIdx), tipY = y + size * Art.tipY(shipIdx);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFF5252);
        c.drawCircle(x - tipX, tipY, 3.5f * S, paint);
        paint.setColor(0xFF69F0AE);
        c.drawCircle(x + tipX, tipY, 3.5f * S, paint);

        // 炮口火光
        if (player.muzzle > 0) {
            float k = player.muzzle / 0.05f, mx = size * Art.muzzleX(shipIdx);
            paint.setColor(Color.argb((int) (200 * k), 255, 240, 150));
            c.drawCircle(x - mx, y - size * 1.05f, 10 * S * k, paint);
            if (mx > 0) c.drawCircle(x + mx, y - size * 1.05f, 10 * S * k, paint);
        }

        // 暴走金色光环
        if (overdriveT > 0) {
            float pulse = 0.85f + 0.15f * (float) Math.sin(gameTime * 22);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(4 * S);
            paint.setColor(Color.argb((int) (170 * pulse), 255, 215, 64));
            c.drawCircle(x, y, size * 1.35f * pulse, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb((int) (40 * pulse), 255, 215, 64));
            c.drawCircle(x, y, size * 1.35f * pulse, paint);
        }
        c.restore();

        // 受击短暂无敌
        if (player.invincible > 0 && shieldT <= 0) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.5f * S);
            int a = (int) (90 + 60 * Math.sin(gameTime * 14));
            paint.setColor(Color.argb(a, 0, 229, 255));
            c.drawCircle(x, y, 62 * S, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(a / 5, 0, 229, 255));
            c.drawCircle(x, y, 62 * S, paint);
        }
        // 机身下方的生命弧,不用抬头看左上角
        float arc = size + 32 * S;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(7 * S);
        paint.setStrokeCap(Paint.Cap.ROUND);
        tmpRect.set(x - arc, y - arc, x + arc, y + arc);
        paint.setColor(0x2EEDF2F5);
        c.drawArc(tmpRect, 40, 100, false, paint);
        float hpLeft = clampF(hp / hpMax, 0, 1);
        if (hpLeft > 0) {
            paint.setColor(hpColor());
            c.drawArc(tmpRect, 140 - 100 * hpLeft, 100 * hpLeft, false, paint);
        }
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStyle(Paint.Style.FILL);
        // 护盾(D):更明显的蓝色能量罩 + 剩余时间环
        if (shieldT > 0) {
            float br = 70 * S;
            float pulse = 0.85f + 0.15f * (float) Math.sin(gameTime * 8);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x3340C4FF);
            c.drawCircle(x, y, br * pulse, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(4 * S);
            paint.setColor(0xCC40C4FF);
            c.drawCircle(x, y, br * pulse, paint);
            // 剩余时间弧
            paint.setColor(0xFF80D8FF);
            paint.setStrokeWidth(5 * S);
            tmpRect.set(x - br, y - br, x + br, y + br);
            c.drawArc(tmpRect, -90, 360 * (shieldT / 6f), false, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    /** 大招专属特效:火焰锥(赤焰)/ 幻影分身(幽灵)/ 贯穿激光柱(湮灭者)。 */
    private void drawSkillFx(Canvas c) {
        switch (shipIdx) {
            case 1: drawFlame(c); break;
            case 3: drawClones(c); break;
            case 5: drawAnnihilateBeam(c); break;
        }
    }

    /** 赤焰·熔火喷流:多层竖直渐变火焰柱(白芯→黄→橙→红→透明)+ 升腾火星与柔边黑烟,模拟喷火器。 */
    private void drawFlame(Canvas c) {
        float cx = player.x;
        float baseY = player.y - 24 * S * shipScale;
        float topY = player.y - H * 0.6f;
        float span = baseY - topY;
        paint.setStyle(Paint.Style.FILL);

        // 背后暖光晕(径向渐变),让整团火更柔和、有体积感
        RadialGradient glow = new RadialGradient(cx, baseY - span * 0.4f, span * 0.6f,
                new int[]{0x55FF7A18, 0x22FF5200, 0x00000000}, new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP);
        paint.setShader(glow);
        c.drawRect(cx - span * 0.6f, topY - 30 * S, cx + span * 0.6f, baseY + 20 * S, paint);
        paint.setShader(null);

        float fl = (float) Math.sin(gameTime * 22);
        // 外焰(红,最宽最高、顶端透明渐隐)
        drawFlameBody(c, cx, baseY, topY, (60 + 6 * fl) * S, 0.0f,
                new int[]{0xFFFFB347, 0xEEFF7A00, 0xBBFF3D00, 0x00E52600},
                new float[]{0f, 0.4f, 0.72f, 1f});
        // 中焰(橙)
        drawFlameBody(c, cx, baseY, topY + span * 0.16f, (40 + 5 * fl) * S, 1.7f,
                new int[]{0xFFFFE9A0, 0xFFFFAE34, 0xCCFF6A00, 0x00FF5200},
                new float[]{0f, 0.4f, 0.75f, 1f});
        // 内焰白芯(黄白,短而亮)
        drawFlameBody(c, cx, baseY, topY + span * 0.42f, (22 + 4 * fl) * S, 3.3f,
                new int[]{0xFFFFFFFF, 0xFFFFF3C0, 0xDDFFD060, 0x00FFC040},
                new float[]{0f, 0.45f, 0.8f, 1f});

        // 升腾火星
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 16; i++) {
            float seed = i * 1.37f;
            float prog = (gameTime * (0.55f + (i % 4) * 0.16f) + seed) % 1f;
            float ey = baseY - span * prog;
            float ex = cx + (float) Math.sin(seed * 5.1f + gameTime * 3.2f) * 34 * S * (0.25f + prog * 0.8f);
            float er = Math.max(0.6f, (3.6f - prog * 2.6f) * S);
            int a = (int) (210 * (1 - prog));
            paint.setColor(Color.argb(Math.max(0, a), 255, 210, 110));
            c.drawCircle(ex, ey, er, paint);
        }

    }

    /** 单层火焰:自下而上抖动收束的火舌,填竖直渐变(底亮顶透明),根部稳、顶部飘。 */
    private void drawFlameBody(Canvas c, float cx, float baseY, float topY, float halfW, float phase, int[] colors, float[] stops) {
        LinearGradient lg = new LinearGradient(cx, baseY, cx, topY, colors, stops, Shader.TileMode.CLAMP);
        paint.setShader(lg);
        float span = baseY - topY;
        int seg = 12;
        path.reset();
        path.moveTo(cx - halfW, baseY);
        for (int i = 1; i <= seg; i++) {
            float t = i / (float) seg;
            float yy = baseY - span * t;
            float w = halfW * (1 - t * 0.78f);                       // 缓收束,保持高柱
            float wob = (float) Math.sin(phase + t * 6.5f + gameTime * 15) * 11 * S * t;
            path.lineTo(cx - w + wob, yy);
        }
        path.lineTo(cx + (float) Math.sin(phase + gameTime * 15) * 6 * S, topY);
        for (int i = seg; i >= 1; i--) {
            float t = i / (float) seg;
            float yy = baseY - span * t;
            float w = halfW * (1 - t * 0.78f);
            float wob = (float) Math.sin(phase + t * 6.5f + gameTime * 15 + 2.3f) * 11 * S * t;
            path.lineTo(cx + w + wob, yy);
        }
        path.close();
        c.drawPath(path, paint);
        paint.setShader(null);
    }

    /** 湮灭者·湮灭射线:机头向上的贯穿激光柱(紫外光晕 + 白芯 + 炮口爆闪)。 */
    private void drawAnnihilateBeam(Canvas c) {
        float baseY = player.y - 30 * S * shipScale;
        float pulse = 0.85f + 0.15f * (float) Math.sin(gameTime * 40);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x55EA80FC);
        c.drawRect(player.x - 44 * S * pulse, 0, player.x + 44 * S * pulse, baseY, paint);
        paint.setColor(0xCCD500F9);
        c.drawRect(player.x - 26 * S * pulse, 0, player.x + 26 * S * pulse, baseY, paint);
        paint.setColor(0xFFF3E5F5);
        c.drawRect(player.x - 9 * S * pulse, 0, player.x + 9 * S * pulse, baseY, paint);
        paint.setColor(0xFFEA80FC);
        c.drawCircle(player.x, baseY, 28 * S * pulse, paint);
        paint.setColor(0xFFFFFFFF);
        c.drawCircle(player.x, baseY, 15 * S * pulse, paint);
    }

    /** 幽灵·幻影分身:两侧半透明镜像战机。 */
    private void drawClones(Canvas c) {
        float off = 130 * S * shipScale;
        drawClone(c, player.x - off);
        drawClone(c, player.x + off);
    }

    private void drawClone(Canvas c, float x) {
        float y = player.y;
        float size = 46 * S * shipScale;
        float shimmer = 0.55f + 0.25f * (float) Math.sin(gameTime * 12 + x);
        int top = Ships.TOP[shipIdx] & 0xFFFFFF;
        art.silhouette(c, shipIdx, x, y, size, (int) (140 * shimmer) << 24 | top,
                (int) (180 * shimmer) << 24 | 0xFFFFFF, 2 * S);
    }

    /** 大招护体能量罩:战机与僚机全程无敌的可视化(用战机配色)。 */
    private void drawSkillBubble(Canvas c) {
        int rgb = PB_BODY[shipIdx] & 0x00FFFFFF;
        float pulse = 0.9f + 0.1f * (float) Math.sin(gameTime * 6);
        float sweep = (gameTime * 160) % 360;
        for (int i = 0; i < wings.size(); i++) {
            Wing w = wings.get(i);
            float wr = 30 * S * pulse;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(rgb | 0x22000000);
            c.drawCircle(w.x, w.y, wr, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2.5f * S);
            paint.setColor(rgb | 0x99000000);
            c.drawCircle(w.x, w.y, wr, paint);
        }
        float r = 76 * S * shipScale;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(rgb | 0x22000000);
        c.drawCircle(player.x, player.y, r * pulse, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3.5f * S);
        paint.setColor(rgb | 0xAA000000);
        c.drawCircle(player.x, player.y, r * pulse, paint);
        paint.setStrokeWidth(5 * S);
        paint.setColor(rgb | 0xDD000000);
        tmpRect.set(player.x - r * pulse, player.y - r * pulse, player.x + r * pulse, player.y + r * pulse);
        c.drawArc(tmpRect, sweep, 70, false, paint);
        c.drawArc(tmpRect, sweep + 180, 70, false, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawEnemies(Canvas c) {
        for (int i = 0; i < enemies.size(); i++) {
            Enemy e = enemies.get(i);
            float x = e.x, y = e.y, r = e.r;
            paint.setStyle(Paint.Style.FILL);
            boolean flash = e.hitFlash > 0;

            if (e.type == E_SMALL) {
                path.reset();
                path.moveTo(x, y + r);
                path.lineTo(x + r * 0.85f, y - r * 0.45f);
                path.lineTo(x + r * 0.25f, y - r * 0.3f);
                path.lineTo(x, y - r * 0.6f);
                path.lineTo(x - r * 0.25f, y - r * 0.3f);
                path.lineTo(x - r * 0.85f, y - r * 0.45f);
                path.close();
                paint.setColor(flash ? 0xFFFFFFFF : 0xFFEF5350);
                c.drawPath(path, paint);
                paint.setColor(0xFFFFCDD2);
                c.drawCircle(x, y + r * 0.3f, r * 0.16f, paint);
                // 引擎光
                paint.setColor(0x88FF8A65);
                c.drawCircle(x, y - r * 0.55f, r * 0.18f, paint);

            } else if (e.type == E_SWOOP) {
                path.reset();
                path.moveTo(x, y + r);
                path.lineTo(x + r * 0.95f, y - r * 0.2f);
                path.lineTo(x + r * 0.3f, y - r * 0.45f);
                path.lineTo(x, y - r * 0.25f);
                path.lineTo(x - r * 0.3f, y - r * 0.45f);
                path.lineTo(x - r * 0.95f, y - r * 0.2f);
                path.close();
                paint.setColor(flash ? 0xFFFFFFFF : 0xFF26C6DA);
                c.drawPath(path, paint);
                paint.setColor(0xFFB2EBF2);
                c.drawCircle(x, y + r * 0.25f, r * 0.15f, paint);

            } else if (e.type == E_DIVER) {
                // 瞄准阶段闪红
                int body = flash ? 0xFFFFFFFF : (e.mode == 1
                        ? (((int) (e.t * 10)) % 2 == 0 ? 0xFFFFEE58 : 0xFFFF7043)
                        : 0xFFFFEE58);
                path.reset();
                path.moveTo(x, y + r * 1.1f);
                path.lineTo(x + r * 0.5f, y - r * 0.4f);
                path.lineTo(x, y - r * 0.8f);
                path.lineTo(x - r * 0.5f, y - r * 0.4f);
                path.close();
                paint.setColor(body);
                c.drawPath(path, paint);
                if (e.mode == 1) {
                    // 锁定警示线
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2 * S);
                    paint.setColor(0x55FF5252);
                    c.drawLine(x, y, player.x, player.y, paint);
                    paint.setStyle(Paint.Style.FILL);
                }

            } else if (e.type == E_MINER) {
                // 布雷机:橄榄色宽体 + 底部警示灯
                path.reset();
                path.moveTo(x - r, y);
                path.lineTo(x - r * 0.55f, y - r * 0.5f);
                path.lineTo(x + r * 0.55f, y - r * 0.5f);
                path.lineTo(x + r, y);
                path.lineTo(x + r * 0.55f, y + r * 0.45f);
                path.lineTo(x - r * 0.55f, y + r * 0.45f);
                path.close();
                paint.setColor(flash ? 0xFFFFFFFF : 0xFFAFB42B);
                c.drawPath(path, paint);
                paint.setColor(0xFFE6EE9C);
                c.drawCircle(x, y - r * 0.1f, r * 0.2f, paint);
                int blink = (int) (110 + 120 * Math.sin(e.t * 9));
                paint.setColor(Color.argb(Math.max(40, blink), 255, 82, 82));
                c.drawCircle(x, y + r * 0.5f, r * 0.14f, paint);

            } else if (e.type == E_SHIELD) {
                // 护盾机:六边形机体 + 能量护盾罩
                path.reset();
                for (int k = 0; k < 6; k++) {
                    double a = Math.PI / 3 * k + Math.PI / 6;
                    float px = x + (float) Math.cos(a) * r * 0.75f;
                    float py = y + (float) Math.sin(a) * r * 0.75f;
                    if (k == 0) path.moveTo(px, py);
                    else path.lineTo(px, py);
                }
                path.close();
                paint.setColor(flash ? 0xFFFFFFFF : 0xFF00897B);
                c.drawPath(path, paint);
                paint.setColor(0xFFB2DFDB);
                c.drawCircle(x, y, r * 0.22f, paint);
                if (e.shield > 0) {
                    float ratio = e.shield / e.maxShield;
                    int a2 = (int) (70 + 110 * ratio + 30 * Math.sin(e.t * 6));
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(3.5f * S);
                    paint.setColor(Color.argb(Math.min(255, a2), 100, 255, 218));
                    c.drawCircle(x, y, r * 1.12f, paint);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(Color.argb(28, 100, 255, 218));
                    c.drawCircle(x, y, r * 1.12f, paint);
                }

            } else if (e.type == E_MED) {
                path.reset();
                path.moveTo(x, y + r);
                path.lineTo(x + r * 0.55f, y + r * 0.3f);
                path.lineTo(x + r * 0.95f, y - r * 0.15f);
                path.lineTo(x + r * 0.4f, y - r * 0.65f);
                path.lineTo(x - r * 0.4f, y - r * 0.65f);
                path.lineTo(x - r * 0.95f, y - r * 0.15f);
                path.lineTo(x - r * 0.55f, y + r * 0.3f);
                path.close();
                paint.setColor(flash ? 0xFFFFFFFF : 0xFFFF9800);
                c.drawPath(path, paint);
                paint.setColor(0xFFFFE0B2);
                c.drawCircle(x, y + r * 0.35f, r * 0.2f, paint);
                paint.setColor(0x88FF8A65);
                c.drawCircle(x - r * 0.5f, y - r * 0.5f, r * 0.13f, paint);
                c.drawCircle(x + r * 0.5f, y - r * 0.5f, r * 0.13f, paint);

            } else if (e.type == E_LARGE) {
                path.reset();
                path.moveTo(x, y + r * 0.95f);
                path.lineTo(x + r * 0.5f, y + r * 0.55f);
                path.lineTo(x + r * 0.98f, y + r * 0.1f);
                path.lineTo(x + r * 0.75f, y - r * 0.7f);
                path.lineTo(x + r * 0.25f, y - r * 0.9f);
                path.lineTo(x - r * 0.25f, y - r * 0.9f);
                path.lineTo(x - r * 0.75f, y - r * 0.7f);
                path.lineTo(x - r * 0.98f, y + r * 0.1f);
                path.lineTo(x - r * 0.5f, y + r * 0.55f);
                path.close();
                paint.setColor(flash ? 0xFFFFFFFF : 0xFF7E57C2);
                c.drawPath(path, paint);
                paint.setColor(0xFFD1C4E9);
                c.drawCircle(x, y + r * 0.25f, r * 0.22f, paint);
                paint.setColor(0x666A1B9A);
                c.drawCircle(x - r * 0.55f, y - r * 0.2f, r * 0.2f, paint);
                c.drawCircle(x + r * 0.55f, y - r * 0.2f, r * 0.2f, paint);
                drawHpBar(c, x, y - r * 1.15f, r * 1.4f, e.hp / e.maxHp);

            } else { // BOSS(三种外形轮换)
                r = r * e.morphScale;   // 变身期间体型脉冲
                path.reset();
                if (e.variant == 1) {
                    // 锐角蝠翼
                    path.moveTo(x, y + r * 0.95f);
                    path.lineTo(x + r * 0.4f, y + r * 0.3f);
                    path.lineTo(x + r * 1.15f, y + r * 0.6f);
                    path.lineTo(x + r * 0.9f, y - r * 0.2f);
                    path.lineTo(x + r * 0.45f, y - r * 0.55f);
                    path.lineTo(x + r * 0.2f, y - r * 0.95f);
                    path.lineTo(x - r * 0.2f, y - r * 0.95f);
                    path.lineTo(x - r * 0.45f, y - r * 0.55f);
                    path.lineTo(x - r * 0.9f, y - r * 0.2f);
                    path.lineTo(x - r * 1.15f, y + r * 0.6f);
                    path.lineTo(x - r * 0.4f, y + r * 0.3f);
                    path.close();
                } else if (e.variant == 2) {
                    // 圆顶甲虫 + 侧舱 + 尾刺
                    tmpRect.set(x - r, y - r * 0.75f, x + r, y + r * 0.65f);
                    path.addOval(tmpRect, Path.Direction.CW);
                    path.addCircle(x - r * 0.92f, y + r * 0.08f, r * 0.32f, Path.Direction.CW);
                    path.addCircle(x + r * 0.92f, y + r * 0.08f, r * 0.32f, Path.Direction.CW);
                    path.moveTo(x - r * 0.18f, y + r * 0.55f);
                    path.lineTo(x, y + r * 1.05f);
                    path.lineTo(x + r * 0.18f, y + r * 0.55f);
                    path.close();
                } else if (e.variant == 3) {
                    // 六角晶体
                    for (int k = 0; k < 6; k++) {
                        double a = Math.PI / 3 * k - Math.PI / 2;
                        float px = x + (float) Math.cos(a) * r;
                        float py = y + (float) Math.sin(a) * r;
                        if (k == 0) path.moveTo(px, py);
                        else path.lineTo(px, py);
                    }
                    path.close();
                } else if (e.variant == 4) {
                    // 环形飞碟(扁椭圆 + 顶舱)
                    tmpRect.set(x - r * 1.15f, y - r * 0.45f, x + r * 1.15f, y + r * 0.45f);
                    path.addOval(tmpRect, Path.Direction.CW);
                    path.addCircle(x, y - r * 0.25f, r * 0.4f, Path.Direction.CW);
                } else if (e.variant == 5) {
                    // 毒刺巨蛛(圆身 + 八条腿)
                    path.addCircle(x, y, r * 0.6f, Path.Direction.CW);
                    for (int k = 0; k < 4; k++) {
                        double a = Math.PI / 5 * (k + 1);
                        float c1 = (float) Math.cos(a), s1 = (float) Math.sin(a);
                        path.moveTo(x, y);
                        path.lineTo(x + c1 * r * 1.2f, y + s1 * r * 1.2f);
                        path.lineTo(x + c1 * r * 1.1f, y + s1 * r * 1.2f + r * 0.1f);
                        path.close();
                        path.moveTo(x, y);
                        path.lineTo(x - c1 * r * 1.2f, y + s1 * r * 1.2f);
                        path.lineTo(x - c1 * r * 1.1f, y + s1 * r * 1.2f + r * 0.1f);
                        path.close();
                    }
                    path.addCircle(x, y, r * 0.6f, Path.Direction.CW);
                } else if (e.variant == 6) {
                    // 棱形战舰(菱形 + 横翼)
                    path.moveTo(x, y - r);
                    path.lineTo(x + r * 0.45f, y);
                    path.lineTo(x + r * 1.2f, y + r * 0.12f);
                    path.lineTo(x + r * 0.45f, y + r * 0.25f);
                    path.lineTo(x, y + r);
                    path.lineTo(x - r * 0.45f, y + r * 0.25f);
                    path.lineTo(x - r * 1.2f, y + r * 0.12f);
                    path.lineTo(x - r * 0.45f, y);
                    path.close();
                } else if (e.variant == 7) {
                    // 巨炮台(梯形要塞 + 中央炮口)
                    path.moveTo(x - r * 1.1f, y + r * 0.6f);
                    path.lineTo(x - r * 0.7f, y - r * 0.7f);
                    path.lineTo(x + r * 0.7f, y - r * 0.7f);
                    path.lineTo(x + r * 1.1f, y + r * 0.6f);
                    path.close();
                    path.addRect(x - r * 0.18f, y - r * 1.0f, x + r * 0.18f, y - r * 0.4f, Path.Direction.CW);
                } else {
                    // 魔翼(初代)
                    path.moveTo(x, y + r * 0.9f);
                    path.lineTo(x + r * 0.65f, y + r * 0.45f);
                    path.lineTo(x + r * 1.05f, y - r * 0.1f);
                    path.lineTo(x + r * 0.8f, y - r * 0.75f);
                    path.lineTo(x + r * 0.3f, y - r * 0.95f);
                    path.lineTo(x - r * 0.3f, y - r * 0.95f);
                    path.lineTo(x - r * 0.8f, y - r * 0.75f);
                    path.lineTo(x - r * 1.05f, y - r * 0.1f);
                    path.lineTo(x - r * 0.65f, y + r * 0.45f);
                    path.close();
                }
                int topCol, botCol;
                if (e.enraged) {
                    topCol = 0xFFD32F2F;
                    botCol = 0xFF7F0000;
                } else {
                    switch (e.variant) {
                        case 1: topCol = 0xFF00BCD4; botCol = 0xFF283593; break;
                        case 2: topCol = 0xFFFFB300; botCol = 0xFFBF360F; break;
                        case 3: topCol = 0xFF69F0AE; botCol = 0xFF00695C; break;  // 六角晶体 绿松
                        case 4: topCol = 0xFFE0E0E0; botCol = 0xFF455A64; break;  // 飞碟 银灰
                        case 5: topCol = 0xFF9CCC65; botCol = 0xFF33691E; break;  // 巨蛛 毒绿
                        case 6: topCol = 0xFF4FC3F7; botCol = 0xFF01579B; break;  // 棱形战舰 蓝
                        case 7: topCol = 0xFFFF8A65; botCol = 0xFF4E342E; break;  // 炮台 橙褐
                        default: topCol = 0xFF8E24AA; botCol = 0xFFB71C1C; break; // 魔翼 紫红
                    }
                }
                paint.setShader(new LinearGradient(x, y - r, x, y + r, topCol, botCol, Shader.TileMode.CLAMP));
                if (flash) {
                    paint.setShader(null);
                    paint.setColor(0xFFFFFFFF);
                }
                c.drawPath(path, paint);
                paint.setShader(null);

                // 弱点核心(各代配色不同)
                int coreGlow, coreMid, coreIn;
                if (e.variant == 1) {
                    coreGlow = 0x5500E5FF;
                    coreMid = 0xFF18FFFF;
                    coreIn = 0xFFE0F7FA;
                } else if (e.variant == 2) {
                    coreGlow = 0x55FFC400;
                    coreMid = 0xFFFFD740;
                    coreIn = 0xFFFFF8E1;
                } else {
                    coreGlow = 0x55FF1744;
                    coreMid = 0xFFFF5252;
                    coreIn = 0xFFFFCDD2;
                }
                float pulse = 0.8f + 0.2f * (float) Math.sin(e.t * (e.enraged ? 9 : 5));
                paint.setColor(coreGlow);
                c.drawCircle(x, y + r * 0.15f, r * 0.5f * pulse, paint);
                paint.setColor(coreMid);
                c.drawCircle(x, y + r * 0.15f, r * 0.28f * pulse, paint);
                paint.setColor(coreIn);
                c.drawCircle(x, y + r * 0.15f, r * 0.12f, paint);
                if (e.enraged) {
                    // 二阶段形态:外环尖刺 + 红色脉冲环
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xFF8E0000);
                    for (int k = 0; k < 8; k++) {
                        double a = Math.PI / 4 * k + e.t * 0.8;
                        float c1 = (float) Math.cos(a), s1 = (float) Math.sin(a);
                        double a2 = a + 0.22, a3 = a - 0.22;
                        path.reset();
                        path.moveTo(x + c1 * r * 1.32f, y + s1 * r * 1.32f);
                        path.lineTo(x + (float) Math.cos(a2) * r * 1.02f, y + (float) Math.sin(a2) * r * 1.02f);
                        path.lineTo(x + (float) Math.cos(a3) * r * 1.02f, y + (float) Math.sin(a3) * r * 1.02f);
                        path.close();
                        c.drawPath(path, paint);
                    }
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(3 * S);
                    paint.setColor(Color.argb((int) (120 * pulse), 255, 23, 68));
                    c.drawCircle(x, y, r * 1.25f * pulse, paint);
                    paint.setStyle(Paint.Style.FILL);
                }

                // 必杀技:蓄力警示线 / 贯穿激光
                if (e.ultPhase == 1) {
                    int blink = ((int) (e.ultT * 10)) % 2;
                    paint.setStrokeWidth(6 * S);
                    paint.setColor(blink == 0 ? 0x88FF1744 : 0x44FF1744);
                    c.drawLine(x, y + r * 0.6f, x, H, paint);
                    paint.setColor(0xFFFF5252);
                    paint.setTextAlign(Paint.Align.CENTER);
                    paint.setTypeface(Typeface.DEFAULT_BOLD);
                    drawFitted(c, t(R.string.hud_ult_charge), x, y + r + 60 * S, 34 * S, 360 * S);
                } else if (e.ultPhase == 2) {
                    float lx = e.ultX;
                    float pulse2 = 0.85f + 0.15f * (float) Math.sin(gameTime * 50);
                    paint.setColor(0x44FF1744);
                    c.drawRect(lx - 62 * S * pulse2, y, lx + 62 * S * pulse2, H, paint);
                    paint.setColor(0xCCFF5252);
                    c.drawRect(lx - 34 * S * pulse2, y, lx + 34 * S * pulse2, H, paint);
                    paint.setColor(0xFFFFFFFF);
                    c.drawRect(lx - 13 * S * pulse2, y, lx + 13 * S * pulse2, H, paint);
                }
            }
        }
    }

    private void drawHpBar(Canvas c, float cx, float y, float halfW, float ratio) {
        if (ratio < 0) ratio = 0;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x66000000);
        c.drawRect(cx - halfW, y - 4 * S, cx + halfW, y + 4 * S, paint);
        paint.setColor(ratio > 0.4f ? 0xFF66BB6A : 0xFFEF5350);
        c.drawRect(cx - halfW, y - 4 * S, cx - halfW + halfW * 2 * ratio, y + 4 * S, paint);
    }

    // 各战机的子弹配色(光晕 / 弹体 / 弹芯)
    private static final int[] PB_GLOW = {0x5500E5FF, 0x55FF1744, 0x55FFC400, 0x55AA00FF, 0x553D5AFE, 0x55D500F9, 0x5500C853};
    private static final int[] PB_BODY = {0xFF80DEEA, 0xFFFF8A80, 0xFFFFE082, 0xFFCE93D8, 0xFF9FA8DA, 0xFFEA80FC, 0xFFA5D6A7};
    private static final int[] PB_CORE = {0xFFE0F7FA, 0xFFFFEBEE, 0xFFFFF8E1, 0xFFF3E5F5, 0xFFE8EAF6, 0xFFFCE4EC, 0xFFE8F5E9};

    private void drawBullets(Canvas c) {
        paint.setStyle(Paint.Style.FILL);
        int shipGlow = PB_GLOW[shipIdx], shipBody = PB_BODY[shipIdx], shipCore = PB_CORE[shipIdx];
        for (int i = 0; i < pBullets.size(); i++) {
            Bullet b = pBullets.get(i);
            int pbGlow, pbBody, pbCore;
            if (b.tint != 0) {                 // 僚机子弹:用僚机自身配色
                pbBody = b.tint;
                pbGlow = (b.tint & 0x00FFFFFF) | 0x55000000;
                pbCore = 0xFFF5F5F5;
            } else {                           // 主战机子弹:用战机配色
                pbGlow = shipGlow;
                pbBody = shipBody;
                pbCore = shipCore;
            }
            if (b.dart) {
                // 苍隼·锁定猎杀羽刃:箭翎外形,尖端朝飞行方向
                float sp = (float) Math.sqrt(b.vx * b.vx + b.vy * b.vy);
                float ux = sp > 1 ? b.vx / sp : 0, uy = sp > 1 ? b.vy / sp : -1;
                float len = b.r * 2.6f, wid = b.r * 1.15f;
                paint.setColor(pbGlow);
                c.drawCircle(b.x, b.y, b.r * 1.7f, paint);
                path.reset();
                path.moveTo(b.x + ux * len, b.y + uy * len);                              // 尖端
                path.lineTo(b.x - uy * wid - ux * len * 0.35f, b.y + ux * wid - uy * len * 0.35f);
                path.lineTo(b.x - ux * len * 0.55f, b.y - uy * len * 0.55f);               // 尾凹
                path.lineTo(b.x + uy * wid - ux * len * 0.35f, b.y - ux * wid - uy * len * 0.35f);
                path.close();
                paint.setColor(pbBody);
                c.drawPath(path, paint);
                paint.setColor(pbCore);
                c.drawCircle(b.x + ux * len * 0.2f, b.y + uy * len * 0.2f, b.r * 0.42f, paint);
                continue;
            }
            if (b.orb) {
                // 圆形弹体(雷霆磁轨弹 / 轰炸机大圆炸弹):发光圆 + 高光
                paint.setColor(pbGlow);
                c.drawCircle(b.x, b.y, b.r * 1.7f, paint);
                paint.setColor(pbBody);
                c.drawCircle(b.x, b.y, b.r * 1.25f, paint);
                paint.setColor(pbCore);
                c.drawCircle(b.x - b.r * 0.3f, b.y - b.r * 0.3f, b.r * 0.5f, paint);
            } else {
                float hw = b.r * 0.45f;   // 矩形长条弹体
                paint.setColor(pbGlow & 0x33FFFFFF | (pbGlow & 0x00FFFFFF));
                c.drawCircle(b.x - b.vx * 0.018f, b.y - b.vy * 0.018f, b.r * 1.5f, paint);
                paint.setColor(pbGlow);
                c.drawCircle(b.x, b.y, b.r * 1.8f, paint);
                paint.setColor(pbBody);
                c.drawRect(b.x - hw, b.y - b.r * 2f, b.x + hw, b.y + b.r * 1.4f, paint);
                paint.setColor(pbCore);
                c.drawRect(b.x - hw * 0.4f, b.y - b.r * 1.7f, b.x + hw * 0.4f, b.y + b.r * 0.85f, paint);
            }
        }
        // 敌方弹幕:菱形飞镖(尖端朝飞行方向),与圆形钱币明确区分
        for (int i = 0; i < eBullets.size(); i++) {
            Bullet b = eBullets.get(i);
            if (b.kind == 4) {
                // 漂浮地雷:深色圆球 + 尖刺 + 红灯闪烁
                paint.setColor(0x33FF5252);
                c.drawCircle(b.x, b.y, b.r * 1.7f, paint);
                paint.setStrokeWidth(3 * S);
                paint.setColor(0xFF455A64);
                for (int k = 0; k < 4; k++) {
                    double a = Math.PI / 2 * k + Math.PI / 4;
                    c.drawLine(b.x, b.y,
                            b.x + (float) Math.cos(a) * b.r * 1.45f,
                            b.y + (float) Math.sin(a) * b.r * 1.45f, paint);
                }
                paint.setColor(0xFF37474F);
                c.drawCircle(b.x, b.y, b.r, paint);
                int blink = (int) (130 + 125 * Math.sin(gameTime * 10 + b.life * 4));
                paint.setColor(Color.argb(Math.max(50, blink), 255, 60, 60));
                c.drawCircle(b.x, b.y, b.r * 0.4f, paint);
                continue;
            }
            int glow, body, inner;
            if (b.kind == 2) {              // 瞄准弹:品红(避开金币的金黄色)
                glow = 0x55FF4081;
                body = 0xFFFF4081;
                inner = 0xFFFF80AB;
            } else if (b.kind == 3) {       // 螺旋弹:青
                glow = 0x5500E5FF;
                body = 0xFF00E5FF;
                inner = 0xFF84FFFF;
            } else {                        // 常规弹:红
                glow = 0x55FF1744;
                body = 0xFFFF1744;
                inner = 0xFFFF8A80;
            }
            float sp = (float) Math.sqrt(b.vx * b.vx + b.vy * b.vy);
            float ux, uy;
            if (sp > 1) {
                ux = b.vx / sp;
                uy = b.vy / sp;
            } else {
                ux = 0;
                uy = 1;
            }
            float len = b.r * 2.0f, wid = b.r * 0.85f;

            // 拖尾光点 + 光晕
            paint.setColor(glow);
            c.drawCircle(b.x - ux * len * 1.3f, b.y - uy * len * 1.3f, b.r * 0.65f, paint);
            c.drawCircle(b.x, b.y, b.r * 1.6f, paint);

            // 菱形弹体
            path.reset();
            path.moveTo(b.x + ux * len, b.y + uy * len);
            path.lineTo(b.x - uy * wid, b.y + ux * wid);
            path.lineTo(b.x - ux * len, b.y - uy * len);
            path.lineTo(b.x + uy * wid, b.y - ux * wid);
            path.close();
            paint.setColor(body);
            c.drawPath(path, paint);

            // 内芯亮菱形
            path.reset();
            path.moveTo(b.x + ux * len * 0.45f, b.y + uy * len * 0.45f);
            path.lineTo(b.x - uy * wid * 0.45f, b.y + ux * wid * 0.45f);
            path.lineTo(b.x - ux * len * 0.45f, b.y - uy * len * 0.45f);
            path.lineTo(b.x + uy * wid * 0.45f, b.y - ux * wid * 0.45f);
            path.close();
            paint.setColor(inner);
            c.drawPath(path, paint);
        }
    }

    private void drawMissiles(Canvas c) {
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < missiles.size(); i++) {
            Missile m = missiles.get(i);
            float ang = (float) Math.toDegrees(Math.atan2(m.vy, m.vx)) + 90;
            c.save();
            c.rotate(ang, m.x, m.y);
            paint.setColor(0xFFCFD8DC);
            tmpRect.set(m.x - 5 * S, m.y - 16 * S, m.x + 5 * S, m.y + 10 * S);
            c.drawRoundRect(tmpRect, 5 * S, 5 * S, paint);
            paint.setColor(0xFFFF7043);
            path.reset();
            path.moveTo(m.x - 4 * S, m.y + 10 * S);
            path.lineTo(m.x, m.y + 20 * S);
            path.lineTo(m.x + 4 * S, m.y + 10 * S);
            path.close();
            c.drawPath(path, paint);
            paint.setColor(0xFFFF5252);
            c.drawCircle(m.x, m.y - 14 * S, 4 * S, paint);
            c.restore();
        }
    }

    private void drawCoins(Canvas c) {
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < coins.size(); i++) {
            Coin cn = coins.get(i);
            if (cn.diamond) {               // 钻石宝石(青色菱形,带光晕)
                float dr = 16 * S;
                float pulse = 0.9f + 0.1f * (float) Math.sin(cn.t * 6);
                paint.setColor(0x5540C4FF);
                c.drawCircle(cn.x, cn.y, dr * 1.7f, paint);
                paint.setColor(0xFF40C4FF);
                path.reset();
                path.moveTo(cn.x, cn.y - dr * pulse);
                path.lineTo(cn.x + dr * 0.8f, cn.y);
                path.lineTo(cn.x, cn.y + dr * pulse);
                path.lineTo(cn.x - dr * 0.8f, cn.y);
                path.close();
                c.drawPath(path, paint);
                paint.setColor(0xFFE1F5FE);
                path.reset();
                path.moveTo(cn.x, cn.y - dr * 0.45f);
                path.lineTo(cn.x + dr * 0.36f, cn.y);
                path.lineTo(cn.x, cn.y + dr * 0.45f);
                path.lineTo(cn.x - dr * 0.36f, cn.y);
                path.close();
                c.drawPath(path, paint);
                continue;
            }
            int glow, main, inner, rim;
            float base;
            if (cn.value >= 100) {          // 金币
                glow = 0x44FFD54F;
                main = 0xFFFFC107;
                inner = 0xFFFFF8E1;
                rim = 0xFFA67C00;
                base = 15 * S;
            } else if (cn.value >= 10) {    // 银币
                glow = 0x33CFD8DC;
                main = 0xFFB0BEC5;
                inner = 0xFFF5F5F5;
                rim = 0xFF78909C;
                base = 11.5f * S;
            } else {                        // 铜币
                glow = 0x2BD2873F;
                main = 0xFFC77F4F;
                inner = 0xFFEBC19A;
                rim = 0xFF8D5524;
                base = 8.5f * S;
            }
            float spin = Math.abs((float) Math.sin(cn.t * 7));
            float rx = base * (0.25f + 0.75f * spin);
            paint.setColor(glow);
            c.drawCircle(cn.x, cn.y, base * 1.4f, paint);
            paint.setColor(main);
            tmpRect.set(cn.x - rx, cn.y - base, cn.x + rx, cn.y + base);
            c.drawOval(tmpRect, paint);
            paint.setColor(inner);
            tmpRect.set(cn.x - rx * 0.55f, cn.y - base * 0.55f, cn.x + rx * 0.55f, cn.y + base * 0.55f);
            c.drawOval(tmpRect, paint);
            // 金属深色描边,强化"硬币"质感
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.6f * S);
            paint.setColor(rim);
            tmpRect.set(cn.x - rx, cn.y - base, cn.x + rx, cn.y + base);
            c.drawOval(tmpRect, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    private void drawPowerUps(Canvas c) {
        for (int i = 0; i < powerUps.size(); i++) {
            PowerUp p = powerUps.get(i);
            int color;
            String letter;
            if (p.kind == PU_WEAPON) {
                color = 0xFF2196F3;
                letter = "P";
            } else if (p.kind == PU_BOMB) {
                color = 0xFFFF9800;
                letter = "B";
            } else if (p.kind == PU_WING) {
                color = 0xFF00BCD4;
                letter = "W";
            } else if (p.kind == PU_SKILL) {
                color = 0xFFD500F9;
                letter = "S";
            } else if (p.kind == PU_SHIELD) {
                color = 0xFF40C4FF;
                letter = "D";
            } else {
                color = 0xFF00E676;
                letter = "H";
            }
            float r = 26 * S * (1f + 0.08f * (float) Math.sin(p.t * 6));
            paint.setStyle(Paint.Style.FILL);
            paint.setColor((color & 0x00FFFFFF) | 0x44000000);
            c.drawCircle(p.x, p.y, r * 1.6f, paint);
            paint.setColor(color);
            c.drawCircle(p.x, p.y, r, paint);
            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(30 * S);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            c.drawText(letter, p.x, p.y + 11 * S, paint);
        }
    }

    private void drawParticles(Canvas c) {
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < particles.size(); i++) {
            Particle p = particles.get(i);
            float k = p.life / p.maxLife;
            if (p.kind == P_TEXT) {
                paint.setColor(p.color);
                paint.setAlpha((int) (255 * k));
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTypeface(Typeface.DEFAULT_BOLD);
                drawFitted(c, p.text, p.x, p.y, p.size, W - 48 * S);
            } else if (p.kind == P_FLASH) {
                paint.setColor(p.color);
                paint.setAlpha((int) (160 * k));
                c.drawCircle(p.x, p.y, p.size * (1.6f - 0.6f * k), paint);
            } else if (p.kind == P_RING) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(6 * S * k + 1);
                paint.setColor(p.color);
                paint.setAlpha((int) (180 * k));
                c.drawCircle(p.x, p.y, p.size * (1 - k), paint);
                paint.setStyle(Paint.Style.FILL);
            } else if (p.kind == P_SMOKE) {
                paint.setColor(p.color);
                paint.setAlpha((int) (90 * k));
                c.drawCircle(p.x, p.y, p.size * (1.7f - 0.7f * k), paint);
            } else if (p.kind == P_STREAK) {
                paint.setStrokeWidth(p.size);
                paint.setColor(p.color);
                paint.setAlpha((int) (200 * k));
                c.drawLine(p.x, p.y, p.x - p.vx * 0.1f, p.y - p.vy * 0.1f, paint);
            } else {
                paint.setColor(p.color);
                paint.setAlpha((int) (255 * k));
                c.drawCircle(p.x, p.y, p.size * (0.4f + 0.6f * k), paint);
            }
        }
        paint.setAlpha(255);
    }

    private void drawHud(Canvas c) {
        float top = hudTop;
        // 生命(左上)
        float hpRatio = Math.max(0, hp / hpMax);
        art.panel(c, 24 * S, top + 18 * S, 214 * S, 30 * S, 0xBF0F161D, Art.LINE, 8 * S, 2 * S);
        art.fillBar(c, 27 * S, top + 21 * S, 208 * S, 24 * S, hpRatio, hpColor(), 6 * S);
        art.outlined(c, (int) hp + " / " + (int) hpMax, 131 * S, top + 40 * S, 20 * S, 200 * S);

        // 金币(显示总库存持有量)+ 钻石
        float moneyY = top + 74 * S;
        art.icon(c, Art.I_COIN, 35 * S, moneyY, 10 * S, Art.COIN);
        float cw = art.text(c, Lang.number(Prefs.getCoins(getContext()) + pendingBank),
                52 * S, moneyY + 8 * S, 24 * S, Art.COIN, Art.LEFT, Art.NUM, 130 * S);
        float dx = 52 * S + cw + 26 * S;
        art.icon(c, Art.I_DIAMOND, dx, moneyY, 11 * S, Art.DIAMOND);
        art.text(c, Lang.number(Prefs.getDiamonds(getContext())),
                dx + 17 * S, moneyY + 8 * S, 24 * S, Art.DIAMOND, Art.LEFT, Art.NUM, 90 * S);

        // 分数 + 波数(正中)
        art.text(c, Lang.number(score), W / 2f, top + 54 * S, 50 * S, Color.WHITE, Art.CENTER, Art.NUM, 230 * S);
        art.text(c, t(R.string.hud_wave, wave), 380 * S, top + 84 * S, 23 * S, Art.SUB, Art.CENTER, Art.BOLD, 180 * S);

        // 暂停(右上)
        art.panel(c, pauseBtn, 0xBF1D2A35, Art.LINE, 16 * S, 2 * S);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Art.INK);
        float pcx = pauseBtn.centerX(), pcy = pauseBtn.centerY();
        c.drawRect(pcx - 15 * S, pcy - 16 * S, pcx - 5 * S, pcy + 16 * S, paint);
        c.drawRect(pcx + 5 * S, pcy - 16 * S, pcx + 15 * S, pcy + 16 * S, paint);

        drawBossBar(c);
        drawCombo(c);

        // 炸弹按钮(冷却中显示进度环 + 剩余秒数);Boss 进场/变身期间禁用变灰
        boolean bombReady = bombs > 0 && bombCooldown <= 0 && !(boss != null && (boss.entering || boss.morphing));
        drawRoundButton(c, bombBtn, Art.I_BOMB, Art.DIAMOND, bombReady, bombCooldown > 0, "×" + bombs);
        if (bombCooldown > 0) {
            ring(c, bombBtn, 1 - bombCooldown / BOMB_COOLDOWN, Art.DIAMOND);
            art.text(c, String.valueOf((int) Math.ceil(bombCooldown)), bombBtn.centerX(), bombBtn.centerY() + 18 * S,
                    52 * S, Art.INK, Art.CENTER, Art.NUM, 90 * S);
        }

        // 技能按钮(激活中显示倒计时环与技能名)
        boolean active = skillActiveT > 0;
        drawRoundButton(c, skillBtn, Art.I_SKILL, Art.SKILL, active || cheat() || skillStock > 0, false,
                cheat() ? "∞" : "×" + skillStock);
        if (active) {
            ring(c, skillBtn, skillActiveT / Math.max(1f, skillDur), Art.SKILL);
            paint.setColor(Art.SKILL);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            drawFitted(c, t(Ships.SHIP_SKILL[shipIdx]), skillBtn.centerX(), skillBtn.top - 14 * S, 24 * S, 300 * S);
        }

        // 僚机库存(底部两个按钮之间)
        String stock = t(R.string.hud_wings, wingStock);
        float sw = Math.min(300 * S, art.width(stock, 23 * S, Art.BOLD)), sx = (W - sw - 34 * S) / 2f;
        art.wing(c, sx + 13 * S, H - 34 * S, 17 * S, Ships.WING_COLORS[wingType]);
        art.text(c, stock, sx + 34 * S, H - 28 * S, 23 * S, 0xCC9DB0BD, Art.LEFT, Art.BOLD, sw + 1);
    }

    private int hpColor() {
        float r = hp / hpMax;
        return r > 0.5f ? Art.GREEN : r > 0.25f ? Art.YELLOW : Art.RED;
    }

    /** Boss 名号与血条,独占一行:小 Boss 单管;大 Boss 蓝条(一阶段)覆盖在红条(二阶段)之上。 */
    private void drawBossBar(Canvas c) {
        if (boss == null || boss.entering || boss.dying) return;
        float x = 24 * S, w = W - 48 * S, y = hudTop + 134 * S, h = 20 * S;
        art.bar(c, x, y, w, h, 0, 0, 8 * S);
        if (boss.miniBoss) {
            art.fillBar(c, x, y, w, h, boss.hp / boss.maxHp, Art.RED, 8 * S);
        } else {
            float half = boss.maxHp / 2f;
            art.fillBar(c, x, y, w, h, boss.hp / half, Art.RED, 8 * S);
            art.fillBar(c, x, y, w, h, (boss.hp - half) / half, 0xFF4C8DFF, 8 * S);
        }
        int percent = (int) Math.ceil(100 * Math.max(0, boss.hp) / boss.maxHp);
        art.text(c, percent + "%", W - 24 * S, y - 9 * S, 24 * S, Art.INK, Art.RIGHT, Art.NUM, 90 * S);
        String kind = boss.miniBoss ? t(R.string.hud_mini_boss) : dir("BOSS");
        float kw = art.text(c, kind, x, y - 9 * S, 22 * S, Art.RED, Art.LEFT, Art.BOLD, 200 * S);
        String name = dir((boss.bossName != null ? boss.bossName : "")
                + (boss.enraged ? " · " + Lang.text(context, R.string.hud_phase_two) : ""));
        art.text(c, name, x + kw + 12 * S, y - 9 * S, 26 * S, boss.enraged ? Art.RED : Art.INK,
                Art.LEFT, Art.BOLD, w - kw - 110 * S);
    }

    /** 连击(右侧):大数字 + 倍率 + 3 秒倒计时条;暴走剩余时间接在下面。 */
    private void drawCombo(Canvas c) {
        float right = W - 24 * S, y = hudTop + 262 * S;
        if (comboCount >= 3) {
            float m = comboMult();
            int col = m >= 3 ? Art.RED : m >= 2 ? Art.YELLOW : m >= 1.5f ? Art.COIN : Art.INK;
            art.text(c, String.valueOf(comboCount), right, y, 84 * S, col, Art.RIGHT, Art.NUM, 220 * S);
            String label = t(R.string.hud_combo);
            if (m > 1f) label += " ×" + (m == (long) m ? String.valueOf((long) m) : Lang.decimal(m));
            art.text(c, label, right, y + 36 * S, 27 * S, Art.INK, Art.RIGHT, Art.BOLD, 240 * S);
            float left = clampF(comboTimer / 3f, 0, 1), bw = 130 * S;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0x33EDF2F5);
            c.drawRect(right - bw, y + 50 * S, right, y + 58 * S, paint);
            paint.setColor(left < 0.34f ? Art.RED : col);
            c.drawRect(right - bw * left, y + 50 * S, right, y + 58 * S, paint);
        }
        if (overdriveT > 0) {
            art.text(c, t(R.string.hud_overdrive, Lang.decimal(overdriveT)), right, y + 94 * S,
                    25 * S, 0xFFFFE08A, Art.RIGHT, Art.BOLD, 200 * S);
        }
    }

    /** 左右下角的圆形按钮 + 数量角标。hideIcon 时留空给倒计时数字。 */
    private void drawRoundButton(Canvas c, RectF r, int icon, int color, boolean ready, boolean hideIcon, String count) {
        float cx = r.centerX(), cy = r.centerY(), rad = r.width() / 2 - 2 * S;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xCC1D2A35);
        c.drawCircle(cx, cy, rad, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(4 * S);
        paint.setColor(ready ? color : 0x669DB0BD);
        c.drawCircle(cx, cy, rad, paint);
        paint.setStyle(Paint.Style.FILL);
        if (!hideIcon) art.icon(c, icon, cx, cy - 4 * S, 36 * S, ready ? Art.INK : 0x669DB0BD);
        float bw = Math.max(62 * S, art.width(count, 26 * S, Art.NUM) + 22 * S);
        float bx = Math.min(cx + 26 * S, W - 14 * S - bw), by = cy + 38 * S;
        art.panel(c, bx, by, bw, 40 * S, ready ? color : 0xFF56697A, 0, 8 * S, 0);
        art.text(c, count, bx + bw / 2, by + 29 * S, 26 * S, Art.BG, Art.CENTER, Art.NUM, bw);
    }

    private void ring(Canvas c, RectF r, float ratio, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(8 * S);
        paint.setColor(color);
        tmpRect.set(r);
        tmpRect.inset(10 * S, 10 * S);
        c.drawArc(tmpRect, -90, 360 * clampF(ratio, 0, 1), false, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawBanner(Canvas c) {
        if (bannerTimer <= 0 || state == ST_GAMEOVER) return;
        float total = bossBanner ? 1.8f : 2.2f;
        float t = total - bannerTimer;
        int a = (int) (255 * clampF(Math.min(t / 0.25f, bannerTimer / 0.4f), 0, 1)) << 24;
        float y = H * 0.42f;
        paint.setTextAlign(Paint.Align.CENTER);
        if (bossBanner) {     // 仅 Boss 真正登场时才显示警告(波次开始不显示)
            float h = 190 * S, topY = y - 96 * S;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor((a >>> 24) * 220 / 255 << 24 | (Art.BG & 0xFFFFFF));
            c.drawRect(0, topY, W, topY + h, paint);
            hazard(c, topY - 22 * S, 22 * S, a, t * 90 * S);
            hazard(c, topY + h, 22 * S, a, -t * 90 * S);
            boolean flash = (int) (t * 6) % 2 == 0;
            paint.setTypeface(Art.HEAD);
            paint.setColor(a | (flash ? Art.RED : Art.YELLOW) & 0xFFFFFF);
            drawFitted(c, t(R.string.hud_warning), W / 2f, topY + 82 * S, 66 * S, W - 48 * S);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setColor(a | Art.INK & 0xFFFFFF);
            drawFitted(c, (wave % 10 == 0 ? dir("BOSS") : t(R.string.hud_mini_boss)) + "  " + bossNameForWave(wave),
                    W / 2f, topY + 150 * S, 44 * S, W - 48 * S);
        } else {
            paint.setTypeface(Art.HEAD);
            paint.setColor(a | Art.INK & 0xFFFFFF);
            drawFitted(c, t(R.string.hud_wave, wave), W / 2f, y, 68 * S, W - 48 * S);
            float grow = clampF(t / 0.35f, 0, 1) * 130 * S;
            paint.setColor(a | Art.YELLOW & 0xFFFFFF);
            c.drawRect(W / 2f - grow, y + 28 * S, W / 2f + grow, y + 34 * S, paint);
        }
    }

    /** 黄黑斜纹警戒带。a 为已移到最高位的透明度。 */
    private void hazard(Canvas c, float y, float h, int a, float shift) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(a | Art.ON_YELLOW & 0xFFFFFF);
        c.drawRect(0, y, W, y + h, paint);
        float step = 48 * S;
        path.reset();
        for (float x = -2 * step + (shift % step + step) % step; x < W + step; x += step) {
            path.moveTo(x, y + h);
            path.lineTo(x + h, y);
            path.lineTo(x + h + step / 2, y);
            path.lineTo(x + step / 2, y + h);
            path.close();
        }
        paint.setColor(a | Art.YELLOW & 0xFFFFFF);
        c.save();
        c.clipRect(0, y, W, y + h);
        c.drawPath(path, paint);
        c.restore();
    }

    // ================= 覆盖层(暂停 / 补给站 / 复活 / 结算)=================
    // 覆盖层用 720 宽的设计坐标绘制,屏幕太矮时整体缩小;按钮区域也存设计坐标,点击时用 hit() 换算。

    private float ovX, ovY, ovScale = 1, ovH;

    private void beginOverlay(Canvas c, float minHeight) {
        float room = H - hudTop;
        ovScale = Math.min(S, room / minHeight);
        ovH = room / ovScale;
        ovX = (W - 720 * ovScale) / 2f;
        ovY = hudTop;
        c.save();
        c.translate(ovX, ovY);
        c.scale(ovScale, ovScale);
        art.mirror = rtl ? 720 : 0;
    }

    private void endOverlay(Canvas c) {
        art.mirror = 0;
        c.restore();
    }

    private boolean hit(RectF r, float x, float y) {
        return r.contains((x - ovX) / ovScale, (y - ovY) / ovScale);
    }

    /** 主操作按钮:黄底大字,可带一行小字。 */
    private void drawPrimary(Canvas c, RectF r, float y, float h, String text, String sub) {
        art.panel(c, art.place(r, 40, y, 640, h), Art.YELLOW, 0, 26, 0);
        art.text(c, text, 360, y + h / 2 + (sub == null ? 17 : 1), 48, Art.ON_YELLOW, Art.CENTER, Art.HEAD, 580);
        if (sub != null) art.text(c, sub, 360, y + h / 2 + 41, 25, Art.ON_YELLOW_SUB, Art.CENTER, Art.BOLD, 580);
    }

    private void drawSecondary(Canvas c, RectF r, float x, float y, float w, float h, String text, int color) {
        art.panel(c, art.place(r, x, y, w, h), Art.PANEL, color, 18, 2.5f);
        art.text(c, text, x + w / 2, y + h / 2 + 11, 31, color, Art.CENTER, Art.BOLD, w - 40);
    }

    /** 本局战况三格:击坠 / 最高连击 / 用时。 */
    private void drawRunStats(Canvas c, float y) {
        String time = String.format(Locale.US, "%02d:%02d", (int) (playTime / 60), (int) playTime % 60);
        String[] values = {Lang.number(kills), Lang.number(maxCombo), time};
        int[] labels = {R.string.stat_kills, R.string.stat_max_combo, R.string.stat_time};
        for (int i = 0; i < 3; i++) {
            float x = 40 + i * 216;
            art.panel(c, x, y, 208, 100, 0xB31D2A35, Art.LINE, 14, 2);
            art.text(c, values[i], x + 20, y + 48, 36, Art.INK, Art.LEFT, Art.NUM, 170);
            art.text(c, t(labels[i]), x + 20, y + 81, 22, Art.SUB, Art.LEFT, Art.PLAIN, 172);
        }
    }

    /** 数字带正负号、百分号时,在从右往左的语言里也保持原样。 */
    private String ltr(String s) {
        return rtl ? "\u202A" + s + "\u202C" : s;
    }

    private String change(String from, String to) {
        return dir(ltr(from) + (rtl ? " ← " : " → ") + ltr(to));
    }

    private void drawPauseMenu(Canvas c) {
        c.drawColor(0xF00F161D);
        beginOverlay(c, 1040);
        float y = Math.max(0, (ovH - 1000) * 0.42f);
        art.text(c, t(R.string.pause_title), 360, y + 80, 68, Art.INK, Art.CENTER, Art.HEAD, 640);
        art.text(c, t(R.string.hud_wave, wave) + "  ·  " + t(R.string.scores_score) + " " + Lang.number(score),
                360, y + 128, 28, Art.SUB, Art.CENTER, Art.BOLD, 640);
        drawRunStats(c, y + 172);
        drawPrimary(c, pauseRects[0], y + 312, 128, t(R.string.menu_continue), null);

        // 操作方式:点哪个用哪个,立即生效
        int[] modes = {R.string.control_relative, R.string.control_follow};
        for (int i = 0; i < 2; i++) {
            boolean on = controlMode == i;
            RectF r = art.place(pauseRects[2 + i], 40 + i * 324, y + 464, 316, 92);
            art.panel(c, r, on ? Art.INK : Art.PANEL, on ? 0 : Art.LINE, 16, 2);
            art.text(c, t(modes[i]), 198 + i * 324, y + 521, 30, on ? Art.BG : Art.SUB, Art.CENTER, Art.BOLD, 276);
        }
        drawSecondary(c, pauseRects[4], 40, y + 580, 316, 92, t(R.string.help_title), Art.INK);
        drawSecondary(c, pauseRects[1], 364, y + 580, 316, 92, t(R.string.pause_restart), Art.INK);
        drawSecondary(c, pauseRects[5], 40, y + 696, 640, 92, t(R.string.pause_save_exit), Art.INK);
        paint.setColor(Art.MUTED);
        paint.setTypeface(Typeface.DEFAULT);
        drawHint(c, t(R.string.pause_hint), y + 836, 23);
        endOverlay(c);
    }

    private void beginShopExit() {
        if (shopExiting) return;
        shopExiting = true;
        shopExitT = 1.0f;
        snd.play(SoundManager.CLICK);
    }

    private void finishShop() {
        applyLoadout();          // 购买内容立即生效
        shopExiting = false;
        shopMenu = false;
        state = ST_PLAYING;
        movePid = -1;
        startWave(wave);         // wave 已在进店时推进
    }

    // ---- 补给站金币价格(均随等级/库存递增,部分回落)----
    private long wingShopPrice() {              // 购买僚机:库存越多越贵(线性,封顶 6000),战损回落
        return Math.min(400 + 150L * wingStock, 6000);
    }
    private long skillShopPrice() {             // 购买 S:库存越多越贵,用掉回落(最多 5 个)
        return 1500 + 1000L * skillStock;
    }
    private long dmgShopPrice() {               // 武器伤害:50 起,线性递增(无天价)
        return 50 + 120L * Prefs.getUpgrade(getContext(), 4);
    }
    private long bombPowShopPrice() {           // 炸弹威力:800 起,线性递增
        return 800 + 500L * Prefs.getUpgrade(getContext(), 5);
    }
    private static final int[] SKILL_DUR_TIERS = {6, 8, 10, 12, 14, 16, 20};
    private static final int SKILL_DUR_MAX = SKILL_DUR_TIERS.length - 1;   // 6 次升级
    private static float skillDurForLevel(int lv) {
        if (lv < 0) lv = 0;
        if (lv >= SKILL_DUR_TIERS.length) lv = SKILL_DUR_TIERS.length - 1;
        return SKILL_DUR_TIERS[lv];
    }
    private long skillDurShopPrice() {          // S 持续时间:逐级越来越贵
        return 3000 + 3000L * Prefs.getSkillDurLevel(getContext());
    }

    private void handleShopTap(float x, float y) {
        Context ctx = getContext();
        if (hit(shopRects[0], x, y)) {            // 增强炸弹威力(第 20 波后)
            long price = bombPowShopPrice();
            if (wave >= 20 && Prefs.getCoins(ctx) >= price) {
                Prefs.addCoins(ctx, -price);
                Prefs.setUpgrade(ctx, 5, Prefs.getUpgrade(ctx, 5) + 1);
                snd.play(SoundManager.POWERUP);
            } else snd.play(SoundManager.CLICK);
        } else if (hit(shopRects[1], x, y)) {     // 购买僚机
            long price = wingShopPrice();
            if (Prefs.getCoins(ctx) >= price) {
                Prefs.addCoins(ctx, -price);
                wingStock += 2;
                snd.play(SoundManager.POWERUP);
            } else snd.play(SoundManager.CLICK);
        } else if (hit(shopRects[2], x, y)) {     // 购买 S(<5 可买)
            long price = skillShopPrice();
            if (skillStock < SKILL_CAP && Prefs.getCoins(ctx) >= price) {
                Prefs.addCoins(ctx, -price);
                skillStock++;
                snd.play(SoundManager.POWERUP);
            } else snd.play(SoundManager.CLICK);
        } else if (hit(shopRects[3], x, y)) {     // 升级 S 持续时间
            long price = skillDurShopPrice();
            if (Prefs.getSkillDurLevel(ctx) < SKILL_DUR_MAX && Prefs.getCoins(ctx) >= price) {
                Prefs.addCoins(ctx, -price);
                Prefs.setSkillDurLevel(ctx, Prefs.getSkillDurLevel(ctx) + 1);
                snd.play(SoundManager.POWERUP);
            } else snd.play(SoundManager.CLICK);
        } else if (hit(shopRects[4], x, y)) {     // 武器伤害
            long price = dmgShopPrice();
            if (Prefs.getCoins(ctx) >= price) {
                Prefs.addCoins(ctx, -price);
                Prefs.setUpgrade(ctx, 4, Prefs.getUpgrade(ctx, 4) + 1);
                snd.play(SoundManager.POWERUP);
            } else snd.play(SoundManager.CLICK);
        } else if (hit(shopRects[5], x, y)) {     // 机库(局内换战机/僚机)
            snd.play(SoundManager.CLICK);
            openActivity(new android.content.Intent(ctx, HangarActivity.class));
        } else if (hit(shopRects[6], x, y)) {     // 钻石兑换金币:弹窗确认后才扣
            snd.play(SoundManager.CLICK);
            if (context instanceof Activity) {
                final Activity a = (Activity) context;
                a.runOnUiThread(() -> {
                    if (!a.isFinishing()) UiUtil.exchangeDialog(a, null);
                });
            }
        } else if (hit(shopRects[7], x, y)) {     // 基础补给(钻石强化:火力/装甲/炸弹/磁铁)
            snd.play(SoundManager.CLICK);
            android.content.Intent it = new android.content.Intent(ctx, PrebattleActivity.class);
            it.putExtra("shop", true);
            openActivity(it);
        } else if (hit(shopRects[8], x, y)) {     // 维修回血(满血不可用)
            long price = repairPrice();
            if (hp < hpMax && price > 0 && Prefs.getCoins(ctx) >= price) {
                Prefs.addCoins(ctx, -price);
                hp = hpMax;
                snd.play(SoundManager.POWERUP);
            } else snd.play(SoundManager.CLICK);
        } else if (hit(shopRects[9], x, y)) {     // 返回(航母退场)
            beginShopExit();
        }
    }

    private static final float SHOP_CY = 0.22f;   // 航母中心(占屏高比例)
    private float shopRingR() {
        return 230 * S;                           // 光圈范围扩大
    }

    /** 补给站:航母接近 / 退场动画 + 进圈检测。 */
    private void updateShop(float dt) {
        shopApproachT += dt;
        updateBackground(dt);
        // 僚机始终跟随战机移动(补给站内也不滞留;Wing.update 在 ST_SHOP 只移动不开火)
        for (int i = 0; i < wings.size(); i++) wings.get(i).update(dt);
        if (shopExiting) {
            shopExitT -= dt;
            if (shopExitT <= 0) finishShop();
            return;
        }
        if (shopMenu) return;
        float cyc = H * SHOP_CY, ringR = shopRingR();
        if (shopApproachT > 1.5f
                && dist2(player.x, player.y, W / 2f, cyc) < ringR * ringR) {
            shopMenu = true;
            snd.play(SoundManager.POWERUP);
            snd.vibrate(60);
        } else if (shopApproachT > 8f) {
            beginShopExit();   // 8 秒内未进入光圈,航母自动离开
        }
    }

    private void drawShop(Canvas c) {
        float cxc = W / 2f, cyc = H * SHOP_CY, ringR = shopRingR();
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);

        if (shopExiting) {
            // ===== 退场:航母向上飞离 =====
            float e = 1f - shopExitT / 1.0f;     // 0→1
            float carrierY = cyc - (cyc + 180 * S) * e;
            drawCarrier(c, cxc, carrierY, 150 * S, 1f - e * 0.6f);
            return;
        }

        if (!shopMenu) {
            // ===== 接近阶段(无文字提示;航母飞入 + 触碰光圈)=====
            float cA = clampF(shopApproachT / 1.2f, 0f, 1f);
            float carrierY = -150 * S + (cyc + 150 * S) * cA;
            drawCarrier(c, cxc, carrierY, 150 * S, cA);
            if (cA >= 1f) {
                float pulse = 0.9f + 0.1f * (float) Math.sin(shopApproachT * 4);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(6 * S);
                paint.setColor(0xAA00E6A0);
                c.drawCircle(cxc, cyc, ringR * pulse, paint);
                paint.setStrokeWidth(2 * S);
                paint.setColor(0x4400E6A0);
                c.drawCircle(cxc, cyc, ringR * 1.12f * pulse, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Art.INK);
                drawFitted(c, t(R.string.shop_enter_hint), cxc, cyc + ringR + 44 * S, 26 * S, W - 48 * S);
            }
            return;
        }

        // ===== 菜单阶段 =====
        c.drawColor(Art.BG);
        beginOverlay(c, 1140);
        drawShopMenu(c);
        endOverlay(c);
    }

    private static final int CARD_BUY = 0, CARD_SHORT = 1, CARD_OFF = 2, CARD_OPEN = 3;

    private void drawShopMenu(Canvas c) {
        Context ctx = getContext();
        long coins = Prefs.getCoins(ctx), dia = Prefs.getDiamonds(ctx);

        // 甲板边线
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Art.DECK);
        c.drawRect(18, -hudTop / ovScale, 702, ovH, paint);
        paint.setColor(0x4DEDF2F5);
        c.drawRect(14, -hudTop / ovScale, 18, ovH, paint);
        c.drawRect(702, -hudTop / ovScale, 706, ovH, paint);

        // 按剩余高度安排:卡片尽量高,放得下时再加「本局战况」
        float fixed = 564, statsH = 152;
        boolean stats = ovH - fixed - statsH >= 3 * 196;
        float room = ovH - fixed - (stats ? statsH : 0);
        float cardH = clampF(room / 3, 150, 236), slack = Math.max(0, room - 3 * cardH);
        float y = 24 + Math.min(slack * 0.25f, 40);

        // ---- 标题 + 钱包 ----
        RectF plus = art.place(shopRects[6], 616, y, 64, 64);
        art.panel(c, plus, Art.PANEL, Art.LINE, 10, 2);
        art.icon(c, Art.I_PLUS, 648, y + 32, 17, Art.YELLOW);
        float x = money(c, 600, y + 32, dia, Art.I_DIAMOND, Art.DIAMOND);
        x = money(c, x - 24, y + 32, coins, Art.I_COIN, Art.COIN);
        art.text(c, t(R.string.shop_title), 40, y + 51, 52, Art.INK, Art.LEFT, Art.HEAD, x - 64);
        y += 84;

        // ---- 机体与维修 ----
        art.panel(c, 40, y, 640, 120, Art.PANEL, Art.LINE, 16, 2);
        art.ship(c, shipIdx, 100, y + 62, 40, false);
        float lw = art.text(c, t(R.string.stat_hp), 160, y + 45, 24, Art.SUB, Art.LEFT, Art.BOLD, 150);
        art.text(c, ltr((int) hp + " / " + (int) hpMax), 172 + lw, y + 45, 27, Art.INK, Art.LEFT, Art.NUM, 130);
        art.bar(c, 160, y + 64, 280, 26, hp / hpMax, hpColor(), 8);
        long rp = repairPrice();
        boolean full = hp >= hpMax, canRepair = !full && coins >= rp;
        art.panel(c, art.place(shopRects[8], 460, y + 16, 204, 88), canRepair ? Art.RAISED : Art.DIM,
                canRepair ? Art.GREEN : Art.LINE, 14, canRepair ? 3 : 2);
        art.icon(c, full ? Art.I_CHECK : Art.I_REPAIR, 490, y + (full ? 60 : 43), 15, canRepair || full ? Art.GREEN : Art.MUTED);
        art.text(c, t(R.string.repair), 516, y + (full ? 70 : 53), 28, canRepair ? Art.INK : Art.MUTED, Art.LEFT, Art.BOLD, 136);
        if (!full) {
            art.icon(c, Art.I_COIN, 490, y + 80, 10, canRepair ? Art.COIN : Art.MUTED);
            art.text(c, Lang.number(rp), 516, y + 89, 26, canRepair ? Art.COIN : Art.RED, Art.LEFT, Art.NUM, 136);
        }
        y += 140;

        // ---- 六张强化卡 ----
        int dmg = Prefs.getUpgrade(ctx, 4), bomb = Prefs.getUpgrade(ctx, 5), dur = Prefs.getSkillDurLevel(ctx);
        boolean durMax = dur >= SKILL_DUR_MAX, skillFull = skillStock >= SKILL_CAP;
        float step = cardH + 14;
        priceCard(c, 4, 0, y, cardH, Art.I_GUN, t(R.string.up_damage), change("Lv." + dmg, "" + (dmg + 1)),
                change("+" + dmg * 10 + "%", "+" + (dmg + 1) * 10 + "%"), dmgShopPrice(), coins);
        if (wave >= 20) {
            priceCard(c, 0, 1, y, cardH, Art.I_BOMB, t(R.string.shop_bomb), change("Lv." + bomb, "" + (bomb + 1)),
                    change("+" + bomb * 15 + "%", "+" + (bomb + 1) * 15 + "%"), bombPowShopPrice(), coins);
        } else {
            card(c, 0, 1, y, cardH, Art.I_BOMB, t(R.string.shop_bomb), "Lv." + bomb, "", CARD_OFF, t(R.string.shop_unlock));
        }
        y += step;
        String now = (int) skillDurForLevel(dur) + "s";
        if (durMax) {
            card(c, 3, 0, y, cardH, Art.I_TIME, t(R.string.shop_duration), "Lv." + (dur + 1), dir(ltr(now)), CARD_OFF, t(R.string.level_max));
        } else {
            priceCard(c, 3, 0, y, cardH, Art.I_TIME, t(R.string.shop_duration), change("Lv." + (dur + 1), "" + (dur + 2)),
                    change(now, (int) skillDurForLevel(dur + 1) + "s"), skillDurShopPrice(), coins);
        }
        String owned = t(R.string.owned_count, ltr(skillStock + "/" + SKILL_CAP));
        if (skillFull) {
            card(c, 2, 1, y, cardH, Art.I_SKILL, t(R.string.shop_skill), owned, "", CARD_OFF, "MAX");
        } else {
            priceCard(c, 2, 1, y, cardH, Art.I_SKILL, t(R.string.shop_skill), owned, dir(ltr("+1")), skillShopPrice(), coins);
        }
        y += step;
        priceCard(c, 1, 0, y, cardH, Art.I_WING, t(R.string.shop_wing), t(R.string.owned_count, wingStock),
                dir(ltr("+2")), wingShopPrice(), coins);
        card(c, 5, 1, y, cardH, Art.I_HANGAR, t(R.string.menu_hangar), t(Ships.NAMES[shipIdx]),
                t(Ships.WING_NAMES[wingType]), CARD_OPEN, t(R.string.change));
        y += cardH + 20;

        // ---- 基础补给(钻石)----
        art.panel(c, art.place(shopRects[7], 40, y, 640, 96), Art.PANEL, Art.LINE, 16, 2);
        art.icon(c, Art.I_DIAMOND, 84, y + 48, 21, Art.DIAMOND);
        art.text(c, t(R.string.basic_title), 124, y + 43, 30, Art.INK, Art.LEFT, Art.BOLD, 490);
        art.text(c, t(R.string.basic_sub), 124, y + 75, 21, Art.SUB, Art.LEFT, Art.PLAIN, 490);
        art.icon(c, Art.I_NEXT, 646, y + 48, 15, Art.SUB);
        y += 96;

        if (stats) {
            float sy = y + Math.min(slack * 0.35f, 40);
            art.text(c, t(R.string.run_stats), 40, sy + 42, 24, Art.SUB, Art.LEFT, Art.BOLD, 600);
            drawRunStats(c, sy + 56);
        }
        drawPrimary(c, shopRects[9], ovH - 36 - 124, 124, t(R.string.shop_continue), t(R.string.hud_wave, wave));
    }

    /** 从右往左画「图标 + 数额」,返回左端横坐标。 */
    private float money(Canvas c, float right, float cy, long amount, int icon, int color) {
        float w = art.text(c, Lang.number(amount), right, cy + 11, 30, Art.INK, Art.RIGHT, Art.NUM, 150);
        art.icon(c, icon, right - w - 22, cy, 13, color);
        return right - w - 36;
    }

    private void priceCard(Canvas c, int rect, int col, float y, float h, int icon, String name, String line,
                           String effect, long price, long coins) {
        boolean ok = coins >= price;
        card(c, rect, col, y, h, icon, name, line, effect, ok ? CARD_BUY : CARD_SHORT,
                ok ? Lang.number(price) : t(R.string.need_coins, Lang.number(price - coins)));
    }

    /** 强化卡:整张都能点。上方图标 + 名称 + 等级,中间效果,底部价格或原因。 */
    private void card(Canvas c, int rect, int col, float y, float h, int icon, String name, String line,
                      String effect, int kind, String action) {
        float x = 40 + col * 328, w = 312;
        boolean on = kind == CARD_BUY || kind == CARD_OPEN;
        art.panel(c, art.place(shopRects[rect], x, y, w, h), on ? Art.PANEL : Art.DIM, Art.LINE, 16, 2);
        // 高度不足时先压缩间距,再省掉效果行
        float btnH = h >= 200 ? 58 : 50, btnY = y + h - btnH - 14, headY = y + Math.min(20, (h - 130) * 0.25f + 8);
        art.icon(c, icon, x + 46, headY + 32, 23, on ? Art.YELLOW : Art.MUTED);
        art.text(c, name, x + 86, headY + 28, 29, on ? Art.INK : Art.MUTED, Art.LEFT, Art.BOLD, w - 104);
        art.text(c, line, x + 86, headY + 59, 22, Art.SUB, Art.LEFT, Art.PLAIN, w - 104);
        float gap = btnY - headY - 66;
        if (gap > 34) {
            art.text(c, effect, x + 24, headY + 66 + gap / 2 + 9, 26, on ? Art.INK : Art.MUTED, Art.LEFT, Art.BOLD, w - 48);
        }
        float bx = x + 18, bw = w - 36, mid = x + w / 2, base = btnY + btnH / 2 + 10;
        if (kind == CARD_BUY) {
            art.panel(c, bx, btnY, bw, btnH, Art.RAISED, Art.COIN, 12, 2);
            float tw = art.width(action, 29, Art.NUM);
            art.icon(c, Art.I_COIN, mid - tw / 2 - 12, btnY + btnH / 2, 11, Art.COIN);
            art.text(c, action, mid + 11, base, 29, Art.INK, Art.CENTER, Art.NUM, bw - 60);
        } else if (kind == CARD_OPEN) {
            art.panel(c, bx, btnY, bw, btnH, Art.RAISED, Art.INK, 12, 2);
            art.text(c, action, mid, base, 27, Art.INK, Art.CENTER, Art.BOLD, bw - 28);
        } else {
            art.panel(c, bx, btnY, bw, btnH, Art.BG, 0, 12, 0);
            art.text(c, action, mid, base, 25, kind == CARD_SHORT ? Art.RED : Art.SUB, Art.CENTER, Art.BOLD, bw - 24);
        }
    }

    /** 航空母舰俯视剪影:舰体 + 甲板条纹 + 舰岛 + 灯。 */
    private void drawCarrier(Canvas c, float cx, float cy, float len, float alpha) {
        int a = (int) (255 * alpha);
        paint.setStyle(Paint.Style.FILL);
        float hw = len * 0.85f, hh = len * 0.34f;
        paint.setColor(Color.argb(a, 55, 71, 79));
        path.reset();
        path.moveTo(cx, cy - hh);
        path.lineTo(cx + hw * 0.78f, cy - hh * 0.7f);
        path.lineTo(cx + hw, cy + hh * 0.3f);
        path.lineTo(cx + hw * 0.6f, cy + hh);
        path.lineTo(cx - hw * 0.6f, cy + hh);
        path.lineTo(cx - hw, cy + hh * 0.3f);
        path.lineTo(cx - hw * 0.78f, cy - hh * 0.7f);
        path.close();
        c.drawPath(path, paint);
        // 甲板中线
        paint.setColor(Color.argb(a, 207, 216, 220));
        c.drawRect(cx - 2.5f * S, cy - hh * 0.8f, cx + 2.5f * S, cy + hh * 0.9f, paint);
        // 甲板斜纹
        paint.setStrokeWidth(2 * S);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(Color.argb((int) (a * 0.7f), 255, 235, 59));
        for (int i = -2; i <= 2; i++) {
            c.drawLine(cx + i * 16 * S, cy - hh * 0.6f, cx + i * 16 * S + 8 * S, cy + hh * 0.7f, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        // 舰岛
        paint.setColor(Color.argb(a, 38, 50, 56));
        c.drawRect(cx + hw * 0.34f, cy - hh * 0.5f, cx + hw * 0.58f, cy + hh * 0.2f, paint);
        // 信号灯
        int blink = (int) (a * (0.5f + 0.5f * Math.sin(gameTime * 6)));
        paint.setColor(Color.argb(blink, 0, 230, 160));
        c.drawCircle(cx + hw * 0.46f, cy - hh * 0.5f, 4 * S, paint);
    }

    private void handleReviveTap(float x, float y) {
        if (hit(reviveRects[0], x, y)) {
            snd.play(SoundManager.CLICK);
            doRevive();
        } else if (hit(reviveRects[1], x, y)) {
            snd.play(SoundManager.CLICK);
            gameOver();
        }
    }

    private void drawRevive(Canvas c) {
        c.drawColor(0xF00F161D);
        beginOverlay(c, 980);
        float y = Math.max(0, (ovH - 940) * 0.42f);
        long cost = REVIVE_COSTS[Math.min(revivesUsed, REVIVE_MAX - 1)];
        long bank = Prefs.getDiamonds(getContext());
        int left = REVIVE_MAX - revivesUsed;

        art.text(c, t(R.string.revive_title), 360, y + 76, 66, Art.RED, Art.CENTER, Art.HEAD, 640);
        art.ship(c, shipIdx, 360, y + 236, 112, true);
        // 每一格代表一次复活机会
        for (int i = 0; i < REVIVE_MAX; i++) {
            art.panel(c, 360 - REVIVE_MAX * 35 + i * 70, y + 382, 60, 16, i < left ? Art.GREEN : 0xFF33424E, 0, 6, 0);
        }
        art.text(c, t(R.string.revive_left, left, REVIVE_MAX), 360, y + 442, 29, Art.INK, Art.CENTER, Art.BOLD, 640);

        if (bank >= cost) {
            drawPrimary(c, reviveRects[0], y + 500, 136, t(R.string.revive_button, cost), t(R.string.revive_bank, Lang.number(bank)));
        } else {
            art.panel(c, art.place(reviveRects[0], 40, y + 500, 640, 136), Art.DIM, Art.LINE, 26, 2);
            art.text(c, t(R.string.revive_button, cost), 360, y + 562, 40, Art.MUTED, Art.CENTER, Art.HEAD, 580);
            art.text(c, t(R.string.need_diamonds, Lang.number(cost - bank)), 360, y + 606, 27, Art.RED, Art.CENTER, Art.BOLD, 580);
        }
        drawSecondary(c, reviveRects[1], 40, y + 660, 640, 96, t(R.string.revive_give_up), Art.INK);
        paint.setColor(Art.MUTED);
        paint.setTypeface(Typeface.DEFAULT);
        drawHint(c, t(R.string.revive_hint), y + 808, 24);
        endOverlay(c);
    }

    private void drawGameOver(Canvas c) {
        c.drawColor(0xF00F161D);
        beginOverlay(c, 980);
        float y = Math.max(0, (ovH - 940) * 0.42f);
        art.text(c, t(R.string.over_title), 360, y + 76, 66, Art.INK, Art.CENTER, Art.HEAD, 640);
        art.text(c, t(R.string.over_wave, wave), 360, y + 124, 28, Art.SUB, Art.CENTER, Art.BOLD, 640);

        art.panel(c, 40, y + 168, 640, 250, Art.PANEL, newRecord ? Art.YELLOW : Art.LINE, 20, newRecord ? 4 : 2);
        art.text(c, Lang.number(score), 360, y + 274, 100, newRecord ? Art.YELLOW : Art.INK, Art.CENTER, Art.NUM, 580);
        if (newRecord) {
            int a = (int) (180 + 75 * Math.sin(gameTime * 3));
            art.text(c, t(R.string.over_new_record), 360, y + 324, 30, a << 24 | Art.YELLOW & 0xFFFFFF, Art.CENTER, Art.BOLD, 580);
        } else {
            art.text(c, t(R.string.over_best, Lang.number(Prefs.getBestScore(getContext()))),
                    360, y + 324, 27, Art.SUB, Art.CENTER, Art.BOLD, 580);
        }
        // 本局收获:左右各一半
        art.icon(c, Art.I_COIN, 168, y + 376, 14, Art.COIN);
        art.text(c, ltr("+" + Lang.number(runCoins)), 192, y + 387, 32, Art.COIN, Art.LEFT, Art.NUM, 160);
        art.icon(c, Art.I_DIAMOND, 418, y + 376, 15, Art.DIAMOND);
        art.text(c, ltr("+" + Lang.number(runDiamonds)), 442, y + 387, 32, Art.DIAMOND, Art.LEFT, Art.NUM, 160);

        drawRunStats(c, y + 436);
        drawPrimary(c, overRects[0], y + 590, 128, t(R.string.over_again), null);
        drawSecondary(c, overRects[1], 40, y + 742, 640, 96, t(R.string.over_menu), Art.INK);
        endOverlay(c);
    }
}
