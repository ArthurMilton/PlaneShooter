package com.planeshooter.game;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * 20 种 Boss 形象。每个名号固定一种(对应关系见 Ships.BOSS_SMALL_LOOK / BOSS_BIG_LOOK),
 * 画法统一:剪影 + 上下渐变 + 发光核心,8 号以后的再加几笔细节。
 * 加新形象:COLORS 加一行,body() 加一个 case(需要细节时 details() 也加),
 * 再到 GameWorld.BOSS_PATTERNS 给它排招式。
 */
final class BossArt {

    /** 每种形象的渐变色(上、下)。 */
    private static final int[][] COLORS = {
            {0xFF8E24AA, 0xFFB71C1C},   // 0 魔翼 紫红
            {0xFF00BCD4, 0xFF283593},   // 1 蝠翼 青蓝
            {0xFFFFB300, 0xFFBF360F},   // 2 甲虫 琥珀
            {0xFF69F0AE, 0xFF00695C},   // 3 六角晶体 绿松
            {0xFFE0E0E0, 0xFF455A64},   // 4 飞碟 银灰
            {0xFF9CCC65, 0xFF33691E},   // 5 巨蛛 毒绿
            {0xFF4FC3F7, 0xFF01579B},   // 6 棱形战舰 蓝
            {0xFFFF8A65, 0xFF4E342E},   // 7 巨炮台 橙褐
            {0xFFE6EE58, 0xFF7C7A12},   // 8 毒蝎 黄绿
            {0xFFD7CCC8, 0xFF5D4037},   // 9 铁颚 铁锈
            {0xFF90A4AE, 0xFF0D3C78},   // 10 狂鲨 钢蓝
            {0xFF5C6BC0, 0xFF1B1B3A},   // 11 暗影 暗靛
            {0xFFFF5252, 0xFF880E4F},   // 12 血隼 绯红
            {0xFFF1FBFF, 0xFF0097A7},   // 13 裂空 冰青
            {0xFF26A69A, 0xFF1A237E},   // 14 深渊领主 深海
            {0xFFF5F7FF, 0xFF5C6BC0},   // 15 苍穹霸主 云白
            {0xFFFF7043, 0xFF4A0E0E},   // 16 炼狱魔王 熔岩
            {0xFF78909C, 0xFF1F2A30},   // 17 死亡使者 灰袍
            {0xFFF48FB1, 0xFF6A1B9A},   // 18 末日审判 洋红
            {0xFFB388FF, 0xFF2A0A4A},   // 19 湮灭之王 幽紫
    };
    static final int COUNT = COLORS.length;

    // 核心配色:光晕、中圈、内芯
    private static final int[] RED = {0x55FF1744, 0xFFFF5252, 0xFFFFCDD2};
    private static final int[] CYAN = {0x5500E5FF, 0xFF18FFFF, 0xFFE0F7FA};
    private static final int[] AMBER = {0x55FFC400, 0xFFFFD740, 0xFFFFF8E1};
    private static final int[] VIOLET = {0x557C4DFF, 0xFFB388FF, 0xFFF3E5F5};
    private static final int[][] CORES = {
            RED, CYAN, AMBER, RED, RED, RED, RED, RED, RED, RED,
            RED, VIOLET, AMBER, CYAN, AMBER, CYAN, AMBER, RED, CYAN, AMBER};

    private final Path path = new Path();
    private final RectF rect = new RectF();
    private Canvas c;
    private Paint paint;
    private float x, y, r, t;

    /** 画 Boss 本体;二阶段外环、警示线和激光由 GameWorld 画。 */
    void draw(Canvas canvas, Paint p, int look, float cx, float cy, float radius, float time, boolean enraged, boolean flash) {
        c = canvas;
        paint = p;
        x = cx;
        y = cy;
        r = radius;
        t = time;
        paint.setStyle(Paint.Style.FILL);
        // 受击只短促地亮一下:连续中弹时整个涂白的话,就看不清是哪个 Boss 了
        float light = flash && t % 0.18f < 0.06f ? 0.35f : 0;
        paint.setColor(0xFFFFFFFF);
        paint.setShader(new LinearGradient(x, y - r, x, y + r,
                lighten(enraged ? 0xFFD32F2F : COLORS[look][0], light),
                lighten(enraged ? 0xFF7F0000 : COLORS[look][1], light), Shader.TileMode.CLAMP));
        path.reset();
        body(look);
        paint.setShader(null);
        if (look >= 8) details(look);

        int[] core = CORES[look];
        float pulse = 0.8f + 0.2f * (float) Math.sin(t * (enraged ? 9 : 5));
        paint.setColor(core[0]);
        c.drawCircle(x, y + r * 0.15f, r * 0.5f * pulse, paint);
        paint.setColor(core[1]);
        c.drawCircle(x, y + r * 0.15f, r * 0.28f * pulse, paint);
        paint.setColor(core[2]);
        c.drawCircle(x, y + r * 0.15f, r * 0.12f, paint);
    }

    static int lighten(int color, float k) {
        int out = 0xFF;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int v = color >> shift & 0xFF;
            out = out << 8 | Math.round(v + (255 - v) * k);
        }
        return out;
    }

    // ---- 画笔工具:坐标以 Boss 中心为原点、半径为 1,y 向下(机头朝下) ----

    private void move(float px, float py) {
        path.moveTo(x + px * r, y + py * r);
    }

    private void line(float px, float py) {
        path.lineTo(x + px * r, y + py * r);
    }

    private void quad(float ax, float ay, float px, float py) {
        path.quadTo(x + ax * r, y + ay * r, x + px * r, y + py * r);
    }

    /** 填上当前这一块,再从头画下一块。 */
    private void fill() {
        path.close();
        c.drawPath(path, paint);
        path.reset();
    }

    private void poly(float... p) {
        for (int i = 0; i < p.length; i += 2) {
            if (i == 0) move(p[0], p[1]);
            else line(p[i], p[i + 1]);
        }
        fill();
    }

    /** 左右对称的一整块:只给右半边的点,从上到下。 */
    private void sym(float... p) {
        for (int i = 0; i < p.length; i += 2) {
            if (i == 0) move(p[0], p[1]);
            else line(p[i], p[i + 1]);
        }
        for (int i = p.length - 2; i >= 0; i -= 2) line(-p[i], p[i + 1]);
        fill();
    }

    /** 左右各一块。 */
    private void pair(float... p) {
        poly(p);
        float[] m = p.clone();
        for (int i = 0; i < m.length; i += 2) m[i] = -m[i];
        poly(m);
    }

    private void dot(float px, float py, float radius) {
        c.drawCircle(x + px * r, y + py * r, radius * r, paint);
    }

    private void dots(float px, float py, float radius) {
        dot(px, py, radius);
        dot(-px, py, radius);
    }

    private void oval(float px, float py, float w, float h) {
        rect.set(x + (px - w) * r, y + (py - h) * r, x + (px + w) * r, y + (py + h) * r);
        c.drawOval(rect, paint);
    }

    private void stroke(float width) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width * r);
    }

    private void lines(float x1, float y1, float x2, float y2) {
        for (int s = -1; s <= 1; s += 2) c.drawLine(x + s * x1 * r, y + y1 * r, x + s * x2 * r, y + y2 * r, paint);
    }

    // ---- 剪影 ----

    private void body(int look) {
        switch (look) {
            case 1:     // 锐角蝠翼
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
                break;
            case 2:     // 圆顶甲虫 + 侧舱 + 尾刺
                rect.set(x - r, y - r * 0.75f, x + r, y + r * 0.65f);
                path.addOval(rect, Path.Direction.CW);
                path.addCircle(x - r * 0.92f, y + r * 0.08f, r * 0.32f, Path.Direction.CW);
                path.addCircle(x + r * 0.92f, y + r * 0.08f, r * 0.32f, Path.Direction.CW);
                path.moveTo(x - r * 0.18f, y + r * 0.55f);
                path.lineTo(x, y + r * 1.05f);
                path.lineTo(x + r * 0.18f, y + r * 0.55f);
                path.close();
                break;
            case 3:     // 六角晶体
                for (int k = 0; k < 6; k++) {
                    double a = Math.PI / 3 * k - Math.PI / 2;
                    float px = x + (float) Math.cos(a) * r;
                    float py = y + (float) Math.sin(a) * r;
                    if (k == 0) path.moveTo(px, py);
                    else path.lineTo(px, py);
                }
                path.close();
                break;
            case 4:     // 环形飞碟(扁椭圆 + 顶舱)
                rect.set(x - r * 1.15f, y - r * 0.45f, x + r * 1.15f, y + r * 0.45f);
                path.addOval(rect, Path.Direction.CW);
                path.addCircle(x, y - r * 0.25f, r * 0.4f, Path.Direction.CW);
                break;
            case 5:     // 毒刺巨蛛(圆身 + 八条腿)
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
                break;
            case 6:     // 棱形战舰(菱形 + 横翼)
                path.moveTo(x, y - r);
                path.lineTo(x + r * 0.45f, y);
                path.lineTo(x + r * 1.2f, y + r * 0.12f);
                path.lineTo(x + r * 0.45f, y + r * 0.25f);
                path.lineTo(x, y + r);
                path.lineTo(x - r * 0.45f, y + r * 0.25f);
                path.lineTo(x - r * 1.2f, y + r * 0.12f);
                path.lineTo(x - r * 0.45f, y);
                path.close();
                break;
            case 7:     // 巨炮台(梯形要塞 + 中央炮口)
                path.moveTo(x - r * 1.1f, y + r * 0.6f);
                path.lineTo(x - r * 0.7f, y - r * 0.7f);
                path.lineTo(x + r * 0.7f, y - r * 0.7f);
                path.lineTo(x + r * 1.1f, y + r * 0.6f);
                path.close();
                path.addRect(x - r * 0.18f, y - r * 1.0f, x + r * 0.18f, y - r * 0.4f, Path.Direction.CW);
                break;
            case 8:     // 毒蝎:一对大螯在前,三对足,尾巴一节节翘起
                for (int k = 0; k < 3; k++) {
                    float ly = -0.25f + k * 0.24f;
                    pair(0.3f, ly - 0.06f, 0.78f, ly - 0.24f + k * 0.06f, 1.02f, ly + 0.1f, 0.74f, ly - 0.12f + k * 0.06f, 0.3f, ly + 0.07f);
                }
                pair(0.24f, 0.3f, 0.5f, 0.26f, 0.86f, 0.5f, 0.74f, 0.64f, 0.46f, 0.44f, 0.24f, 0.5f);       // 前臂
                pair(0.62f, 0.5f, 0.98f, 0.38f, 1.12f, 0.72f, 0.96f, 1.16f, 0.92f, 0.78f, 0.72f, 1.08f, 0.56f, 0.8f);   // 螯
                oval(0, 0.12f, 0.44f, 0.52f);
                oval(0, -0.38f, 0.3f, 0.2f);
                oval(0, -0.62f, 0.24f, 0.17f);
                oval(0, -0.83f, 0.19f, 0.15f);
                poly(-0.16f, -0.88f, 0.1f, -1.0f, 0.34f, -1.2f, 0.2f, -0.9f, 0.1f, -0.78f);                  // 尾刺
                break;
            case 9:     // 铁颚:厚重的头甲,两片带齿的大颚
                sym(0, -0.92f, 0.5f, -0.88f, 0.94f, -0.5f, 1.14f, 0.06f, 1.02f, 0.66f, 0.58f, 1.12f,
                        0.66f, 0.72f, 0.52f, 0.5f, 0, 0.56f);
                break;
            case 10:    // 狂鲨:吻部朝下,胸鳍后掠,尾鳍在上
                move(0, 1.14f);
                quad(0.34f, 0.82f, 0.4f, 0.34f);
                line(1.18f, -0.16f);
                quad(0.84f, -0.14f, 0.4f, -0.2f);
                quad(0.3f, -0.6f, 0.12f, -0.8f);
                line(0.52f, -1.14f);
                line(0, -0.96f);
                line(-0.52f, -1.14f);
                line(-0.12f, -0.8f);
                quad(-0.3f, -0.6f, -0.4f, -0.2f);
                quad(-0.84f, -0.14f, -1.18f, -0.16f);
                line(-0.4f, 0.34f);
                quad(-0.34f, 0.82f, 0, 1.14f);
                fill();
                break;
            case 11:    // 暗影:隐形飞翼
                sym(0, -0.3f, 0.3f, -0.62f, 0.62f, -0.26f, 1.02f, -0.66f, 1.28f, -0.4f, 0.5f, 0.5f, 0, 0.84f);
                break;
            case 12:    // 血隼:展开的羽翼,尾羽在上,鹰喙在下
                sym(0, -1.0f, 0.14f, -0.84f, 0.36f, -1.1f, 0.28f, -0.46f, 0.5f, -0.44f, 0.62f, -0.82f, 0.76f, -0.38f,
                        0.94f, -0.68f, 1.0f, -0.26f, 1.26f, -0.42f, 1.16f, 0.1f, 0.74f, 0.44f, 0.3f, 0.5f, 0.2f, 0.84f, 0, 1.1f);
                break;
            case 13:    // 裂空:两片向前弯的巨镰,中间一柄长枪
                for (int s = -1; s <= 1; s += 2) {
                    move(0, -0.72f);
                    quad(s * 1.3f, -0.9f, s * 1.08f, 1.06f);
                    quad(s * 0.92f, -0.02f, 0, 0.1f);
                    fill();
                }
                sym(0, -1.1f, 0.16f, -0.6f, 0.3f, 0.12f, 0.14f, 0.5f, 0, 1.14f);
                break;
            case 14:    // 深渊领主:巨大的外套膜,触手随时间摆动
                for (int k = 0; k < 4; k++) {
                    for (int s = -1; s <= 1; s += 2) {
                        float base = 0.1f + k * 0.15f, wave = 0.1f * (float) Math.sin(t * 2.2f + k * 1.3f + s);
                        float tip = 0.14f + k * 0.35f + wave, end = 1.16f - k * 0.13f;
                        move(s * (base - 0.1f), 0.2f);
                        quad(s * (base - wave * 1.5f), 0.66f, s * tip, end);
                        quad(s * (base + 0.2f - wave * 1.5f), 0.6f, s * (base + 0.12f), 0.16f);
                        fill();
                    }
                }
                pair(0.4f, -0.72f, 1.06f, -0.62f, 0.94f, -0.18f, 0.5f, -0.1f);      // 侧鳍
                move(0, -1.14f);
                quad(0.74f, -0.8f, 0.68f, -0.06f);
                quad(0.66f, 0.46f, 0, 0.5f);
                quad(-0.66f, 0.46f, -0.68f, -0.06f);
                quad(-0.74f, -0.8f, 0, -1.14f);
                fill();
                break;
            case 15:    // 苍穹霸主:空中要塞,三层机翼
                pair(0.1f, -0.98f, 0.7f, -1.06f, 0.78f, -0.86f, 0.1f, -0.66f);
                pair(0.1f, -0.46f, 1.0f, -0.58f, 1.2f, -0.28f, 0.1f, 0.06f);
                pair(0.1f, 0.24f, 0.72f, 0.3f, 0.82f, 0.54f, 0.1f, 0.66f);
                sym(0, -1.14f, 0.2f, -0.94f, 0.34f, -0.3f, 0.34f, 0.46f, 0.18f, 0.94f, 0, 1.12f);
                break;
            case 16:    // 炼狱魔王:牛角魔首
                for (int s = -1; s <= 1; s += 2) {
                    move(s * 0.3f, -0.5f);
                    quad(s * 0.92f, -0.42f, s * 0.8f, -1.16f);
                    quad(s * 1.5f, -0.4f, s * 0.7f, 0.06f);
                    fill();
                }
                sym(0, -0.6f, 0.44f, -0.66f, 0.8f, -0.2f, 0.74f, 0.3f, 0.96f, 0.52f, 0.6f, 0.62f, 0.42f, 0.98f, 0.2f, 0.9f, 0, 1.16f);
                break;
            case 17:    // 死亡使者:兜帽长袍,下摆破碎
                sym(0, -1.1f, 0.42f, -0.94f, 0.66f, -0.5f, 1.02f, -0.16f, 1.2f, 0.78f, 0.94f, 0.54f, 0.82f, 1.04f,
                        0.58f, 0.64f, 0.38f, 1.14f, 0.2f, 0.72f, 0, 1.02f);
                break;
            case 18:    // 末日审判:旋转的刃环,中间一只巨眼
                for (int k = 0; k < 6; k++) {
                    double a = Math.PI / 3 * k + t * 0.35;
                    float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
                    poly(ca * 0.72f - sa * 0.24f, 0.08f + sa * 0.72f + ca * 0.24f, ca * 1.2f, 0.08f + sa * 1.2f,
                            ca * 0.72f + sa * 0.24f, 0.08f + sa * 0.72f - ca * 0.24f);
                }
                stroke(0.2f);
                dot(0, 0.08f, 0.82f);
                paint.setStyle(Paint.Style.FILL);
                move(-0.74f, 0.12f);
                quad(0, -0.72f, 0.74f, 0.12f);
                quad(0, 0.96f, -0.74f, 0.12f);
                fill();
                break;
            case 19:    // 湮灭之王:王冠与层层尖刺肩甲
                sym(0, -1.18f, 0.14f, -0.76f, 0.38f, -1.08f, 0.46f, -0.6f, 1.0f, -0.82f, 0.86f, -0.38f, 1.24f, -0.2f,
                        0.94f, 0.12f, 1.12f, 0.56f, 0.62f, 0.5f, 0.34f, 0.84f, 0, 1.18f);
                break;
            default:    // 魔翼(初代)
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
                break;
        }
        if (look < 8) c.drawPath(path, paint);      // 初代 8 种是一整块剪影
    }

    // ---- 细节:眼睛、牙齿、接缝 ----

    private void details(int look) {
        switch (look) {
            case 8:
                paint.setColor(0x66404000);
                stroke(0.035f);
                lines(0, -0.5f, 0.24f, -0.5f);
                lines(0, -0.73f, 0.19f, -0.73f);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFFFF1744);
                dots(0.15f, 0.54f, 0.055f);
                break;
            case 9:
                paint.setColor(0x773E2723);
                sym(0, -0.72f, 0.4f, -0.7f, 0.7f, -0.42f, 0.56f, -0.34f, 0.32f, -0.5f, 0, -0.52f);
                dots(0.9f, 0.1f, 0.07f);
                dots(0.84f, 0.42f, 0.06f);
                paint.setColor(0xFFFFF8E1);         // 牙
                pair(0.64f, 0.68f, 0.36f, 0.74f, 0.62f, 0.86f);
                pair(0.54f, 0.48f, 0.3f, 0.72f, 0.36f, 0.5f);
                pair(0.28f, 0.52f, 0.14f, 0.76f, 0.06f, 0.54f);
                paint.setColor(0xFFFF5252);
                pair(0.36f, -0.3f, 0.66f, -0.24f, 0.5f, -0.1f);
                break;
            case 10:
                paint.setColor(0x88001B33);
                stroke(0.04f);
                for (int k = 0; k < 3; k++) lines(0.34f, -0.1f - k * 0.1f, 0.22f, -0.02f - k * 0.1f);
                paint.setStyle(Paint.Style.FILL);
                sym(0, -0.72f, 0.06f, -0.34f, 0, -0.28f);          // 背鳍
                paint.setColor(0xFFFFFFFF);         // 牙
                for (int k = -2; k <= 2; k++) poly(k * 0.085f - 0.04f, 0.76f, k * 0.085f + 0.04f, 0.76f, k * 0.085f, 0.88f);
                paint.setColor(0xFFFFEB3B);
                dots(0.24f, 0.58f, 0.055f);
                break;
            case 11:
                paint.setColor(0xFF8C7BFF);         // 机翼前缘的冷光
                stroke(0.04f);
                lines(0, 0.84f, 0.5f, 0.5f);
                lines(0.5f, 0.5f, 1.28f, -0.4f);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFFD1C4E9);
                pair(0.34f, 0.3f, 0.66f, 0.06f, 0.44f, 0.38f);
                break;
            case 12:
                paint.setColor(0x66560027);
                stroke(0.035f);
                lines(0.44f, 0.26f, 0.56f, -0.34f);
                lines(0.66f, 0.22f, 0.84f, -0.3f);
                lines(0.86f, 0.12f, 1.06f, -0.24f);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFFFFCA28);
                sym(0, 0.8f, 0.13f, 0.84f, 0, 1.1f);
                dots(0.13f, 0.68f, 0.045f);
                break;
            case 13:
                paint.setColor(0xFF006978);
                for (int s = -1; s <= 1; s += 2) {
                    move(s * 0.34f, -0.56f);
                    quad(s * 1.02f, -0.52f, s * 1.02f, 0.5f);
                    quad(s * 0.84f, -0.26f, s * 0.34f, -0.4f);
                    fill();
                }
                sym(0, 0.56f, 0.06f, 0.6f, 0, 0.98f);
                break;
            case 14:
                paint.setColor(0x4480FFEA);
                dots(0.3f, -0.62f, 0.07f);
                dots(0.46f, -0.44f, 0.05f);
                dots(0.16f, -0.84f, 0.05f);
                paint.setColor(0xFF06121F);
                for (int s = -1; s <= 1; s += 2) oval(s * 0.4f, -0.14f, 0.19f, 0.13f);
                paint.setColor(0xFFC6FF00);
                for (int s = -1; s <= 1; s += 2) oval(s * 0.38f, -0.14f, 0.07f, 0.11f);
                break;
            case 15:
                paint.setColor(0xFFFFCA28);
                pair(0.7f, -1.06f, 0.78f, -0.86f, 0.62f, -0.81f, 0.56f, -1.04f);
                pair(1.0f, -0.58f, 1.2f, -0.28f, 1.02f, -0.22f, 0.84f, -0.56f);
                pair(0.72f, 0.3f, 0.82f, 0.54f, 0.66f, 0.56f, 0.58f, 0.28f);
                paint.setColor(0xFF3949AB);
                sym(0, -0.94f, 0.1f, -0.8f, 0.14f, -0.42f, 0, -0.34f);
                dots(0.52f, -0.34f, 0.08f);
                dots(0.74f, -0.38f, 0.08f);
                sym(0, 0.7f, 0.1f, 0.72f, 0, 0.98f);
                break;
            case 16:
                paint.setColor(0xFFFFEB3B);
                pair(0.24f, -0.12f, 0.62f, -0.34f, 0.56f, -0.06f);
                paint.setColor(0xFF1A0000);
                sym(0, 0.58f, 0.44f, 0.5f, 0.3f, 0.78f, 0, 0.84f);
                paint.setColor(0xFFFFF3E0);
                pair(0.4f, 0.51f, 0.28f, 0.53f, 0.31f, 0.72f);
                pair(0.18f, 0.55f, 0.06f, 0.57f, 0.11f, 0.7f);
                break;
            case 17:
                paint.setColor(0xFF0B1114);
                oval(0, -0.3f, 0.46f, 0.6f);
                paint.setColor(0xFFFFF3DC);         // 头骨
                oval(0, -0.38f, 0.36f, 0.38f);
                poly(-0.2f, -0.1f, 0.2f, -0.1f, 0.16f, 0.14f, -0.16f, 0.14f);
                paint.setColor(0xFF0B1114);
                for (int s = -1; s <= 1; s += 2) oval(s * 0.15f, -0.34f, 0.1f, 0.12f);
                sym(0, -0.22f, 0.05f, -0.1f, 0, -0.12f);
                paint.setColor(0xFFFF1744);
                dots(0.15f, -0.33f, 0.04f);
                break;
            case 18:
                paint.setColor(0xFFFFF3F8);         // 眼白
                move(-0.58f, 0.12f);
                quad(0, -0.5f, 0.58f, 0.12f);
                quad(0, 0.74f, -0.58f, 0.12f);
                fill();
                paint.setColor(0xFF4A148C);
                dot(0, 0.15f, 0.33f);
                break;
            case 19:
                paint.setColor(0xFFFFCA28);         // 王冠
                sym(0, -1.18f, 0.14f, -0.76f, 0.38f, -1.08f, 0.46f, -0.6f, 0.44f, -0.5f, 0, -0.42f);
                paint.setColor(0xFFD50000);
                dot(0, -0.62f, 0.07f);
                dots(0.27f, -0.68f, 0.05f);
                paint.setColor(0xFF080012);         // 黑洞
                dot(0, 0.15f, 0.44f);
                paint.setColor(0xFFE1BEE7);
                stroke(0.035f);
                dot(0, 0.15f, 0.44f);
                paint.setStyle(Paint.Style.FILL);
                break;
            default:
                break;
        }
    }
}
