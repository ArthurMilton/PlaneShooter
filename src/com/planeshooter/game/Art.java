package com.planeshooter.game;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

/**
 * “航母甲板”画风:配色、切角面板、图标、战机外形,菜单页面与战斗画面共用。
 * 画笔可变,界面线程与游戏线程必须各用各的实例。
 */
final class Art {

    // ---- 配色。黄色只给每屏最重要的那个操作 ----
    static final int BG = 0xFF0F161D;
    static final int DECK = 0xFF18232D;
    static final int PANEL = 0xFF1D2A35;
    static final int RAISED = 0xFF2B3C4A;
    static final int DIM = 0xFF151F28;          // 暂不可用的面板
    static final int LINE = 0xFF34485A;
    static final int INK = 0xFFEDF2F5;
    static final int SUB = 0xFF9DB0BD;
    static final int MUTED = 0xFF7C8E9B;
    static final int YELLOW = 0xFFFFC72C;
    static final int ON_YELLOW = 0xFF1A1400;
    static final int ON_YELLOW_SUB = 0xFF4A3A00;
    static final int COIN = 0xFFFFD36A;
    static final int DIAMOND = 0xFF62D0FF;
    static final int GREEN = 0xFF7BD88F;        // 生命 / 提升
    static final int RED = 0xFFFF6B5E;          // 危险 / 不足
    static final int SKILL = 0xFFE58BFF;

    static final Typeface HEAD = Typeface.create("sans-serif-black", Typeface.NORMAL);
    static final Typeface NUM = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    static final Typeface BOLD = Typeface.DEFAULT_BOLD;
    static final Typeface PLAIN = Typeface.DEFAULT;

    static final Paint.Align LEFT = Paint.Align.LEFT, CENTER = Paint.Align.CENTER, RIGHT = Paint.Align.RIGHT;

    // ---- 图标 ----
    static final int I_COIN = 0, I_DIAMOND = 1, I_GEAR = 2, I_HANGAR = 3, I_RANK = 4, I_HELP = 5, I_BOMB = 6,
            I_GUN = 7, I_TIME = 8, I_WING = 9, I_SKILL = 10, I_REPAIR = 11, I_BACK = 12, I_NEXT = 13,
            I_PLUS = 14, I_SHIELD = 15, I_MAGNET = 16, I_CHECK = 17, I_STAR = 18, I_LOCK = 19;

    // ---- 战机外形:机头朝上的右半边轮廓(x,y 交替),左半边镜像 ----
    private static final float[][] HULL = {
            {0, -1, .2f, -.25f, .9f, .4f, .62f, .55f, .2f, .38f, .26f, .82f, 0, .62f},                    // 苍隼:后掠翼
            {0, -1, .16f, -.45f, .2f, -.02f, .8f, -.46f, .95f, -.22f, .55f, .32f, .24f, .42f,
                    .34f, .86f, .1f, .7f, 0, .76f},                                                      // 赤焰:前掠翼
            {0, -.5f, .1f, -.55f, .12f, -1, .26f, -1, .3f, -.35f, .66f, .06f, .68f, -.28f, .8f, -.28f,
                    .84f, .5f, .34f, .55f, .34f, .88f, 0, .7f},                                          // 雷霆:双磁轨炮
            {0, -.72f, .14f, -.42f, 1.02f, .42f, .8f, .5f, .62f, .34f, .4f, .58f, .2f, .4f, 0, .64f},    // 幽灵:飞翼
            {0, -1, .13f, -.62f, .28f, -.34f, .32f, -.66f, .42f, -.66f, .46f, -.05f, .66f, .12f,
                    .69f, -.24f, .78f, -.24f, 1.02f, .6f, .5f, .58f, .3f, .92f, 0, .72f},                // 星河旗舰:多炮管
            {0, -.36f, .1f, -.46f, .13f, -1, .34f, -.78f, .42f, -.08f, .98f, .28f, .86f, .66f,
                    .4f, .44f, .46f, .92f, .2f, .74f, 0, .82f},                                          // 湮灭者:双叉机头
            {0, -.85f, .2f, -.7f, .25f, -.2f, 1.12f, -.04f, 1.12f, .2f, .27f, .32f, .2f, .62f,
                    .48f, .8f, .48f, .96f, 0, .88f},                                                     // 堡垒:直翼四发
    };
    private static final float[][] ENGINES = {
            {0}, {-.2f, .2f}, {-.2f, .2f}, {0}, {-.2f, .2f}, {-.2f, .2f}, {-.62f, -.36f, .36f, .62f}};
    private static final int FORTRESS = 6, ANNIHILATOR = 5;

    // ---- 僚机外形:无人护航机,没有座舱,轮廓按武器区分(同样是右半边轮廓)----
    private static final float[][] DRONE = {
            {0, -.42f, .1f, -.46f, .1f, -1, .3f, -1, .3f, -.3f, .92f, .3f, .92f, .6f, .34f, .44f,
                    .26f, .76f, 0, .62f},                                                                // 机炮:并列双管
            {0, -1, .15f, -.94f, .19f, -.36f, .52f, -.86f, .76f, -.7f, .56f, -.12f, 1, .14f, .84f, .46f,
                    .32f, .36f, .22f, .74f, 0, .6f},                                                     // 散射:三管扇形
            {0, -.72f, .2f, -.42f, .24f, -.08f, 1, .04f, 1, .34f, .26f, .4f, .4f, .82f, 0, .68f},        // 导弹:平直翼挂弹
            {0, -1, .16f, -.72f, .5f, -.08f, .62f, .42f, .4f, .34f, .2f, .82f, 0, .66f},                 // 光束:菱形机身
            {0, .04f, .24f, -.1f, .42f, -.42f, .34f, -.98f, .74f, -.56f, .84f, .06f, .6f, .56f,
                    .3f, .62f, .24f, .84f, 0, .7f},                                                      // 电弧:双角电极
            {0, -.94f, .5f, -.2f, .35f, -.16f, .4f, .04f, 1, .42f, .92f, .7f, .42f, .56f, .32f, .84f,
                    0, .68f},                                                                            // 穿甲:破甲箭头
    };
    private static final float[][] DRONE_ENGINES = {{0}, {0}, {-.24f, .24f}, {0}, {-.26f, .26f}, {-.3f, .3f}};

    final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF box = new RectF();
    private final Path[] hulls = new Path[HULL.length], halves = new Path[HULL.length];
    private final Shader[] paints = new Shader[HULL.length], locked = new Shader[HULL.length];
    private final Path[] drones = new Path[DRONE.length], droneHalves = new Path[DRONE.length];
    private final Shader[] dronePaints = new Shader[DRONE.length];

    /** 从右往左的语言:大于 0 时把传入的横坐标按此宽度左右镜像。 */
    float mirror;
    /** 前进/后退箭头是否反向。 */
    boolean rtl;

    // ================= 文字 =================

    /** 画一行文字,超过 maxW 时缩小;返回实际宽度。 */
    float text(Canvas c, String s, float x, float y, float size, int color, Paint.Align align,
               Typeface face, float maxW) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(face);
        float w = UiUtil.fitText(p, s, size, maxW);
        p.setColor(color);
        if (mirror > 0) {
            x = mirror - x;
            if (align == LEFT) align = RIGHT;
            else if (align == RIGHT) align = LEFT;
        }
        p.setTextAlign(align);
        c.drawText(s, x, y, p);
        return w;
    }

    /** 压在彩色条上的文字:白字加深色描边(居中)。 */
    void outlined(Canvas c, String s, float x, float y, float size, float maxW) {
        p.setShader(null);
        p.setTypeface(NUM);
        p.setTextAlign(CENTER);
        UiUtil.fitText(p, s, size, maxW);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(size * .24f);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(BG);
        c.drawText(s, x, y, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        c.drawText(s, x, y, p);
    }

    float width(String s, float size, Typeface face) {
        p.setTypeface(face);
        p.setTextSize(size);
        return p.measureText(s);
    }

    // ================= 面板 =================

    /** 设定一块区域(按需左右镜像),用于绘制和点击判断。 */
    RectF place(RectF r, float x, float y, float w, float h) {
        if (mirror > 0) x = mirror - x - w;
        r.set(x, y, x + w, y + h);
        return r;
    }

    /** 切角矩形:右上、左下各切掉一角。 */
    static void cut(Path out, RectF r, float k) {
        out.reset();
        out.moveTo(r.left, r.top);
        out.lineTo(r.right - k, r.top);
        out.lineTo(r.right, r.top + k);
        out.lineTo(r.right, r.bottom);
        out.lineTo(r.left + k, r.bottom);
        out.lineTo(r.left, r.bottom - k);
        out.close();
    }

    /** stroke 为 0 时不描边。 */
    void panel(Canvas c, RectF r, int fill, int stroke, float k, float lineW) {
        cut(path, r, k);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(fill);
        c.drawPath(path, p);
        if (stroke == 0) return;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(lineW);
        p.setColor(stroke);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
    }

    void panel(Canvas c, float x, float y, float w, float h, int fill, int stroke, float k, float lineW) {
        panel(c, place(box, x, y, w, h), fill, stroke, k, lineW);
    }

    /** 数值条:深色槽 + 填充。 */
    void bar(Canvas c, float x, float y, float w, float h, float ratio, int color, float k) {
        panel(c, x, y, w, h, 0xCC0F161D, 0, k, 0);
        fillBar(c, x, y, w, h, ratio, color, k);
    }

    void fillBar(Canvas c, float x, float y, float w, float h, float ratio, int color, float k) {
        float fw = w * Math.min(1f, ratio);
        if (fw <= 0) return;
        panel(c, x, y, fw, h, color, 0, Math.min(k, fw / 2f), 0);
    }

    // ================= 甲板 =================

    /** 透视跑道:u 为每设计单位的像素数,roll 让中线滚动(像素)。 */
    void deck(Canvas c, float cx, float y0, float y1, float topHalf, float botHalf, float u, float roll) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        path.reset();
        path.moveTo(cx - topHalf, y0);
        path.lineTo(cx + topHalf, y0);
        path.lineTo(cx + botHalf, y1);
        path.lineTo(cx - botHalf, y1);
        path.close();
        p.setColor(DECK);
        c.drawPath(path, p);

        // 横向接缝
        p.setColor(0x0DFFFFFF);
        for (float y = y0 + 30 * u; y < y1; y += 64 * u) {
            float half = topHalf + (botHalf - topHalf) * (y - y0) / (y1 - y0);
            c.drawRect(cx - half, y, cx + half, y + 2 * u, p);
        }
        // 边线
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(5 * u);
        p.setColor(0x8CEDF2F5);
        float topIn = topHalf * 0.89f, botIn = botHalf * 0.9f;
        c.drawLine(cx - topIn, y0, cx - botIn, y1, p);
        c.drawLine(cx + topIn, y0, cx + botIn, y1, p);
        p.setStyle(Paint.Style.FILL);
        // 中线
        p.setColor(YELLOW);
        float step = 70 * u;
        for (float y = y0 - step + roll % step; y < y1; y += step) {
            float a = Math.max(y, y0), b = Math.min(y + 34 * u, y1);
            if (b <= a) continue;
            float half = (2 + 2.5f * (a - y0) / (y1 - y0)) * u;
            c.drawRect(cx - half, a, cx + half, b, p);
        }
        // 跑道灯
        p.setColor(0xFF7BE0B0);
        for (int i = 0; i < 7; i++) {
            float t = i / 6f, y = y0 + (y1 - y0) * t;
            float x = topHalf + (botHalf - topHalf) * t + 12 * u, r = (4 + t * 2) * u;
            c.drawCircle(cx - x, y, r, p);
            c.drawCircle(cx + x, y, r, p);
        }
    }

    // ================= 战机 =================

    /** 由右半边轮廓生成整机与右半边两条路径。 */
    private static void outline(float[] h, Path whole, Path half) {
        whole.moveTo(h[0], h[1]);
        half.moveTo(h[0], h[1]);
        for (int k = 2; k < h.length; k += 2) {
            whole.lineTo(h[k], h[k + 1]);
            half.lineTo(h[k], h[k + 1]);
        }
        for (int k = h.length - 4; k > 0; k -= 2) whole.lineTo(-h[k], h[k + 1]);
        whole.close();
        half.close();
    }

    private void buildHull(int i) {
        outline(HULL[i], hulls[i] = new Path(), halves[i] = new Path());
        paints[i] = new LinearGradient(0, -1, 0, 1, Ships.TOP[i], Ships.BOT[i], Shader.TileMode.CLAMP);
        locked[i] = new LinearGradient(0, -1, 0, 1, 0xFF5B6D7B, 0xFF33424E, Shader.TileMode.CLAMP);
    }

    /** 机身;gray 为未拥有/被击坠时的灰色。 */
    void ship(Canvas c, int i, float x, float y, float size, boolean gray) {
        if (hulls[i] == null) buildHull(i);
        if (mirror > 0) x = mirror - x;
        c.save();
        c.translate(x, y);
        c.scale(size, size);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);             // 渐变会乘上画笔透明度,必须先还原成不透明
        p.setShader(gray ? locked[i] : paints[i]);
        c.drawPath(hulls[i], p);
        p.setShader(null);
        // 右侧背光面 + 机脊高光
        p.setColor(0x33000000);
        c.drawPath(halves[i], p);
        float[] h = HULL[i];
        p.setColor(0x4DFFFFFF);
        c.drawRect(-.02f, h[1], .02f, h[h.length - 1], p);
        // 发动机舱
        if (i == FORTRESS) {
            p.setColor(gray ? 0xFF26323C : 0xFF1B5E20);
            for (float e : ENGINES[i]) c.drawRect(e - .07f, -.2f, e + .07f, .22f, p);
        }
        // 座舱
        if (i == ANNIHILATOR) {
            p.setColor(gray ? 0xFF26323C : 0xFFFFD6FF);
            c.drawCircle(0, -.02f, .13f, p);
        } else {
            p.setColor(gray ? 0xFF26323C : 0xFFFFF1A8);
            path.reset();
            path.moveTo(0, -.42f);
            path.lineTo(.09f, -.2f);
            path.lineTo(.07f, 0);
            path.lineTo(0, .06f);
            path.lineTo(-.07f, 0);
            path.lineTo(-.09f, -.2f);
            path.close();
            c.drawPath(path, p);
        }
        c.restore();
    }

    /** 机身轮廓的单色剪影(幻影分身用)。 */
    void silhouette(Canvas c, int i, float x, float y, float size, int fill, int stroke, float lineW) {
        if (hulls[i] == null) buildHull(i);
        c.save();
        c.translate(x, y);
        c.scale(size, size);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(fill);
        c.drawPath(hulls[i], p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(lineW / size);
        p.setColor(stroke);
        c.drawPath(hulls[i], p);
        p.setStyle(Paint.Style.FILL);
        c.restore();
    }

    /** 尾焰,flick 0~1 控制长短。 */
    void flame(Canvas c, int i, float x, float y, float size, float flick) {
        if (mirror > 0) x = mirror - x;
        float base = i == FORTRESS ? .2f : .6f, wide = ENGINES[i].length == 1 ? .19f : .12f;
        float len = i == FORTRESS ? .55f : 1f;
        for (float e : ENGINES[i]) {
            tongue(c, x + e * size, y, size, base, wide, base + (.55f + .4f * flick) * len, 0x66FF9800);
            tongue(c, x + e * size, y, size, base, wide * .6f, base + (.35f + .3f * flick) * len, 0xCCFFC107);
        }
    }

    private void tongue(Canvas c, float x, float y, float size, float base, float half, float tip, int color) {
        path.reset();
        path.moveTo(x - size * half, y + size * base);
        path.lineTo(x, y + size * tip);
        path.lineTo(x + size * half, y + size * base);
        path.close();
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawPath(path, p);
    }

    /** 翼尖位置(占机身尺寸的比例),用于翼灯。 */
    static float tipX(int i) {
        return HULL[i][tip(i)] * .88f;
    }

    static float tipY(int i) {
        return HULL[i][tip(i) + 1] + .02f;
    }

    private static int tip(int i) {
        int best = 0;
        for (int k = 2; k < HULL[i].length; k += 2) if (HULL[i][k] > HULL[i][best]) best = k;
        return best;
    }

    /** 炮口偏离中线的距离:双炮机头在两侧,其余在正中。 */
    static float muzzleX(int i) {
        return i == 2 ? .19f : i == ANNIHILATOR ? .2f : 0;
    }

    // ================= 僚机 =================

    private static final int W_MISSILE = 2, W_BEAM = 3, W_ARC = 4, W_PIERCER = 5;

    /** 两种颜色按 k(0~1)混合。 */
    private static int mix(int a, int b, float k) {
        int out = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int from = a >> shift & 0xFF, to = b >> shift & 0xFF;
            out = out << 8 | Math.round(from + (to - from) * k);
        }
        return out;
    }

    /** 僚机机身。type 为僚机型号,size 为半高。 */
    void wing(Canvas c, int type, float x, float y, float size) {
        int color = Ships.WING_COLORS[type];
        if (drones[type] == null) {
            outline(DRONE[type], drones[type] = new Path(), droneHalves[type] = new Path());
            dronePaints[type] = new LinearGradient(0, -1, 0, .9f, mix(color, 0xFFFFFFFF, .3f),
                    Ships.WING_BOT[type], Shader.TileMode.CLAMP);
        }
        if (mirror > 0) x = mirror - x;
        c.save();
        c.translate(x, y);
        c.scale(size, size);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);             // 渐变会乘上画笔透明度,必须先还原成不透明
        p.setShader(dronePaints[type]);
        c.drawPath(drones[type], p);
        p.setShader(null);
        p.setColor(0x33000000);
        c.drawPath(droneHalves[type], p);

        // 武器部件
        if (type == W_MISSILE) {
            for (int side = -1; side <= 1; side += 2) {
                float px = side * .62f;
                p.setColor(0xFFF4F7F9);
                c.drawRect(px - .13f, -.42f, px + .13f, .5f, p);
                p.setColor(RED);
                poly(c, px, 0, 1, 0, -.8f, .13f, -.42f, -.13f, -.42f);
                c.drawRect(px - .13f, .34f, px + .13f, .5f, p);
            }
        } else if (type == W_PIERCER) {
            p.setColor(0x40FFFFFF);         // 翼面装甲板
            for (int side = -1; side <= 1; side += 2) poly(c, 0, 0, 1, side * .4f, .04f, side, .42f, side * .97f, .53f, side * .38f, .2f);
            p.setColor(0xFFFFE3FF);         // 亮色弹尖和一道箭纹
            poly(c, 0, 0, 1, 0, -.94f, .23f, -.6f, 0, -.47f, -.23f, -.6f);
            poly(c, 0, 0, 1, 0, -.37f, .3f, -.2f, .3f, -.11f, 0, -.28f, -.3f, -.11f, -.3f, -.2f);
        } else if (type == W_ARC) {
            p.setColor(0x55FFFFFF);
            c.drawCircle(0, -.42f, .32f, p);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(0, -.42f, .17f, p);
        }
        // 传感器:代替座舱;光束机的是大透镜
        float eyeY = type == W_ARC ? .34f : type == W_BEAM ? -.12f : .1f, eye = type == W_BEAM ? .25f : .15f;
        p.setColor(BG);
        c.drawCircle(0, eyeY, eye + .07f, p);
        p.setColor(mix(color, 0xFFFFFFFF, .7f));
        c.drawCircle(0, eyeY, eye, p);
        c.restore();
    }

    /** 僚机尾焰,flick 0~1 控制长短。 */
    void wingFlame(Canvas c, int type, float x, float y, float size, float flick) {
        if (mirror > 0) x = mirror - x;
        for (float e : DRONE_ENGINES[type]) {
            tongue(c, x + e * size, y, size, .6f, .15f, 1.1f + .3f * flick, 0x88FF9800);
            tongue(c, x + e * size, y, size, .6f, .09f, .95f + .2f * flick, 0xDDFFC107);
        }
    }

    /** 僚机位标记:不分型号的小箭头。 */
    void wingMark(Canvas c, float x, float y, float size, int color) {
        if (mirror > 0) x = mirror - x;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        poly(c, x, y, size, 0, -1, .8f, .55f, 0, .25f, -.8f, .55f);
    }

    // ================= 图标 =================

    /** 以 (x,y) 为中心、r 为半径画图标。 */
    void icon(Canvas c, int kind, float x, float y, float r, int color) {
        if (mirror > 0) x = mirror - x;
        p.setShader(null);
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        p.setStrokeCap(Paint.Cap.BUTT);
        path.reset();
        switch (kind) {
            case I_COIN:
                c.drawCircle(x, y, r, p);
                p.setColor(0xFFB07B1C);
                c.drawCircle(x, y, r * .55f, p);
                break;
            case I_DIAMOND:
                poly(c, x, y, r, 0, -1, .82f, 0, 0, 1, -.82f, 0);
                break;
            case I_GEAR:
                stroke(r * .24f);
                c.drawCircle(x, y, r * .52f, p);
                for (int i = 0; i < 8; i++) {
                    float dx = (float) Math.cos(i * Math.PI / 4), dy = (float) Math.sin(i * Math.PI / 4);
                    c.drawLine(x + dx * r * .62f, y + dy * r * .62f, x + dx * r, y + dy * r, p);
                }
                break;
            case I_HANGAR:
                poly(c, x, y + r * .25f, r * .55f, 0, -1, .2f, -.25f, .9f, .4f, .62f, .55f, .2f, .38f, .26f, .82f,
                        0, .62f, -.26f, .82f, -.2f, .38f, -.62f, .55f, -.9f, .4f, -.2f, -.25f);
                stroke(r * .18f);
                path.reset();
                path.moveTo(x - r, y + r * .75f);
                path.lineTo(x - r, y - r * .1f);
                path.quadTo(x, y - r * 1.3f, x + r, y - r * .1f);
                path.lineTo(x + r, y + r * .75f);
                c.drawPath(path, p);
                break;
            case I_RANK:
                c.drawRect(x - r, y, x - r * .42f, y + r * .8f, p);
                c.drawRect(x - r * .29f, y - r * .75f, x + r * .29f, y + r * .8f, p);
                c.drawRect(x + r * .42f, y + r * .3f, x + r, y + r * .8f, p);
                break;
            case I_HELP:
                stroke(r * .18f);
                c.drawCircle(x, y, r * .9f, p);
                p.setStyle(Paint.Style.FILL);
                p.setTypeface(BOLD);
                p.setTextSize(r * 1.25f);
                p.setTextAlign(CENTER);
                c.drawText(rtl ? "؟" : "?", x, y + r * .45f, p);
                break;
            case I_BOMB:
                c.drawCircle(x - r * .1f, y + r * .2f, r * .68f, p);
                stroke(r * .2f);
                path.moveTo(x + r * .35f, y - r * .3f);
                path.quadTo(x + r * .5f, y - r * .8f, x + r * .85f, y - r * .7f);
                c.drawPath(path, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor((color & 0xFF000000) | (YELLOW & 0x00FFFFFF));
                c.drawCircle(x + r * .9f, y - r * .7f, r * .17f, p);
                break;
            case I_GUN:
                for (int i = -1; i <= 1; i++) {
                    poly(c, x + i * r * .6f, y + (i == 0 ? -.1f : .2f) * r, r * .85f,
                            0, -1, .17f, -.55f, .17f, .75f, -.17f, .75f, -.17f, -.55f);
                }
                break;
            case I_TIME:
                stroke(r * .18f);
                c.drawCircle(x, y, r * .85f, p);
                path.moveTo(x, y - r * .5f);
                path.lineTo(x, y);
                path.lineTo(x + r * .4f, y + r * .2f);
                c.drawPath(path, p);
                break;
            case I_WING:
                poly(c, x - r * .5f, y + r * .1f, r * .62f, 0, -1, .8f, .55f, 0, .25f, -.8f, .55f);
                poly(c, x + r * .5f, y + r * .1f, r * .62f, 0, -1, .8f, .55f, 0, .25f, -.8f, .55f);
                break;
            case I_SKILL:
                poly(c, x, y, r, .25f, -1, -.6f, .15f, -.05f, .15f, -.25f, 1, .6f, -.2f, .05f, -.2f);
                break;
            case I_REPAIR:
            case I_PLUS:
                float t = kind == I_PLUS ? .14f : .24f, len = .8f;
                c.drawRect(x - r * t, y - r * len, x + r * t, y + r * len, p);
                c.drawRect(x - r * len, y - r * t, x - r * t, y + r * t, p);
                c.drawRect(x + r * t, y - r * t, x + r * len, y + r * t, p);
                break;
            case I_BACK:
            case I_NEXT:
                float d = (kind == I_BACK) == rtl ? .45f : -.45f;   // 箭头尖的方向
                stroke(r * .3f);
                path.moveTo(x - d * r, y - r * .85f);
                path.lineTo(x + d * r, y);
                path.lineTo(x - d * r, y + r * .85f);
                c.drawPath(path, p);
                break;
            case I_SHIELD:
                poly(c, x, y, r, 0, -1, .8f, -.65f, .75f, .2f, 0, 1, -.75f, .2f, -.8f, -.65f);
                break;
            case I_MAGNET:
                stroke(r * .5f);
                box.set(x - r * .62f, y - r * .75f, x + r * .62f, y + r * .49f);
                path.moveTo(x - r * .62f, y + r * .85f);
                path.lineTo(x - r * .62f, y - r * .13f);
                path.arcTo(box, 180, 180, false);
                path.lineTo(x + r * .62f, y + r * .85f);
                c.drawPath(path, p);
                break;
            case I_STAR:
                for (int i = 0; i < 10; i++) {
                    double a = Math.PI * (i / 5.0 - .5);
                    float k = i % 2 == 0 ? r : r * .46f;
                    float px = x + (float) Math.cos(a) * k, py = y + r * .08f + (float) Math.sin(a) * k;
                    if (i == 0) path.moveTo(px, py);
                    else path.lineTo(px, py);
                }
                path.close();
                c.drawPath(path, p);
                break;
            case I_LOCK:
                c.drawRect(x - r * .7f, y - r * .1f, x + r * .7f, y + r * .85f, p);
                stroke(r * .22f);
                path.moveTo(x - r * .42f, y - r * .1f);
                path.lineTo(x - r * .42f, y - r * .45f);
                path.quadTo(x - r * .42f, y - r * .9f, x, y - r * .9f);
                path.quadTo(x + r * .42f, y - r * .9f, x + r * .42f, y - r * .45f);
                path.lineTo(x + r * .42f, y - r * .1f);
                c.drawPath(path, p);
                break;
            case I_CHECK:
                stroke(r * .3f);
                path.moveTo(x - r * .8f, y + r * .05f);
                path.lineTo(x - r * .2f, y + r * .6f);
                path.lineTo(x + r * .85f, y - r * .6f);
                c.drawPath(path, p);
                break;
        }
        p.setStyle(Paint.Style.FILL);
    }

    private void stroke(float w) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
    }

    private void poly(Canvas c, float x, float y, float r, float... xy) {
        path.reset();
        path.moveTo(x + xy[0] * r, y + xy[1] * r);
        for (int i = 2; i < xy.length; i += 2) path.lineTo(x + xy[i] * r, y + xy[i + 1] * r);
        path.close();
        c.drawPath(path, p);
    }
}
