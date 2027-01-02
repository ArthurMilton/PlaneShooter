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
    static final int ST_PLAYING = 0;
    static final int ST_PAUSED = 1;
    private static final int ST_GAMEOVER = 2;
    private static final int ST_REVIVE = 3;
    private static final int ST_SHOP = 4;      // 友方补给站
    private static final int ST_CLEAR = 6;     // 闯关过关
    private static final int ST_DYING = 5;     // 战机被击落爆炸动画(1 秒)

    // ---- 复活(消耗钻石,递增)----
    private static final int REVIVE_MAX = 4;
    private static final long[] REVIVE_COSTS = {20, 40, 80, 160};

    // ---- 敌机类型 ----
    static final int E_SMALL = 0;
    static final int E_MED = 1;
    static final int E_LARGE = 2;
    private static final int E_BOSS = 3;
    static final int E_SWOOP = 4;   // 编队俯冲机
    static final int SQUADRON = 4;          // 一个俯冲编队的架数
    static final int E_DIVER = 5;   // 神风冲撞机
    static final int E_SHIELD = 6;  // 护盾机(先破盾再伤身)
    static final int E_MINER = 7;   // 布雷机(横穿布设漂浮地雷)

    // ---- 道具类型 ----
    static final int PU_WEAPON = 0;
    static final int PU_BOMB = 1;
    static final int PU_LIFE = 2;
    static final int PU_WING = 3;
    static final int PU_SKILL = 4;
    static final int PU_SHIELD = 5;   // 护盾 D

    // ---- 粒子类型 ----
    // ---- 光束僚机 ----
    private static final float BEAM_LEN = 0.6f;       // 光束从机头射出的长度,占屏幕高度的比例;暴走时一直射到屏幕顶端
    private static final float BEAM_TIME = 0.8f;      // 每次照射多久(暴走时一直照着)
    private static final float BEAM_GROW = 0.12f;     // 从机头伸到最长要多久
    private static final float BEAM_DMG = 5;          // 每次照射对同一架敌机只伤一次;暴走时隔 BEAM_TICK 再伤一次
    private static final float BEAM_TICK = 0.35f;
    private static final float BEAM_HOLD = 0.2f;      // 暴走时光束停在还剩这么久的样子,暴走一结束就自然收掉
    private static final float[] BEAM_GAP = {3.6f, 3.3f, 3f, 2.7f, 2.4f};    // 火力 1~5 级:每隔几秒照射一次
    private static final float BEAM_CHARGE = 0.3f;    // 发射前镜头亮起来的时间

    // ---- 电弧僚机 ----
    private static final float ARC_GAP = 0.9f, ARC_GAP_RAGE = 0.45f;     // 每隔几秒放一次电:平时 / 暴走
    private static final float ARC_REACH = 640, ARC_REACH_RAGE = 850;    // 射程:平时 / 暴走几乎够到屏幕顶端

    // ---- 敌弹的特殊飞法 ----
    private static final int MV_NONE = 0;
    private static final int MV_CURVE = 1;    // 边飞边拐弯
    private static final int MV_DIVE = 2;     // 散开悬停后冲向战机
    private static final int MV_DROP = 3;     // 横向铺开后整排落下
    private static final int MV_BURST = 4;    // 飞一段后炸成一圈

    private static final int P_DEBRIS = 0;
    private static final int P_FLASH = 1;
    private static final int P_RING = 2;
    private static final int P_SMOKE = 3;
    private static final int P_TEXT = 4;
    private static final int P_STREAK = 5;  // 流星

    static final int MAX_WEAPON = 5;   // 炸弹无上限可囤积

    final Object lock = new Object();
    final Context context;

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
    int state = ST_PLAYING;
    private long score;
    float hp, hpMax = 100;     // 生命值系统
    int bombs, weapon, wave;
    private int revivesUsed;
    private boolean runClosed;         // 已离开本局去战前准备:不再存档,避免用归零后的强化覆盖存档
    private boolean newRecord;
    private Prefs.SaveData pendingContinue;

    // ---- 战机 / 僚机 ----
    int shipIdx;
    private float shipScale = 1f;
    private int shipSlots = 2;
    int wingType;
    private float pDmgMult = 1f;       // 武器伤害强化倍率(补给站无限升级)
    private float shipAtkMult = 1f;    // 战机基础攻击值倍率(ATK/100)
    private float bombPowMult = 1f;    // 炸弹威力强化倍率(补给站无限升级)
    private float skillDur = 8f;       // S 技能持续时间(8~24s,补给站升级)
    private int weaponFloor = 1;       // 初始火力等级(受击降火力不低于此)
    private int bombUpApplied;          // 已计入炸弹的「炸弹挂载」等级(基础补给增量补足用)
    private int skillStock;            // S 技能库存(上限 5)
    float skillActiveT;        // 技能激活剩余时间(8 秒)
    private float beamTimer = 0.6f;    // 光束僚机统一节拍:离下一次发射还有几秒(所有光束同步)
    private boolean beamFire;          // 这一帧发射光束
    /** Boss 死后最多等几秒,让场上的金币/道具吸完;没有东西可吸也停 BOSS_PAUSE 秒,看得清爆炸再推进。 */
    private static final float BOSS_WAIT = 4f, BOSS_PAUSE = 1f;
    float postBossWait = -1;
    private float playerFireDmgMul = 1f;   // 主战机当前开火伤害倍率(大招/暴走)
    private static final int FULL_PIERCE = 999999;   // 完全贯穿
    private boolean skillDue;          // 本波保底掉落技能待发
    private int waveSkillCounter;      // 距下次保底技能的波数
    private static final int SKILL_CAP = 5;
    int wingStock;             // 僚机库存(屏幕底部显示)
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
    private int waveBombCounter;       // 距下次保底炸弹(4~7 波)
    float playerDeathT;        // 战机被击落爆炸动画(1 秒)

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
    float bannerTimer;
    boolean bossWave, bossSpawned;
    private boolean bossBanner;     // 横幅是否显示 BOSS 警告(仅 Boss 真正登场时)
    int toSpawn;
    private float spawnTimer, spawnInterval;
    private int waveP, waveB, waveW;   // 本波已掉落的火力/炸弹/僚机数(保底与上限用)

    // ---- 实体 ----
    private final Player player = new Player();
    final ArrayList<Bullet> pBullets = new ArrayList<Bullet>();
    final ArrayList<Bullet> eBullets = new ArrayList<Bullet>();
    final ArrayList<Enemy> enemies = new ArrayList<Enemy>();
    final ArrayList<PowerUp> powerUps = new ArrayList<PowerUp>();
    final ArrayList<Particle> particles = new ArrayList<Particle>();
    final ArrayList<Missile> missiles = new ArrayList<Missile>();
    final ArrayList<Coin> coins = new ArrayList<Coin>();
    Enemy boss;
    float enrageFlash;
    private final int[] smallNameOrder = new int[10];   // 本局打乱的小 Boss 名号顺序
    private final int[] bigNameOrder = new int[10];      // 本局打乱的大 Boss 名号顺序
    final ArrayList<float[]> zaps = new ArrayList<float[]>();  // 电弧闪电段 {x1,y1,x2,y2,life,是否僚机的}

    // ---- 背景 ----
    private float[] starX, starY, starR, starV;
    private Backdrop backdrop;
    private Planet planet;
    private float streakTimer = 4f;

    // ---- 特效 ----
    private float flashTimer;
    private float shakeTimer;
    private float bombRingT = -1;

    // ---- 输入 ----
    int movePid = -1;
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
    private final RectF[] overRects = {new RectF(), new RectF(), new RectF()};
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
    final Art art = new Art();
    private final BossArt bossArt = new BossArt();
    private final EnemyArt enemyArt = new EnemyArt();
    private final Random rnd = new Random();
    final SoundManager snd;
    private int shootTick;
    private float gameTime;

    private boolean startPausedPending;

    // ---- 闯关(level 为 null 时是无尽模式)----
    Levels.Level level;
    private int squad;                  // 本关正在打第几波(从 0 开始)
    float surviveT;             // 坚持关剩余秒数
    private int giftsGiven;             // 已掉落的必掉道具数
    private int escaped;                // 本关飞走的敌机数
    private boolean lootPulled;         // 过关前已把掉落吸向战机
    private int starsNow, starsNew;     // 这次拿到的星星 / 其中第一次拿到的
    private float winT;                 // 过关演出已播放的时间:显示「胜利」,战机飞出屏幕
    private float winY;                 // 演出开始时战机的高度
    private float resultT;              // 结算画面已显示的时间
    private static final float WIN_T = 2.2f, LAUNCH_T = 0.5f;   // 演出总长 / 开始加速的时刻
    private static final float INTRO_T = 3.2f;     // 开场横幅:关卡名、目标和操作提示

    private final boolean rtl = Lang.isRtl();
    private String hintText;            // 已排版的说明文字(内容不变就不重排)
    private StaticLayout hintLayout;

    /** 无尽模式。 */
    public GameWorld(Context c, Prefs.SaveData continueSave, boolean startPaused) {
        this(c, continueSave, startPaused, -1);
    }

    /** levelIndex 为闯关关卡序号(见 Levels),-1 表示无尽模式。 */
    public GameWorld(Context c, Prefs.SaveData continueSave, boolean startPaused, int levelIndex) {
        context = c;
        level = levelIndex >= 0 && levelIndex < Levels.ALL.length ? Levels.ALL[levelIndex] : null;
        snd = SoundManager.get(c);
        pendingContinue = continueSave;
        startPausedPending = startPaused;
        art.rtl = rtl;
    }

    // ================= 生命周期 =================

    Context getContext() {
        return context;
    }

    // ================= 文字 =================

    String t(int id, Object... args) {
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
        hintLayout.getPaint().setColor(paint.getColor());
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
            } else if (state != ST_CLEAR) {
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

    void startGame(Prefs.SaveData sv) {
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
        waveBombCounter = 4 + rnd.nextInt(4);    // 炸弹 4~7 波保底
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
        // 闯关不带战前准备等局内强化;无尽存档里另有快照,继续时会恢复
        if (level != null) Prefs.resetUpgrades(ctx);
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
            bombs = START_BOMBS + Prefs.getUpgrade(ctx, 2);   // 炸弹挂载
            weapon = weaponFloor;      // 初始火力;闯关时强化已归零,每关都从 1 级开始
            wingStock = startWings();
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
        if (level != null) startLevel();
        else if (sv != null && sv.waveBegun) enterWave(sv.wave);   // 这一波开始时已计过保底,重打不再计一次
        else startWave(sv != null ? sv.wave : 1);
        if (downed && revivesUsed >= REVIVE_MAX) gameOver();
    }

    /** 打乱本局 Boss 的登场顺序。名号决定形象和招式,20 个 Boss 全部登场一遍才会重复。 */
    private void shuffleBossNames() {
        shuffleBosses(smallNameOrder, Ships.BOSS_SMALL_LOOK);
        shuffleBosses(bigNameOrder, Ships.BOSS_BIG_LOOK);
    }

    private void shuffleBosses(int[] order, int[] looks) {
        for (int i = 0; i < order.length; i++) {           // 边放边换的洗牌
            int j = rnd.nextInt(i + 1);
            order[i] = order[j];
            order[j] = i;
        }
        // 头一个小 Boss 和头一个大 Boss 从好躲的里面挑
        for (int j = 1; !GENTLE_BOSS[looks[order[0]]]; j++) {
            int t = order[0]; order[0] = order[j]; order[j] = t;
        }
    }

    /** 每波难度渐增:敌机血量倍率。 */
    private float waveHpMul() {
        return 1f + (wave - 1) * 0.03f;
    }

    /**
     * 无尽模式的 Boss 额外加厚:只按 waveHpMul 涨的话,战机火力涨得更快,越往后 Boss 反而感觉不到变强。
     * 第 10 波及以前不变,之后每波再多 2%(20 波 +20%,50 波 +80%)。
     */
    private static final float BOSS_GROWTH = 0.02f;

    private float bossGrow() {
        return level != null ? 1f : 1f + Math.max(0, wave - 10) * BOSS_GROWTH;
    }

    /** 每波难度渐增:弹幕速度倍率(封顶 1.5)。 */
    private float waveBvMul() {
        return Math.min(1f + (wave - 1) * 0.02f, 1.5f);
    }

    /** 新的一波:先推进保底计数,再进场。继续游戏重打同一波时只走 enterWave。 */
    void startWave(int w) {
        tickGuaranteedDrops();
        enterWave(w);
    }

    /** 各类保底掉落的波次计数,每波只推进一次。波次越高,道具的保底间隔越长(见 DropRules),钻石不变。 */
    private void tickGuaranteedDrops() {
        // 技能保底:前期每 3~6 波其中一波必掉 1 个 S(一窗一个,不管当前有几个,满 5 才不掉)
        if (--waveSkillCounter <= 0) {
            waveSkillCounter = DropRules.wait(3 + rnd.nextInt(4), DropRules.keep(PU_SKILL, wave));
            if (skillStock < SKILL_CAP) skillDue = true;
        }
        if (--waveShieldCounter <= 0) {          // 护盾 D 保底:前期每 2~3 波一个
            waveShieldCounter = DropRules.wait(2 + rnd.nextInt(2), DropRules.keep(PU_SHIELD, wave));
            shieldDue = true;
        }
        if (--waveHCounter <= 0) {               // H 保底:前期每 4~7 波
            waveHCounter = DropRules.wait(4 + rnd.nextInt(4), DropRules.keep(PU_LIFE, wave));
            hDue = true;
        }
        if (--waveDiaCounter <= 0) {             // 钻石保底 3~6 波
            waveDiaCounter = 3 + rnd.nextInt(4);
            diaDue = true;
        }
        if (--waveBombCounter <= 0) {            // 炸弹保底:前期每 4~7 波
            waveBombCounter = DropRules.wait(4 + rnd.nextInt(4), DropRules.keep(PU_BOMB, wave));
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
        if (level != null) return;      // 闯关不存局内进度,更不能覆盖无尽模式的存档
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
    void applyLoadout() {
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
        // 换成僚机位更少的战机:多出来的收回库存
        for (int i = wings.size() - 1; i >= 0; i--) if (wings.get(i).slot >= shipSlots) wings.remove(i);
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
            else if (inited && state == ST_CLEAR) updateClear(dt);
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
        updateEffects(dt);
        if (bombCooldown > 0) bombCooldown -= dt;
        if (coinSndCd > 0) coinSndCd -= dt;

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
        if (player.muzzle > 0) player.muzzle -= dt;
        // 停火期间(Boss 入场/变身/死亡爆炸)护盾、暴走与技能计时一并暂停,恢复开火才继续
        if (!hold) {
            if (shieldT > 0) shieldT -= dt;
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
                    player.fireTimer += (shipIdx == 3) ? gunInterval() : skillInterval();
                } else {
                    firePlayer();
                    player.fireTimer += gunInterval();
                }
            }
        } else if (player.fireTimer < 0.08f) {
            player.fireTimer = 0.08f;   // 停火期间不积攒射击
        }

        // 光束僚机统一节拍:火力每升一级发射得更勤;暴走时不看节拍,一直照射(见 Wing.update)
        beamFire = false;
        if (holdFire()) {
            beamTimer = Math.max(beamTimer, BEAM_CHARGE);
        } else {
            float gap = BEAM_GAP[weapon - 1];
            beamTimer = overdriveT > 0 ? gap : Math.min(beamTimer, gap) - dt;     // 暴走时持续照射,结束后重新计时
            if (beamTimer <= 0) {
                beamTimer += gap;
                beamFire = true;
            }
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

        // 坚持关倒计时(坠毁动画期间暂停)
        if (level != null && level.goal == Levels.SURVIVE && toSpawn > 0 && bannerTimer <= 0 && playerDeathT <= 0) {
            surviveT -= dt;
            if (surviveT <= 0) endSurvive();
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
                escaped++;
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
                    : (b.y < -40 * S
                            || b.x < -40 * S || b.x > W + 40 * S);
            if (gone) pBullets.remove(i);
        }
        for (int i = eBullets.size() - 1; i >= 0; i--) {
            Bullet b = eBullets.get(i);
            if (b.move != MV_NONE && steer(b, dt)) {
                eBullets.remove(i);
                continue;
            }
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

        updateParticles(dt);

        collide();

        // Boss 波必须等 Boss 被召唤并击败后才算清场
        if (bannerTimer <= 0 && toSpawn == 0 && enemies.isEmpty() && !(bossWave && !bossSpawned)) {
            // Boss 清场后:等爆出的金币/道具被吸入(或超时)再推进
            if (postBossWait > 0f) {
                postBossWait -= dt;
                if (postBossWait > BOSS_WAIT - BOSS_PAUSE
                        || (!coins.isEmpty() || !powerUps.isEmpty()) && postBossWait > 0f) {
                    return;   // 仍在收集,暂不进入下一波 / 补给站
                }
                postBossWait = -1;
            }
            if (level != null) {
                if (playerDeathT <= 0) endSquad();
                return;
            }
            int next = wave + 1;
            if (isShopWave(next)) {
                enterShop(next);
            } else {
                startWave(next);
            }
        }
    }

    /** 闪电、闪屏、震动和炸弹冲击波的衰减。 */
    private void updateEffects(float dt) {
        for (int i = zaps.size() - 1; i >= 0; i--) {
            float[] z = zaps.get(i);
            z[4] -= dt;
            if (z[4] <= 0) zaps.remove(i);
        }
        if (flashTimer > 0) flashTimer -= dt;
        if (shakeTimer > 0) shakeTimer -= dt;
        if (enrageFlash > 0) enrageFlash -= dt;
        if (bombRingT >= 0) {
            bombRingT += dt;
            if (bombRingT > 0.6f) bombRingT = -1;
        }
    }

    private void updateParticles(float dt) {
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
    }

    /** 进入友方补给站,离开后开始第 next 波。 */
    void enterShop(int next) {
        wave = next;
        state = ST_SHOP;
        shopPeakHpMax = hpMax;
        shopMenu = false;
        shopExiting = false;
        shopApproachT = 0;
        // 清空残留弹幕 / 导弹 / 漂浮文字 / 闪电,避免补给站滞留
        eBullets.clear();
        pBullets.clear();
        missiles.clear();
        particles.clear();
        zaps.clear();
        bankCoins();   // 不在补给站冻结
        saveIfActive();
        snd.play(SoundManager.POWERUP);
    }

    /** 场上的金币和钻石直接入账。 */
    private void bankCoins() {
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
    }

    /** 是否补给站波:第 35 波前每 10 波(11/21/31),之后每 5 波(36/41/46…)。 */
    boolean isShopWave(int next) {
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

    /** 技能伤害的基准(= 2 或 1 × pDmgMult × 攻击系数)。主炮弹幕怎么改都不影响它,大招威力保持不变。 */
    private float normalShotDmg() {
        int d = (shipIdx == 2 || shipIdx == 5 || shipIdx == 6) ? 2 : 1;   // 雷霆/湮灭者/堡垒 2,其余 1
        return d * pDmgMult * shipAtkMult;
    }

    /** 玩家是否免伤:受击无敌 / 护盾 / 阵亡爆炸 / 大招释放期间。 */
    boolean playerInvuln() {
        return player.invincible > 0 || shieldT > 0 || playerDeathT > 0 || skillActiveT > 0
                || (boss != null && boss.entering);   // Boss 入场期间无敌:敌弹直接穿过,开打后解除
    }

    /** 编队(僚机)是否免伤:护盾 / 大招释放期间。 */
    boolean wingInvuln() {
        return shieldT > 0 || skillActiveT > 0
                || (boss != null && boss.entering);   // Boss 入场期间僚机同样无敌
    }

    /** 各战机射速系数(快射型 <1,重炮型 >1);技能伤害也按它折算。 */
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

    /** 主炮两次开火的间隔:赤焰拆成三倍频率的连射;雷霆连打三次、停一下,平均射速不变。 */
    private float gunInterval() {
        float t = fireInterval();
        if (shipIdx == 1) return t / 3f;
        if (shipIdx == 2) return t * (shootTick % 3 == 0 ? 2.2f : 0.4f);
        return t;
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
            w.hp = Ships.WING_HP[wingType];   // 僚机固定血量(按种类 100~275,无血条)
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
        float beamT;            // 光束:这次照射还剩几秒
        float beamTick;         // 暴走:离下一次造成伤害还有几秒
        float beamLen;          // 光束此刻的长度,从机头迅速伸出
        final ArrayList<Enemy> beamHits = new ArrayList<Enemy>();    // 这次照射已经打过的敌机

        /** 光束伸长:平时最长占屏幕的 BEAM_LEN,暴走时一直射到屏幕顶端;暴走结束后保持原样直到收掉。 */
        void growBeam(float dt) {
            float toTop = y - 16 * GameWorld.this.S, most = overdriveT > 0 ? toTop : H * BEAM_LEN;
            if (beamLen < most) beamLen = Math.min(most, beamLen + H * BEAM_LEN / BEAM_GROW * dt);
            else if (overdriveT > 0) beamLen = most;
        }

        /** 照射中的光束:跟着僚机移动,贯穿碰到的敌机,并抵消敌弹。 */
        void burn() {
            float half = 8 * GameWorld.this.S, bottom = y - 16 * GameWorld.this.S, top = bottom - beamLen;
            for (int i = eBullets.size() - 1; i >= 0; i--) {
                Bullet b = eBullets.get(i);
                if (Math.abs(b.x - x) < half + b.r && b.y + b.r > top && b.y - b.r < bottom) {
                    spark(b.x, b.y);
                    eBullets.remove(i);
                }
            }
            for (int j = enemies.size() - 1; j >= 0; j--) {
                Enemy e = enemies.get(j);
                float reach = e.r * 0.8f;
                if (e.y < -10 * GameWorld.this.S || Math.abs(e.x - x) >= reach + half || e.y + reach < top || e.y - reach > bottom
                        || beamHits.contains(e)) continue;
                beamHits.add(e);
                hurtEnemy(e, BEAM_DMG * pDmgMult * odMult());
                spark(x, e.y + e.r * 0.5f);
                if (e.hp <= 0) killEnemy(j, e);
            }
        }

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

            // 补给站和过关演出期间:只跟随移动,不开火、不放光束
            if (state == ST_SHOP || state == ST_CLEAR) {
                beamT = 0;
                return;
            }
            // Boss 入场仪式:僚机同样停火
            if (holdFire()) {
                beamT = 0;
                if (fireTimer < 0.2f) fireTimer = 0.2f;
                return;
            }

            float od = overdriveT > 0 ? 0.5f : 1f;        // 机炮/散射/穿甲/导弹僚机:暴走射速加强(2x 频率)
            if (type == 4) {
                // 电弧:链式闪电,跳劈最多 3 个目标
                fireTimer -= dt;
                if (fireTimer <= 0) {
                    fireTimer = overdriveT > 0 ? ARC_GAP_RAGE : ARC_GAP;
                    Enemy t1 = nearestEnemy(x, y);
                    float range = (overdriveT > 0 ? ARC_REACH_RAGE : ARC_REACH) * S;
                    if (t1 != null && dist2(x, y, t1.x, t1.y) < range * range) {
                        zap(x, y - 20 * S, t1.x, t1.y, true);
                        zapHit(t1, 4 * pDmgMult * odMult());
                        Enemy t2 = nearestTo(t1.x, t1.y, 300 * S, t1, null);
                        if (t2 != null) {
                            zap(t1.x, t1.y, t2.x, t2.y, true);
                            zapHit(t2, 3 * pDmgMult * odMult());
                            Enemy t3 = nearestTo(t2.x, t2.y, 300 * S, t1, t2);
                            if (t3 != null) {
                                zap(t2.x, t2.y, t3.x, t3.y, true);
                                zapHit(t3, 2 * pDmgMult * odMult());
                            }
                        }
                        snd.play(SoundManager.HIT, 0.5f);
                    }
                }
                return;
            }
            if (type == 3) {
                // 光束:从机头射出一条 BEAM_LEN 长的光束,照射 BEAM_TIME 后收掉;暴走期间一直照着
                boolean hold = overdriveT > 0;
                if (beamFire || hold && beamT <= 0) {
                    beamT = BEAM_TIME;
                    beamLen = 0;
                    beamTick = BEAM_TICK;
                    beamHits.clear();
                }
                if (beamT > 0) {
                    beamT -= dt;
                    growBeam(dt);
                    if (hold) {
                        beamT = Math.max(beamT, BEAM_HOLD);
                        beamTick -= dt;
                        if (beamTick <= 0) {
                            beamTick += BEAM_TICK;
                            beamHits.clear();
                        }
                    }
                    burn();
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
                    boolean rage = overdriveT > 0;      // 暴走:一次两枚,各找各的目标
                    Enemy first = nearestEnemy(x, y);
                    for (int k2 = 0; k2 < (rage ? 2 : 1) && missiles.size() < (rage ? 20 : 10); k2++) {
                        Missile m = new Missile();
                        m.x = x + (rage ? (k2 * 2 - 1) * 9 * S : 0);
                        m.y = y;
                        m.vx = 0;
                        m.vy = -1;
                        Enemy other = k2 == 1 && first != null ? nearestTo(x, y, 2 * H, first, null) : null;
                        m.target = other != null ? other : first;
                        missiles.add(m);
                        if (k2 == 0) snd.play(SoundManager.MISSILE, 0.35f);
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
        int every = shipIdx == 1 ? 6 : shipIdx == 2 ? 3 : 2;   // 射速差别大,开火声保持相近的节奏
        if (shootTick % every == 0) snd.play(SoundManager.SHOOT, 0.4f);
    }

    /**
     * 各战机的发射方式(7 架互不相同),以 cx 为中心(幽灵分身复用同一套)。
     * 区别只在节奏、排列和飞行方向;子弹一律是原来的长条样子和大小。
     */
    private void firePattern(float cx) {
        float bs = -1180 * S;   // 子弹初速
        float x = cx, y = player.y - 40 * S * shipScale;
        float late = bs * Math.max(0, -player.fireTimer);     // 补上这一帧里晚开火的距离,连射的间距才均匀
        switch (shipIdx) {
            case 1: { // 赤焰:左右摆动的连射;2 级起两股交叉,4 级起中间再加一股
                float off = (float) Math.sin(shootTick * 0.75) * (18 + 5 * weapon) * S;
                int streams = weapon == 1 ? 1 : 2;
                boolean mid = weapon >= 4;
                float dmg = (weapon + 2) / 3f / (mid ? 2.5f : streams);   // 每秒总伤害与原来一排 weapon+2 发相同
                for (int i = 0; i < streams; i++) addPBullet(x + (i == 0 ? off : -off), y + late, 0, bs * 1.08f, dmg, 1f);
                if (mid && shootTick % 2 == 0) addPBullet(x, y + late - 10 * S, 0, bs * 1.08f, dmg, 1f);
                break;
            }
            case 2: { // 雷霆:三连点射,一排重弹连打三次再停一下(单发伤害 x2)
                int n = 1 + (weapon + 1) / 2;
                float gap = 32 * S;
                float x0 = x - gap * (n - 1) / 2f;
                for (int i = 0; i < n; i++) addPBullet(x0 + i * gap, y + late, 0, bs * 0.92f, 2, 1.5f);
                break;
            }
            case 3: { // 幽灵:扇形散射,前后两排交错补空(从各自方向偏移出膛,绝不交叉)
                int n = weapon + 3;                          // 平均发数;两排总取奇数,正前方永远有一发
                if (n % 2 == 0) n += (shootTick & 1) == 0 ? -1 : 1;
                for (int i = 0; i < n; i++) {
                    double a = (i - (n - 1) / 2.0) * 0.085;
                    float vx = (float) (Math.sin(a) * -bs);
                    float vy = (float) (Math.cos(a) * bs);
                    float ox = x + (float) Math.sin(a) * 22 * S;   // 出膛点与方向同侧
                    addPBullet(ox, y, vx, vy);
                }
                break;
            }
            case 4: { // 星河旗舰:人字形弹墙,3 级起两翼加斜射
                int n = 5 + (weapon - 1) / 2 * 2;            // 5 / 5 / 7 / 7 / 9 发,保证正中有箭头
                boolean wingShots = weapon >= 3;
                float dmg = (weapon + 3 - (wingShots ? 0.8f : 0)) / n;
                for (int i = 0; i < n; i++) {
                    int o = i - n / 2;
                    addPBullet(x + o * 24 * S, y + Math.abs(o) * 14 * S, 0, bs, dmg, 1f);
                }
                if (wingShots) {
                    addPBullet(x - 64 * S, y + 30 * S, bs * 0.3f, bs * 0.95f, 0.4f, 1f);
                    addPBullet(x + 64 * S, y + 30 * S, bs * -0.3f, bs * 0.95f, 0.4f, 1f);
                }
                break;
            }
            case 5: { // 湮灭者:一排贯穿重弹排成弧形,边飞边向两侧散开
                int n = weapon + (weapon >= 3 ? 3 : 1);      // 2 / 3 / 6 / 7 / 8 发,与原来相同
                for (int i = 0; i < n; i++) {
                    float o = i - (n - 1) / 2f;
                    addPBullet(x + o * 28 * S, y + o * o * 7 * S, o * 30 * S, bs * 0.85f, 2, 2.0f).pierce = FULL_PIERCE;
                }
                break;
            }
            case 6: { // 堡垒轰炸机:前后两排交错的重弹,后一排正好补前一排的空
                int n = BOMB_ROWS[weapon - 1][shootTick & 1];
                for (int i = 0; i < n; i++) {
                    addPBullet(x + (i - (n - 1) / 2f) * 62 * S, y, 0, bs * 0.85f, 4, 1.6f);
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

    private static final int[][] BOMB_ROWS = {{1, 2}, {1, 3}, {2, 3}, {2, 4}, {3, 4}};       // 堡垒前后两排各几发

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
            zap(fx, fy, cur.x, cur.y, false);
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
        if (missiles.size() >= (overdriveT > 0 ? 24 : 12)) return;    // 暴走时导弹僚机也在猛射,上限一起放宽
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

    /** 一段闪电;wing = 电弧僚机放的,画得又细又淡,大招的保持原来的亮度。 */
    private void zap(float x1, float y1, float x2, float y2, boolean wing) {
        zaps.add(new float[]{x1, y1, x2, y2, 0.12f, wing ? 1 : 0});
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

    private Bullet addPBullet(float x, float y, float vx, float vy, float dmg, float rScale) {
        Bullet b = new Bullet();
        b.x = x;
        b.y = y;
        b.vx = vx;
        b.vy = vy;
        b.r = 7 * S * rScale;
        b.kind = 0;
        b.dmg = dmg;
        pBullets.add(b);
        return b;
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

    /** 按角度和速度发一颗 Boss 子弹。 */
    private Bullet bossShot(float x, float y, double a, float speed, int kind) {
        return addEBullet(x, y, (float) Math.cos(a) * speed, (float) Math.sin(a) * speed, kind, true);
    }

    /** 特殊飞法的敌弹(MV_*)每帧转向;返回 true 表示这颗已经炸开,该移除了。 */
    private boolean steer(Bullet b, float dt) {
        b.life -= dt;
        switch (b.move) {
            case MV_CURVE: {            // 边飞边拐弯,时间到后直飞
                if (b.life <= 0) {
                    b.move = MV_NONE;
                    break;
                }
                double cos = Math.cos(b.turn * dt), sin = Math.sin(b.turn * dt);
                float vx = b.vx;
                b.vx = (float) (vx * cos - b.vy * sin);
                b.vy = (float) (vx * sin + b.vy * cos);
                break;
            }
            case MV_DIVE:               // 散开、减速、悬停,然后冲向战机
                if (b.life > 0) {
                    float k = Math.max(0f, 1f - 2.2f * dt);
                    b.vx *= k;
                    b.vy *= k;
                } else {
                    double a = Math.atan2(player.y - b.y, player.x - b.x);
                    b.vx = (float) Math.cos(a) * b.speed2;
                    b.vy = (float) Math.sin(a) * b.speed2;
                    b.kind = 2;
                    b.move = MV_NONE;
                }
                break;
            case MV_DROP:               // 先横向铺开,再整排落下
                if (b.life <= 0) {
                    b.vx = 0;
                    b.vy = b.speed2;
                    b.move = MV_NONE;
                }
                break;
            default:                    // MV_BURST:时间到炸成一圈
                if (b.life <= 0) {
                    for (int k = 0; k < 10; k++) bossShot(b.x, b.y, Math.PI * 2 * k / 10 + b.turn, b.speed2, 2);
                    explosion(b.x, b.y, 0xFFFF4081, 5, 0.6f);
                    return true;
                }
                break;
        }
        return false;
    }

    private Bullet addEBullet(float x, float y, float vx, float vy, int kind, boolean fromBoss) {
        Bullet b = new Bullet();
        b.x = x;
        b.y = y;
        b.vx = vx;
        b.vy = vy;
        b.r = 9 * S;
        b.kind = kind;
        b.fromBoss = fromBoss;
        eBullets.add(b);
        return b;
    }

    // ---- 敌机生成 ----

    private void spawnSomething() {
        if (level != null) {
            int[] mix = level.mix;
            int roll = rnd.nextInt(mix[0] + mix[1] + mix[2] + (toSpawn >= SQUADRON ? mix[3] : 0));
            if (roll >= mix[0] + mix[1] + mix[2]) {
                spawnSquadron();
                return;
            }
            toSpawn--;
            spawnEnemy(roll < mix[0] ? E_SMALL : roll < mix[0] + mix[1] ? E_MED : E_LARGE);
            return;
        }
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
        int n = SQUADRON;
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
        float pLarge = Math.min(0.08f + wave * 0.012f, 0.26f);
        float pMed = Math.min(0.26f + wave * 0.014f, 0.4f);
        float roll = rnd.nextFloat();
        spawnEnemy(roll < pLarge ? E_LARGE : roll < pLarge + pMed ? E_MED : E_SMALL);
    }

    private void spawnEnemy(int type) {
        float m = 70 * S;
        float x = m + rnd.nextFloat() * (W - 2 * m);
        Enemy e = new Enemy();
        float wm = waveHpMul();
        if (type == E_LARGE) {
            e.type = E_LARGE;
            e.r = 62 * S;
            e.hp = e.maxHp = (12 + wave * 1.6f) * hpMult * wm;
            e.vy = (70 + rnd.nextFloat() * 30) * S * spdMult;
            e.fireTimer = 1.2f / rateMult;
        } else if (type == E_MED) {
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

    // 通用招式:0环形 1双螺旋 2瞄准扇 3弹雨 4弹球 5十字旋转 6正反双螺旋
    // 专属招式(每种外形独有):7羽翼合拢 8蝠群俯冲 9虫卵炸裂 10晶格六边形 11缺口旋环 12蛛网 13舷炮齐射 14重炮连射
    /** 各 Boss 形象(variant,见 BossArt)的招式:初代 8 种是一招专属加两招通用,8 号以后是不同专属招式的搭配。没有两种完全相同。 */
    private static final int[][] BOSS_PATTERNS = {
            {7, 2, 0},      // 0 魔翼
            {8, 1, 2},      // 1 蝠翼
            {9, 3, 4},      // 2 甲虫
            {10, 5, 2},     // 3 六角晶体
            {11, 4, 1},     // 4 飞碟
            {12, 3, 5},     // 5 巨蛛
            {13, 2, 6},     // 6 棱形战舰
            {14, 0, 5},     // 7 巨炮台
            {9, 14, 1},     // 8 毒蝎
            {13, 9, 2},     // 9 铁颚
            {7, 11, 3},     // 10 狂鲨
            {8, 10, 2},     // 11 暗影
            {7, 8, 2},      // 12 血隼
            {10, 14, 5},    // 13 裂空
            {12, 9, 11},    // 14 深渊领主
            {13, 7, 1},     // 15 苍穹霸主
            {9, 10, 14},    // 16 炼狱魔王
            {8, 12, 4},     // 17 死亡使者
            {11, 7, 0},     // 18 末日审判
            {10, 13, 12},   // 19 湮灭之王
    };
    /** 大 Boss 进入二阶段后追加的招式(战舰本来就会双螺旋,换成十字旋转)。 */
    private static final int[] BOSS_RAGE = {6, 6, 6, 6, 6, 6, 5, 6, 6, 6, 6, 6, 6, 6, 6, 5, 6, 6, 6, 5};
    /** 好躲的 Boss(按自动试打的中弹次数选):无尽的头一个小 Boss 和头一个大 Boss 从这里面挑。 */
    private static final boolean[] GENTLE_BOSS = new boolean[BossArt.COUNT];
    static {
        for (int look : new int[]{0, 8, 11, 12, 13, 3, 7, 16, 18}) GENTLE_BOSS[look] = true;
    }

    /** 这一波的 Boss 是第几个名号(按本局打乱的顺序取,小/大各自轮完才重复)。 */
    private int bossIndex(int w) {
        if (level != null) return level.bossName;
        int idx = w % 10 == 0 ? w / 10 - 1 : (w - 5) / 10;
        idx = ((idx % 10) + 10) % 10;
        return w % 10 == 0 ? bigNameOrder[idx] : smallNameOrder[idx];
    }

    /** Boss 名号。 */
    private String bossNameForWave(int w) {
        if (level != null) return level.bossName(context);
        return Lang.text(context, (w % 10 == 0 ? Ships.BOSS_BIG : Ships.BOSS_SMALL)[bossIndex(w)]);
    }

    /** 这一波的 Boss 是否为大 Boss。 */
    private boolean bigBoss() {
        return level != null ? level.bigBoss : wave % 10 == 0;
    }

    private void spawnBoss() {
        bossSpawned = true;
        Enemy e = new Enemy();
        e.type = E_BOSS;
        boolean big = bigBoss();
        e.miniBoss = !big;
        e.r = (big ? 120 : 92) * S;
        e.variant = (big ? Ships.BOSS_BIG_LOOK : Ships.BOSS_SMALL_LOOK)[bossIndex(wave)];   // 名号决定形象和招式
        e.bossName = bossNameForWave(wave);
        // 小 Boss 一管血;大 Boss 两管血(总量更高,半血进二阶段)
        e.hp = e.maxHp = (big ? 360 + wave * 30 : 210 + wave * 16) * hpMult * waveHpMul()
                * (level != null ? level.bossHp : bossGrow());
        e.x = W / 2f;
        e.baseX = W / 2f;
        e.y = -e.r;
        e.entering = true;
        e.enterWarnT = 1.65f;      // 第一声后隔 1.65s 再响第二声警告(共两声)
        e.fireTimer = 1f;
        enemies.add(e);
        boss = e;
        if (level != null) {            // 还没发完的必掉道具,在 Boss 进场时一次补齐
            while (giftsGiven < level.gifts.length()) giveGift(W * (0.25f + 0.5f * rnd.nextFloat()), 60 * S);
        }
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
                if (b.touches(e)) {
                    if (b.hits != null && b.hits.contains(e)) continue;   // 贯穿弹不重复命中同一目标
                    // 僚机子弹:吃武器伤害(pDmgMult)与暴走 2x(odMult),但不吃技能倍率/战机攻击系数;主战机子弹全吃
                    float m = (b.tint != 0) ? odMult() : outMult() * shipAtkMult;
                    float dmg = b.dmg * pDmgMult * m;
                    hurtEnemy(e, dmg);
                    spark(b.x, b.y);
                    if (e.hp <= 0) killEnemy(j, e);
                    if (b.pierce > 0) {
                        b.pierce--;
                        if (b.hits == null) b.hits = new ArrayList<Enemy>();
                        b.hits.add(e);
                        continue;          // 同一帧可以贯穿多架
                    }
                    pBullets.remove(i);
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
        } else if (bombDue) {     // 炸弹保底:每 4~7 波其中一波必掉 1 个,一窗一个,不管当前库存
            bombDue = false;
            dropPowerUpKind(e.x, e.y - 40 * S, PU_BOMB);
        }
        float p = e.type == E_LARGE ? 0.45f : (e.type == E_MED ? 0.18f : 0.04f);
        if (level != null) p *= 0.4f;            // 闯关主要靠每关安排好的必掉道具
        if (rnd.nextFloat() < p) dropPowerUp(e.x, e.y);
        if (level != null) {
            dropGift(e);
            return;
        }
        // 临近清波若还没出过火力 / 僚机,强制掉落;波次越高,隔越多波才保底一次
        int remaining = toSpawn + enemies.size();
        if (waveP < 1 && remaining <= 4 && DropRules.weaponDue(wave)) {
            dropPowerUpKind(e.x, e.y - 30 * S, PU_WEAPON);
        } else if (waveW < 1 && remaining <= 2 && DropRules.wingDue(wave)) {
            dropPowerUpKind(e.x, e.y - 30 * S, PU_WING);
        }
    }

    /** Boss 死亡结算:移除、计分,并把全场剩下的金币/道具吸向战机。 */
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
        pullLoot();             // Boss 自己死后什么都不掉(无尽、闯关一样),只收走场上剩下的
        postBossWait = BOSS_WAIT;
    }

    /** 把全场金币和道具吸向战机。 */
    private void pullLoot() {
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
    }

    /** 普通敌机的三级货币掉落:铜币=1(必掉)/ 银币=10 / 金币=100。 */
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
        // 随机掉落不再产出炸弹(炸弹改为每 4~7 波保底 + Boss + 补给站)
        float roll = rnd.nextFloat();
        int kind;
        if (roll < 0.36f) kind = PU_WEAPON;        // P 占比再次下调(0.52→0.44→0.36)
        else if (roll < 0.74f) kind = PU_WING;     // W(0.38)
        else kind = PU_LIFE;                         // H(0.26)
        if (kind == PU_WING && waveW >= 2) kind = PU_WEAPON;   // 先换再筛:多出来的 W 变成 P,也要按 P 减少
        if (rnd.nextFloat() < keepRate(kind)) dropPowerUpKind(x, y, kind);
    }

    /** 无尽模式越往后道具越少;闯关由每关自己安排,不受影响。 */
    private float keepRate(int kind) {
        return level != null ? 1f : DropRules.keep(kind, wave);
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

    void playerHit(float dmg) {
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

    private static final float BOMB_COOLDOWN = 15f;
    /** 开局炸弹数,所有模式和难度都一样;无尽模式的「炸弹挂载」另外加。 */
    private static final int START_BOMBS = 3;

    /** 开局自带的僚机:没有,靠击坠掉落。 */
    int startWings() {
        return 0;
    }

    boolean hasBomb() {
        return bombs > 0;
    }

    void useBomb() {
        bombs--;
        bombCooldown = BOMB_COOLDOWN;
    }

    String bombCount() {
        return "×" + bombs;
    }

    boolean hasSkill() {
        return skillStock > 0;
    }

    void useSkill() {
        skillStock--;
    }

    String skillCount() {
        return "×" + skillStock;
    }

    private void doBomb() {
        if (!hasBomb() || bombCooldown > 0 || state != ST_PLAYING) return;
        if (boss != null && (boss.entering || boss.morphing)) return;   // Boss 进场 / 二阶段变身期间炸弹不可用
        useBomb();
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
                // 闯关的 Boss 更耐炸:每颗固定约四分之一血,否则开局 3 颗炸弹就能秒杀
                float dmg = level != null ? e.maxHp * (0.22f + rnd.nextFloat() * 0.06f)
                        : e.maxHp * (0.60f + rnd.nextFloat() * 0.15f) * decay;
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
        if (level != null) {            // 闯关失败:不进排行榜,不动无尽模式的存档
            flushCoins();
            snd.play(SoundManager.GAMEOVER);
            return;
        }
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

    // ================= 闯关 =================

    private void startLevel() {
        giftsGiven = escaped = 0;
        surviveT = level.seconds;
        starsNow = starsNew = 0;
        resultT = 0;
        enterSquad(0);
    }

    /** 本关的第 i 波(从 0 开始)。 */
    void enterSquad(int i) {
        squad = i;
        lootPulled = false;
        wave = level.power;
        bannerTimer = i == 0 ? INTRO_T : 2.2f;
        bossBanner = false;
        bossWave = level.goal == Levels.BOSS && i == level.squads.length - 1;
        bossSpawned = false;
        waveP = waveB = waveW = 0;
        toSpawn = level.goal == Levels.SURVIVE ? Integer.MAX_VALUE : level.squads[i];
        spawnInterval = level.interval;
        spawnTimer = 0.4f;
    }

    /** 一波打完:进下一波;最后一波先把掉落吸过来再结算。 */
    private void endSquad() {
        if (squad + 1 < level.squads.length) {
            enterSquad(squad + 1);
        } else if (!lootPulled) {
            lootPulled = true;
            bulletsToSparks();      // 已经赢了:残留弹幕不能再把战机打下来
            pullLoot();
            postBossWait = 3f;
        } else {
            completeLevel();
        }
    }

    /** 坚持到时间:场上敌机全部炸掉。 */
    private void endSurvive() {
        surviveT = 0;
        toSpawn = 0;
        bulletsToSparks();
        flashTimer = 0.3f;
        snd.play(SoundManager.BOMB);
        for (int j = enemies.size() - 1; j >= 0; j--) killEnemy(j, enemies.get(j));
    }

    /** 必掉道具:按已经离场的敌机数(击坠的和飞走的都算)平均分布,漏掉再多敌机也拿得到。 */
    private void dropGift(Enemy e) {
        int n = level.gifts.length();
        if (giftsGiven >= n || kills + escaped < level.expectedEnemies() * 0.85f * (giftsGiven + 1) / (n + 1)) return;
        giveGift(e.x, e.y - 40 * S);
    }

    private void giveGift(float x, float y) {
        dropPowerUpKind(x, y, "PBHWSD".indexOf(level.gifts.charAt(giftsGiven++)));   // 顺序与 PU_ 常量一致
    }

    /** 过关:星星和奖励立刻入账(演出中途退出也不会丢),然后播放胜利演出,最后才是结算。 */
    private void completeLevel() {
        Context ctx = getContext();
        bankCoins();
        starsNow = Levels.STAR_CLEAR | (revivesUsed == 0 ? Levels.STAR_SAFE : 0)
                | (hp >= hpMax * 0.5f ? Levels.STAR_HP : 0);
        starsNew = Prefs.addLevelStars(ctx, level.index, starsNow);
        int bonus = Integer.bitCount(starsNew) * Levels.STAR_DIAMONDS;
        Prefs.addDiamonds(ctx, bonus);
        runDiamonds += bonus;
        flushCoins();
        state = ST_CLEAR;
        winT = resultT = 0;
        winY = player.y;
        movePid = -1;
        pendingBomb = false;
        bannerTimer = 0;
        bulletsToSparks();
        powerUps.clear();
        skillActiveT = overdriveT = shieldT = 0;
        player.invincible = player.muzzle = 0;
        snd.play(SoundManager.POWERUP);
        snd.vibrate(120);
    }

    /** 胜利演出:战机稍微后退蓄力,再加速飞出屏幕上方;飞走后才显示结算,星空一直在动。 */
    private void updateClear(float dt) {
        gameTime += dt;
        updateEffects(dt);
        updateParticles(dt);
        if (winT >= WIN_T) {
            updateBackground(dt);
            resultT += dt;
            return;
        }
        float before = winT - LAUNCH_T;
        winT += dt;
        float fly = Math.max(0, winT - LAUNCH_T), back = Math.min(1, winT / LAUNCH_T);
        updateBackground(dt * (1 + 4 * clampF(Math.min(fly, (WIN_T - winT) / 0.4f), 0, 1)));
        float from = player.y;
        player.y = winY + 26 * S * back * (2 - back) - 1.3f * H * fly * fly;
        player.bank -= player.bank * Math.min(1f, dt * 10);
        for (int i = 0; i < wings.size(); i++) {
            Wing w = wings.get(i);
            w.y += player.y - from;     // 和战机同速,编队不散;update 只负责归位
            w.update(dt);
        }
        if (before <= 0 && fly > 0) snd.play(SoundManager.MISSILE);
        if (fly > 0 && player.y > -60 * S) exhaust();

        // 已经打出去的子弹继续飞走
        for (int i = pBullets.size() - 1; i >= 0; i--) {
            Bullet b = pBullets.get(i);
            b.x += b.vx * dt;
            b.y += b.vy * dt;
            if (b.y < -40 * S || winT >= WIN_T) pBullets.remove(i);
        }
        for (int i = missiles.size() - 1; i >= 0; i--) {
            Missile m = missiles.get(i);
            m.update(dt);
            if (m.y < -60 * S || winT >= WIN_T) missiles.remove(i);
        }
    }

    /** 加速时尾焰甩出的光点。 */
    private void exhaust() {
        Particle p = new Particle();
        p.kind = P_STREAK;
        p.x = player.x + (rnd.nextFloat() - 0.5f) * 44 * S * shipScale;
        p.y = player.y + 60 * S * shipScale;
        p.vy = (420 + rnd.nextFloat() * 380) * S;
        p.maxLife = p.life = 0.35f + rnd.nextFloat() * 0.25f;
        p.size = (2 + rnd.nextFloat() * 2.5f) * S;
        p.color = rnd.nextFloat() < 0.4f ? 0xFFFFF176 : 0xFFFFA726;
        particles.add(p);
    }

    /** 过关演出时尾焰加长的倍率,平时为 0。 */
    private float thrust() {
        return state == ST_CLEAR ? 1.6f * clampF((winT - LAUNCH_T * 0.6f) / 0.4f, 0, 1) : 0;
    }

    /** 战斗画面和暂停菜单里的进度:无尽是第几波,闯关是本关第几波或剩余秒数。 */
    private String progressText() {
        if (level == null) return t(R.string.hud_wave, wave);
        if (level.goal == Levels.SURVIVE) return t(R.string.hud_seconds, (int) Math.ceil(surviveT));
        return t(R.string.hud_wave, squad + 1);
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
        float dmg = 1;
        int pierce;      // 贯穿次数(湮灭者波动炮);FULL_PIERCE 表示完全贯穿
        ArrayList<Enemy> hits;   // 贯穿弹已经打过的敌机
        int tint;        // 我方子弹专属配色(0=用战机配色,非 0=僚机自身配色)
        float life;      // 地雷引信 / 特殊飞法的剩余时间
        int move;        // 敌弹特殊飞法 MV_*
        float turn;      // 拐弯:每秒转多少弧度;会炸开的弹:起始角
        float speed2;    // 悬停 / 铺开 / 炸开之后的速度
        boolean fromBoss;
        boolean bounce;  // 弹球:碰屏幕边缘反弹
        int bounceLeft;  // 剩余反弹次数
        boolean homing;  // 苍隼羽刃大招:自动追踪敌机
        boolean dart;    // 羽刃外形(自定义绘制)
        Enemy homeTarget;

        boolean touches(Enemy e) {
            float rr = e.r * 0.8f + r;
            return dist2(x, y, e.x, e.y) < rr * rr;
        }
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

    private class Planet {
        float x, y, r, vy;
        RadialGradient shader;
        int ringColor;
    }

    class Enemy {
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
        int salvo;          // 重炮:这一轮还剩几发;蛛网:已发几排
        int gunSide = 1;    // 重炮:左右炮管轮流
        float aimA;         // 重炮:这一轮锁定的角度
        float gapX = 0.5f;  // 缺口旋环 / 舷炮:缺口位置(0 最左,1 最右)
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

        /** 机头朝向:偏离正下方多少度。只影响画面,碰撞一直按圆算。 */
        float heading() {
            if (type == E_SWOOP) {              // 沿弧线的切线方向
                float k = Math.max(0, Math.min(1, t / swoopDur));
                return turnTo((1 - k) * (p1x - p0x) + k * (p2x - p1x), (1 - k) * (p1y - p0y) + k * (p2y - p1y));
            }
            if (type == E_DIVER && mode == 1) {  // 锁定时很快转向战机
                return turnTo(player.x - x, player.y - y) * Math.min(1f, (0.5f - aimTimer) / 0.2f);
            }
            if (type == E_DIVER && mode == 2) return turnTo(dashVx, dashVy);
            if (type == E_SMALL && swayAmp > 0) {  // 左右摆动时顺势侧倾
                return 0.6f * turnTo((float) Math.cos(t * swayW) * swayW * swayAmp, vy);
            }
            return 0;
        }

        private float turnTo(float dx, float dy) {
            float a = (float) Math.toDegrees(Math.atan2(dy, dx)) - 90;
            return a < -180 ? a + 360 : a;
        }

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

        /** 缺口换个位置:每次只挪一小段,来得及飞过去。 */
        void moveGap(float most) {
            float d = (0.3f + rnd.nextFloat() * 0.7f) * most * (rnd.nextBoolean() ? 1 : -1);
            if (gapX + d < 0 || gapX + d > 1) d = -d;
            gapX = clampF(gapX + d, 0, 1);
        }

        /** 各外形的专属招式;二阶段(enraged)更密更快。 */
        void signature(int pat, float bv) {
            double down = Math.PI / 2;
            switch (pat) {
                case 7: {       // 魔翼·羽翼合拢:两翼撒出羽毛,先张开再向中间收拢
                    fireTimer = (enraged ? 0.85f : 1.15f) / rateMult;
                    int n = enraged ? 6 : 5;
                    for (int side = -1; side <= 1; side += 2) {
                        for (int k = 0; k < n; k++) {
                            Bullet b = bossShot(x + side * r * 0.85f, y, down - side * (0.15 + k * 0.22), bv * (1.1f - k * 0.04f), 1);
                            b.move = MV_CURVE;
                            b.turn = side * 0.75f;
                            b.life = 1.3f;
                        }
                    }
                    break;
                }
                case 8: {       // 蝠翼·蝠群俯冲:四散悬停,再一只接一只扑向战机
                    fireTimer = (enraged ? 1.5f : 1.8f) / rateMult;
                    int n = enraged ? 14 : 11;
                    for (int i = 0; i < n; i++) {
                        double a = Math.PI * 2 * i / n + rnd.nextFloat() * 0.5;
                        Bullet b = bossShot(x + (i % 2 == 0 ? r : -r) * 0.7f, y, a, bv * (1.1f + rnd.nextFloat()), 3);
                        b.move = MV_DIVE;
                        b.life = 0.8f + i * 0.1f;
                        b.speed2 = bv * 1.3f;
                    }
                    break;
                }
                case 9: {       // 甲虫·虫卵炸裂:抛下几颗大子弹,半空炸成一圈
                    fireTimer = (enraged ? 0.85f : 1.05f) / rateMult;
                    int n = enraged ? 4 : 3;
                    for (int k = 0; k < n; k++) {
                        float o = k - (n - 1) / 2f;
                        Bullet b = bossShot(x + o * r * 1.2f, y + r * 0.3f, down - o * 0.6 + (rnd.nextFloat() - 0.5f) * 0.3, bv * 0.95f, 2);
                        b.r = 15 * S;
                        b.move = MV_BURST;
                        b.life = 0.7f + rnd.nextFloat() * 0.5f;
                        b.turn = rnd.nextFloat();
                        b.speed2 = bv * 0.8f;
                    }
                    break;
                }
                case 10: {      // 六角晶体·晶格:一圈圈扩大的六边形,每圈转一个角度
                    fireTimer = (enraged ? 0.85f : 1.05f) / rateMult;
                    spiralA += Math.PI / 12;
                    for (int side = 0; side < 6; side++) {
                        for (int j = 0; j < 6; j++) {
                            double f = (j / 6.0 - 0.5) * Math.PI / 3, a = spiralA + side * Math.PI / 3 + f;
                            bossShot(x, y, a, (float) (bv * 0.95 * Math.cos(Math.PI / 6) / Math.cos(f)), 3);
                            if (enraged && j % 2 == 0) bossShot(x, y, a, (float) (bv * 0.7 * Math.cos(Math.PI / 6) / Math.cos(f)), 2);
                        }
                    }
                    break;
                }
                case 11: {      // 飞碟·缺口旋环:密密一圈只留一个缺口,缺口每次挪位,整圈还在旋转
                    fireTimer = (enraged ? 0.8f : 0.95f) / rateMult;
                    moveGap(0.45f);
                    float turn = (rnd.nextBoolean() ? 1 : -1) * 0.12f;
                    // 缺口对准屏幕内的一点(扣掉途中拐弯的偏差),不会转到屏幕外面去
                    double gap = Math.atan2(H * 0.8f - y, W * (0.12f + 0.76f * gapX) - x) - turn * 1.1;
                    double half = enraged ? 0.17 : 0.2;
                    for (int i = -17; i <= 17; i++) {
                        double a = down + i * 0.1;
                        if (Math.abs(a - gap) < half) continue;
                        Bullet b = bossShot(x, y, a, bv, 1);
                        b.move = MV_CURVE;
                        b.turn = turn;
                        b.life = 1.5f;
                    }
                    break;
                }
                case 12: {      // 巨蛛·蛛网:八条蛛丝来回摆动,隔一会儿结一圈横丝
                    fireTimer = 0.19f;
                    salvo++;
                    spiralA += salvo / 9 % 2 == 0 ? 0.055f : -0.055f;
                    int n = enraged ? 9 : 8;
                    for (int i = 0; i < n; i++) bossShot(x, y, spiralA + Math.PI * 2 * i / n, bv * 0.95f, 3);
                    if (salvo % 7 == 0) {
                        for (int i = 0; i < 20; i++) bossShot(x, y, Math.PI * 2 * i / 20, bv * 0.75f, 1);
                    }
                    break;
                }
                case 13: {      // 棱形战舰·舷炮齐射:向两舷铺开一整排,留一个缺口整排落下
                    fireTimer = (enraged ? 1.15f : 1.35f) / rateMult;
                    moveGap(0.3f);
                    int n = 13, hole = 4, first = Math.round(gapX * (n - hole));
                    for (int i = 0; i < n; i++) {
                        if (i >= first && i < first + hole) continue;
                        float tx = W * (0.04f + 0.92f * i / (n - 1));
                        Bullet b = addEBullet(x, y + r * 0.2f, (tx - x) / 0.5f, 10 * S, 2, true);
                        b.move = MV_DROP;
                        b.life = 0.5f;
                        b.speed2 = bv * 0.95f;
                    }
                    break;
                }
                default: {      // 巨炮台·重炮连射:左右炮管轮流锁定,几排快弹连成直线
                    if (salvo <= 0) {
                        gunSide = -gunSide;
                        aimA = (float) Math.atan2(player.y - y, player.x - x - gunSide * r * 0.7f);
                        salvo = 6;
                    }
                    int lines = enraged ? 2 : 1;        // 正中一排,两边各 1 或 2 排
                    for (int k = -lines; k <= lines; k++) bossShot(x + gunSide * r * 0.7f, y + r * 0.5f, aimA + k * 0.24, bv * 1.45f, 2);
                    fireTimer = --salvo > 0 ? 0.07f : (enraged ? 0.4f : 0.55f) / rateMult;
                    break;
                }
            }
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
                        fireTimer = 0.5f;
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
                    pattern = 0;            // 二阶段从强化后的专属招式打起
                    salvo = 0;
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

            // 每个 Boss 用各自外形的招式轮换;换招要快,否则 Boss 被打死前只来得及出一招
            int[] rot = BOSS_PATTERNS[variant];
            int moves = rot.length + (enraged ? 1 : 0);
            patternTimer += dt;
            float cycle = enraged ? 3.4f : 3.8f;
            if (patternTimer > cycle) {
                patternTimer = 0;
                pattern = (pattern + 1) % moves;
                fireTimer = 0.4f;
                salvo = 0;
            }
            int pat = pattern < rot.length ? rot[pattern] : BOSS_RAGE[variant];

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
                case 7: case 8: case 9: case 10: case 11: case 12: case 13: case 14:
                    if (fireTimer <= 0) signature(pat, bv);
                    break;
                default: // 正反双螺旋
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
                    if (hasSkill() && skillActiveT <= 0 && !holdFire()) {
                        useSkill();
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
            } else if (level != null) {
                handleLevelResultTap(x, y);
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

    void handlePauseMenuTap(float x, float y) {
        if (hit(pauseRects[0], x, y)) {        // 继续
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
        if (level != null) {            // 闯关:直接重打本关
            flushCoins();
            movePid = -1;
            startGame(null);
            return;
        }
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

    private void handleLevelResultTap(float x, float y) {
        boolean win = state == ST_CLEAR;
        if (win && resultT < 0.6f) return;        // 画面刚弹出时还在拖战机,避免误触
        if (hit(overRects[0], x, y)) {            // 过关:下一关;失败:重打
            snd.play(SoundManager.CLICK);
            if (!win) {
                restartRun();
                return;
            }
            if (level.index + 1 < Levels.ALL.length) Prefs.setLevelView(getContext(), level.index + 1);
            finishActivity();                     // 回到选关页看下一关的简报
        } else if (hit(overRects[1], x, y)) {     // 返回选关
            snd.play(SoundManager.CLICK);
            finishActivity();
        } else if (win && hit(overRects[2], x, y)) {
            snd.play(SoundManager.CLICK);
            restartRun();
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

        if (backdrop != null) backdrop.release();
        backdrop = new Backdrop(W, H, S, rnd);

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
        backdrop.update(dt, rnd);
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
        paint.setAlpha(255);          // 上一帧最后画的可能是半透明文字,不还原的话背景会跟着变暗
        paint.setStyle(Paint.Style.FILL);
        backdrop.draw(c);       // 深空渐变和星云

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

        if (state != ST_CLEAR) {
            drawHud(c);
        } else if (winT < 0.3f) {      // 过关:战斗界面淡出
            int layer = c.saveLayerAlpha(0, 0, W, H, (int) (255 * (1 - winT / 0.3f)));
            drawHud(c);
            c.restoreToCount(layer);
        }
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
        else if (state == ST_CLEAR && winT < WIN_T) drawVictory(c);
        else if (state == ST_CLEAR) {
            int layer = c.saveLayerAlpha(0, 0, W, H, (int) (255 * clampF(resultT / 0.35f, 0, 1)));
            drawLevelClear(c);
            c.restoreToCount(layer);
        }
        else if (state == ST_GAMEOVER && level != null) drawLevelFailed(c);
        else if (state == ST_GAMEOVER) drawGameOver(c);
        else if (state == ST_REVIVE) drawRevive(c);
        else if (state == ST_SHOP) drawShop(c);
    }

    /** 僚机绘制(光束僚机发射前镜头会亮起来)。 */
    private void drawWingmen(Canvas c) {
        for (int i = 0; i < wings.size(); i++) {
            Wing w = wings.get(i);
            // 护盾:护住整个编队,给每架僚机也画上蓝色护罩
            if (shieldT > 0) {
                float br = 38 * S * (0.9f + 0.1f * (float) Math.sin(gameTime * 8));
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0x2240C4FF);
                c.drawCircle(w.x, w.y, br, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(3 * S);
                paint.setColor(0xAA40C4FF);
                c.drawCircle(w.x, w.y, br, paint);
                paint.setStyle(Paint.Style.FILL);
            }

            if (w.beamT > 0) drawBeam(c, w);
            // 光束:临发射前有蓄能光点
            else if (w.type == 3 && beamTimer < BEAM_CHARGE) {
                float chg = 1 - beamTimer / BEAM_CHARGE;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.argb((int) (180 * chg), 29, 233, 182));
                c.drawCircle(w.x, w.y - 26 * S, (3 + 5 * chg) * S, paint);
            }

            float r = 29 * S;
            art.wingFlame(c, w.type, w.x, w.y, r, 0.5f + 0.5f * (float) Math.sin(gameTime * 35 + i) + thrust());
            art.wing(c, w.type, w.x, w.y, r);
        }
    }

    /** 电弧闪电:抖动折线,每帧随机偏移更有电感;数值依次为外圈 / 芯的粗细、外圈 / 芯的不透明度、抖动幅度。 */
    private static final float[] ZAP_SKILL = {7, 2.5f, 90, 235, 24};
    private static final float[] ZAP_WING = {3, 1.3f, 28, 95, 14};

    private void drawZaps(Canvas c) {
        if (zaps.isEmpty()) return;
        paint.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < zaps.size(); i++) {
            float[] z = zaps.get(i);
            float k = z[4] / 0.12f;
            float[] look = z[5] > 0 ? ZAP_WING : ZAP_SKILL;
            float j = look[4] * S;
            float mx1 = (z[0] * 2 + z[2]) / 3 + (rnd.nextFloat() - 0.5f) * j;
            float my1 = (z[1] * 2 + z[3]) / 3 + (rnd.nextFloat() - 0.5f) * j;
            float mx2 = (z[0] + z[2] * 2) / 3 + (rnd.nextFloat() - 0.5f) * j;
            float my2 = (z[1] + z[3] * 2) / 3 + (rnd.nextFloat() - 0.5f) * j;
            path.reset();
            path.moveTo(z[0], z[1]);
            path.lineTo(mx1, my1);
            path.lineTo(mx2, my2);
            path.lineTo(z[2], z[3]);
            paint.setStrokeWidth(look[0] * S);
            paint.setColor(Color.argb((int) (look[2] * k), 255, 238, 88));
            c.drawPath(path, paint);
            paint.setStrokeWidth(look[1] * S);
            paint.setColor(Color.argb((int) (look[3] * k), 255, 255, 214));
            c.drawPath(path, paint);
        }
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawPlayer(Canvas c) {
        float x = player.x, y = player.y, size = 52 * S * shipScale;

        c.save();
        c.rotate(player.bank * 9, x, y);
        c.scale(1 - 0.22f * Math.abs(player.bank), 1, x, y);

        art.flame(c, shipIdx, x, y, size, 0.5f + 0.5f * (float) Math.sin(gameTime * 40) + thrust());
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
        if (state == ST_CLEAR) return;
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

            if (e.type != E_BOSS) {
                enemyArt.draw(c, paint, e.type, x, y, r, e.heading(), e.t, flash, e.type == E_DIVER && e.mode == 1,
                        e.type == E_SHIELD ? e.shield : e.type == E_MINER ? e.hvx : 0);
                if (e.type == E_DIVER && e.mode == 1) {
                    // 锁定警示线
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(2 * S);
                    paint.setColor(0x55FF5252);
                    c.drawLine(x, y, player.x, player.y, paint);
                    paint.setStyle(Paint.Style.FILL);
                } else if (e.type == E_SHIELD && e.shield > 0) {
                    float ratio = e.shield / e.maxShield;
                    int a2 = (int) (70 + 110 * ratio + 30 * Math.sin(e.t * 6));
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(3.5f * S);
                    paint.setColor(Color.argb(Math.min(255, a2), 100, 255, 218));
                    c.drawCircle(x, y, r * 1.12f, paint);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(Color.argb(28, 100, 255, 218));
                    c.drawCircle(x, y, r * 1.12f, paint);
                } else if (e.type == E_LARGE) {
                    drawHpBar(c, x, y - r * 1.15f, r * 1.4f, e.hp / e.maxHp);
                }

            } else { // BOSS(形象见 BossArt)
                r = r * e.morphScale;   // 变身期间体型脉冲
                bossArt.draw(c, paint, e.variant, x, y, r, e.t, e.enraged, flash);
                if (e.enraged) {
                    float pulse = 0.8f + 0.2f * (float) Math.sin(e.t * 9);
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

    /** 光束:从机头伸出去的一条。颜色、透明度和粗细是最初的样子(两层半透明绿色,没有白芯);收束时变细。 */
    private void drawBeam(Canvas c, Wing g) {
        float bottom = g.y - 16 * S, top = bottom - g.beamLen;
        float w = S * Math.min(1f, g.beamT / 0.12f) * (0.8f + 0.2f * (float) Math.sin(gameTime * 30));
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x331DE9B6);
        c.drawRoundRect(g.x - 10 * w, top, g.x + 10 * w, bottom, 10 * w, 10 * w, paint);
        paint.setColor(0xAA1DE9B6);
        c.drawRoundRect(g.x - 4 * w, top, g.x + 4 * w, bottom, 4 * w, 4 * w, paint);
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

        // 分数 + 波数(正中):同一块底板,上下两行共用一条中线
        float plateW = 204 * S, plateX = (W - plateW) / 2f, mid = W / 2f;
        art.panel(c, plateX, top + 18 * S, plateW, 80 * S, 0xD90F161D, Art.LINE, 12 * S, 2 * S);
        art.text(c, Lang.number(score), mid, top + 58 * S, 44 * S, Color.WHITE, Art.CENTER, Art.NUM, plateW - 24 * S);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Art.LINE);
        c.drawRect(mid - 78 * S, top + 66 * S, mid + 78 * S, top + 68 * S, paint);
        art.text(c, progressText(), mid, top + 90 * S, 22 * S, Art.SUB, Art.CENTER, Art.BOLD, plateW - 24 * S);

        // 金币(显示总库存持有量)+ 钻石,数字再大也不碰到中间的底板
        float moneyY = top + 74 * S;
        art.icon(c, Art.I_COIN, 35 * S, moneyY, 10 * S, Art.COIN);
        float cw = art.text(c, Lang.number(Prefs.getCoins(getContext()) + pendingBank),
                52 * S, moneyY + 8 * S, 24 * S, Art.COIN, Art.LEFT, Art.NUM, 104 * S);
        float dx = 52 * S + cw + 26 * S;
        art.icon(c, Art.I_DIAMOND, dx, moneyY, 11 * S, Art.DIAMOND);
        art.text(c, Lang.number(Prefs.getDiamonds(getContext())),
                dx + 17 * S, moneyY + 8 * S, 24 * S, Art.DIAMOND, Art.LEFT, Art.NUM, plateX - 10 * S - dx - 17 * S);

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
        boolean bombReady = hasBomb() && bombCooldown <= 0 && !(boss != null && (boss.entering || boss.morphing));
        drawRoundButton(c, bombBtn, Art.I_BOMB, Art.DIAMOND, bombReady, bombCooldown > 0, bombCount());
        if (bombCooldown > 0) {
            ring(c, bombBtn, 1 - bombCooldown / BOMB_COOLDOWN, Art.DIAMOND);
            art.text(c, String.valueOf((int) Math.ceil(bombCooldown)), bombBtn.centerX(), bombBtn.centerY() + 18 * S,
                    52 * S, Art.INK, Art.CENTER, Art.NUM, 90 * S);
        }

        // 技能按钮(激活中显示倒计时环与技能名)
        boolean active = skillActiveT > 0;
        drawRoundButton(c, skillBtn, Art.I_SKILL, Art.SKILL, active || hasSkill(), false, skillCount());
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
        art.wing(c, wingType, sx + 11 * S, H - 36 * S, 19 * S);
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
        boolean intro = level != null && squad == 0 && !bossBanner;     // 闯关开场
        float total = bossBanner ? 1.8f : intro ? INTRO_T : 2.2f;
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
            drawFitted(c, (bigBoss() ? dir("BOSS") : t(R.string.hud_mini_boss)) + "  " + bossNameForWave(wave),
                    W / 2f, topY + 150 * S, 44 * S, W - 48 * S);
        } else {
            paint.setTypeface(Art.HEAD);
            paint.setColor(a | Art.INK & 0xFFFFFF);
            drawFitted(c, intro ? dir(level.name(context)) : progressText(), W / 2f, y, 68 * S, W - 48 * S);
            if (intro) {
                paint.setTypeface(Typeface.DEFAULT_BOLD);
                paint.setColor(a | Art.COIN & 0xFFFFFF);
                drawFitted(c, dir(level.goalText(context)), W / 2f, y + 86 * S, 36 * S, W - 48 * S);
                paint.setTypeface(Typeface.DEFAULT);
                paint.setColor(a | Art.INK & 0xFFFFFF);
                drawHint(c, t(level.tip), y + 142 * S, 27);
            }
            float grow = clampF(t / 0.35f, 0, 1) * 130 * S;
            paint.setColor(a | Art.YELLOW & 0xFFFFFF);
            c.drawRect(W / 2f - grow, y + 28 * S, W / 2f + grow, y + 34 * S, paint);
        }
    }

    /** 过关演出的大字「胜利」,和波次横幅同一位置。 */
    private void drawVictory(Canvas c) {
        float y = H * 0.42f, pop = clampF(winT / 0.25f, 0, 1);
        int a = (int) (255 * Math.min(pop, clampF((WIN_T - winT) / 0.3f, 0, 1))) << 24;
        c.save();
        float k = 1 + 0.6f * (1 - pop) * (1 - pop);
        c.scale(k, k, W / 2f, y);
        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Art.HEAD);
        paint.setColor(a | Art.YELLOW & 0xFFFFFF);
        drawFitted(c, t(R.string.level_victory), W / 2f, y, 120 * S, W - 96 * S);
        c.restore();
        float grow = clampF((winT - 0.1f) / 0.35f, 0, 1) * 170 * S;
        paint.setColor(a | Art.INK & 0xFFFFFF);
        c.drawRect(W / 2f - grow, y + 38 * S, W / 2f + grow, y + 45 * S, paint);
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

    float ovX, ovY, ovScale = 1, ovH;

    void beginOverlay(Canvas c, float minHeight) {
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

    void endOverlay(Canvas c) {
        art.mirror = 0;
        c.restore();
    }

    boolean hit(RectF r, float x, float y) {
        return r.contains((x - ovX) / ovScale, (y - ovY) / ovScale);
    }

    /** 主操作按钮:黄底大字,可带一行小字。 */
    void drawPrimary(Canvas c, RectF r, float y, float h, String text, String sub) {
        art.panel(c, art.place(r, 40, y, 640, h), Art.YELLOW, 0, 26, 0);
        art.text(c, text, 360, y + h / 2 + (sub == null ? 17 : 1), 48, Art.ON_YELLOW, Art.CENTER, Art.HEAD, 580);
        if (sub != null) art.text(c, sub, 360, y + h / 2 + 41, 25, Art.ON_YELLOW_SUB, Art.CENTER, Art.BOLD, 580);
    }

    void drawSecondary(Canvas c, RectF r, float x, float y, float w, float h, String text, int color) {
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

    void drawPauseMenu(Canvas c) {
        c.drawColor(0xF00F161D);
        beginOverlay(c, 1040);
        float y = Math.max(0, (ovH - 1000) * 0.42f);
        art.text(c, t(R.string.pause_title), 360, y + 80, 68, Art.INK, Art.CENTER, Art.HEAD, 640);
        art.text(c, (level != null ? dir(ltr(level.code()) + "  ·  ") : "") + progressText() + "  ·  " + t(R.string.scores_score) + " " + Lang.number(score),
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
        drawSecondary(c, pauseRects[5], 40, y + 696, 640, 92, t(level != null ? R.string.level_list : R.string.pause_save_exit), Art.INK);
        paint.setColor(Art.MUTED);
        paint.setTypeface(Typeface.DEFAULT);
        drawHint(c, t(level != null ? R.string.level_exit_hint : R.string.pause_hint), y + 836, 23);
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

    /** 过关:三颗星、各目标是否达成、收获;一章打完再加一段剧情。 */
    private void drawLevelClear(Canvas c) {
        c.drawColor(0x990F161D);      // 半透明,后面的星空还在动
        beginOverlay(c, 1040);
        float y = Math.max(0, (ovH - 1000) * 0.42f);
        art.text(c, t(R.string.level_complete), 360, y + 76, 66, Art.INK, Art.CENTER, Art.HEAD, 640);
        art.text(c, dir(ltr(level.code()) + "  " + level.name(context)), 360, y + 122, 28, Art.SUB, Art.CENTER, Art.BOLD, 640);

        for (int i = 0; i < 3; i++) {
            float x = 360 + (i - 1) * 150, cy = y + (i == 1 ? 208 : 222);
            art.icon(c, Art.I_STAR, x, cy, 60, 0xFF26343F);
            float k = clampF((resultT - 0.2f - i * 0.25f) / 0.25f, 0, 1);      // 依次弹出
            if ((starsNow & 1 << i) != 0 && k > 0) {
                art.icon(c, Art.I_STAR, x, cy, 60 * (k + 0.5f * (float) Math.sin(k * Math.PI)), Art.YELLOW);
            }
        }
        art.panel(c, 40, y + 300, 640, 192, Art.PANEL, Art.LINE, 16, 2);
        for (int i = 0; i < 3; i++) {
            boolean got = (starsNow & 1 << i) != 0, isNew = (starsNew & 1 << i) != 0;
            float ry = y + 344 + i * 58;
            art.icon(c, got ? Art.I_CHECK : Art.I_STAR, 78, ry - 9, 14, got ? Art.GREEN : 0xFF46596A);
            art.text(c, t(Levels.STAR_TEXTS[i]), 110, ry + 1, 28, got ? Art.INK : Art.MUTED, Art.LEFT, Art.BOLD, 440);
            if (isNew) {
                float w = art.text(c, ltr("+" + Levels.STAR_DIAMONDS), 656, ry + 1, 28, Art.DIAMOND, Art.RIGHT, Art.NUM, 60);
                art.icon(c, Art.I_DIAMOND, 656 - w - 20, ry - 9, 13, Art.DIAMOND);
            }
        }
        String coinText = ltr("+" + Lang.number(runCoins));
        float cw = art.width(coinText, 32, Art.NUM);
        art.icon(c, Art.I_COIN, 360 - cw / 2 - 6, y + 531, 14, Art.COIN);
        art.text(c, coinText, 360 + 18, y + 542, 32, Art.COIN, Art.CENTER, Art.NUM, 300);

        if (level.chapterEnd()) {
            art.text(c, t(R.string.level_brief), 360, y + 592, 24, Art.SUB, Art.CENTER, Art.BOLD, 640);
            paint.setColor(Art.INK);
            paint.setTypeface(Typeface.DEFAULT);
            drawHint(c, t(Levels.CHAPTER_ENDS[level.chapter()]), y + 630, 26);
        }
        boolean more = level.index + 1 < Levels.ALL.length;
        drawPrimary(c, overRects[0], y + 744, 124, t(more ? R.string.level_next : R.string.level_list), null);
        if (more) {
            drawSecondary(c, overRects[1], 40, y + 888, 316, 92, t(R.string.level_list), Art.INK);
            drawSecondary(c, overRects[2], 364, y + 888, 316, 92, t(R.string.pause_restart), Art.INK);
        } else {
            overRects[1].setEmpty();
            drawSecondary(c, overRects[2], 40, y + 888, 640, 92, t(R.string.pause_restart), Art.INK);
        }
        endOverlay(c);
    }

    private void drawLevelFailed(Canvas c) {
        c.drawColor(0xF00F161D);
        beginOverlay(c, 980);
        float y = Math.max(0, (ovH - 860) * 0.42f);
        art.text(c, t(R.string.level_failed), 360, y + 76, 66, Art.RED, Art.CENTER, Art.HEAD, 640);
        art.text(c, dir(ltr(level.code()) + "  " + level.name(context)), 360, y + 122, 28, Art.SUB, Art.CENTER, Art.BOLD, 640);
        art.ship(c, shipIdx, 360, y + 262, 104, true);
        art.text(c, dir(level.goalText(context)), 360, y + 424, 32, Art.INK, Art.CENTER, Art.BOLD, 640);
        drawRunStats(c, y + 464);
        drawPrimary(c, overRects[0], y + 604, 128, t(R.string.pause_restart), null);
        drawSecondary(c, overRects[1], 40, y + 752, 640, 96, t(R.string.level_list), Art.INK);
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
