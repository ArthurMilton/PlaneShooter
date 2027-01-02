package com.planeshooter.game;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;

import java.util.ArrayList;
import java.util.List;

/**
 * 7 种普通敌机的外形。画法与我方战机一致:渐变机身、右侧背光面、座舱、武器和尾焰。
 * 坐标以敌机中心为原点、半径为 1,机头朝下(y 为正);路径只建一次,每帧平移缩放后直接画。
 * 主色沿用图鉴里的说法:小型机红、中型机橙、大型机紫、编队机青、神风机黄、布雷机橄榄、护盾机青绿。
 */
final class EnemyArt {

    private static final int STEEL = 0xFF2B343C, GLASS = 0xFFFFF3C4;
    private static final int WARM = 0xFFFF9800, WARM_IN = 0xFFFFE082, COLD = 0xFF26C6DA, COLD_IN = 0xFFE0F7FA;

    private static final class Layer {
        final Path path;
        final int color;

        Layer(Path path, int color) {
            this.path = path;
            this.color = color;
        }
    }

    private static final class Look {
        final Path hull = new Path(), half = new Path();
        final Shader normal, light;
        final List<Layer> under = new ArrayList<>(), over = new ArrayList<>();
        float[] engines = {};           // 每个喷口:x、y、半宽
        int flame = WARM, flameIn = WARM_IN;

        /** 只给右半边的轮廓,从机尾到机头;左半边对称。 */
        Look(int top, int bottom, float... p) {
            normal = new LinearGradient(0, -1, 0, 1, top, bottom, Shader.TileMode.CLAMP);
            light = new LinearGradient(0, -1, 0, 1, BossArt.lighten(top, .5f), BossArt.lighten(bottom, .5f), Shader.TileMode.CLAMP);
            hull.moveTo(p[0], p[1]);
            half.moveTo(0, p[1]);
            for (int i = 0; i < p.length; i += 2) {
                if (i > 0) hull.lineTo(p[i], p[i + 1]);
                half.lineTo(p[i], p[i + 1]);
            }
            for (int i = p.length - 2; i >= 0; i -= 2) hull.lineTo(-p[i], p[i + 1]);
            hull.close();
            half.lineTo(0, p[p.length - 1]);
            half.close();
        }

        /** 机身下面的部件(机炮、尾翼),左右各一份。 */
        Look under(int color, float[]... polys) {
            under.add(new Layer(pair(polys), color));
            return this;
        }

        /** 机身上面的部件(装甲板、接缝、座舱),左右各一份。 */
        Look over(int color, float[]... polys) {
            over.add(new Layer(pair(polys), color));
            return this;
        }

        Look engines(int outer, int inner, float... e) {
            flame = outer;
            flameIn = inner;
            engines = e;
            return this;
        }
    }

    private static Path pair(float[]... polys) {
        Path path = new Path();
        for (float[] p : polys) {
            for (int s = 1; s >= -1; s -= 2) {
                for (int i = 0; i < p.length; i += 2) {
                    if (i == 0) path.moveTo(s * p[0], p[1]);
                    else path.lineTo(s * p[i], p[i + 1]);
                }
                path.close();
            }
        }
        return path;
    }

    private static float[] p(float... v) {
        return v;
    }

    private static float[] box(float x1, float y1, float x2, float y2) {
        return p(x1, y1, x2, y1, x2, y2, x1, y2);
    }

    private final Look[] looks = new Look[8];       // 以 GameWorld.E_* 为下标
    private final Path tongue = new Path(), spikes = new Path();

    EnemyArt() {
        for (int i = 0; i < 16; i++) {          // 雷的八根尖刺
            double a = Math.PI / 8 * i;
            float d = i % 2 == 0 ? .38f : .2f, px = d * (float) Math.cos(a), py = d * (float) Math.sin(a);
            if (i == 0) spikes.moveTo(px, py);
            else spikes.lineTo(px, py);
        }
        spikes.close();
        // 红色小型机:后掠翼侦察机
        looks[GameWorld.E_SMALL] = new Look(0xFFFF8A80, 0xFFC62828,
                0, -.56f, .15f, -.68f, .2f, -.26f, .96f, -.74f, 1.04f, -.5f, .34f, .2f, .18f, .62f, 0, 1.06f)
                .over(0xFF7F1D1D, p(.52f, -.44f, .74f, -.58f, .78f, -.28f, .58f, -.06f))
                .over(GLASS, p(0, .7f, .1f, .44f, .08f, .18f, 0, .08f))
                .engines(WARM, WARM_IN, 0, -.56f, .13f);
        // 橙色中型机:前掠翼攻击机,两门瞄准机炮
        looks[GameWorld.E_MED] = new Look(0xFFFFC46B, 0xFFE65100,
                0, -.56f, .14f, -.62f, .2f, -.86f, .46f, -.86f, .5f, -.34f, 1.08f, .16f, 1.06f, .4f, .46f, .24f, .28f, .62f, 0, 1f)
                .under(STEEL, box(.64f, .05f, .78f, .72f))
                .over(0xFF8A3A00, p(.26f, -.74f, .4f, -.74f, .42f, -.34f, .28f, -.3f), p(.62f, -.06f, .94f, .18f, .92f, .28f, .6f, .14f))
                .over(GLASS, p(0, .66f, .13f, .4f, .1f, .08f, 0, -.04f))
                .engines(WARM, WARM_IN, .33f, -.86f, .11f);
        // 紫色大型机:重型炮艇,三座炮塔对应三向弹幕
        looks[GameWorld.E_LARGE] = new Look(0xFFB39DDB, 0xFF4527A0,
                0, -.84f, .2f, -.98f, .5f, -.94f, .56f, -.66f, .9f, -.74f, 1.06f, -.24f, .98f, .24f, .7f, .36f, .6f, .72f, .3f, .84f, .18f, 1f, 0, 1f)
                .under(STEEL, box(.66f, .1f, .78f, .78f), box(0, .8f, .07f, 1.16f))
                .over(0xFF311B6B, p(.14f, -.8f, .42f, -.78f, .44f, -.3f, .14f, -.22f), p(.64f, -.58f, .84f, -.6f, .94f, -.24f, .66f, -.18f))
                .over(0xFF9C86D6, p(.56f, .02f, .72f, -.08f, .88f, .02f, .88f, .2f, .72f, .3f, .56f, .2f))
                .over(0x55FFFFFF, p(.06f, -.16f, .46f, -.24f, .46f, -.19f, .06f, -.11f))
                .over(GLASS, p(0, .74f, .17f, .5f, .15f, .2f, 0, .1f))
                .engines(WARM, WARM_IN, .35f, -.95f, .12f, .74f, -.7f, .09f);
        // 青色编队机:镰翼燕尾,适合成队掠过
        looks[GameWorld.E_SWOOP] = new Look(0xFFA5F6FF, 0xFF00B8D4,
                0, -.42f, .26f, -1f, .22f, -.3f, .62f, -.38f, 1.16f, -.78f, .9f, -.04f, .34f, .3f, .15f, .7f, 0, 1.08f)
                .over(0xFF006978, p(.6f, -.2f, .98f, -.48f, .8f, -.08f, .5f, .08f))
                .over(0xFFF1FEFF, p(0, .74f, .09f, .48f, .07f, .2f, 0, .1f))
                .engines(COLD, COLD_IN, 0, -.42f, .1f);
        // 黄色神风机:带警戒条纹的撞角导弹
        looks[GameWorld.E_DIVER] = new Look(0xFFFFF59D, 0xFFF9A825,
                0, -.7f, .2f, -.78f, .58f, -1.02f, .62f, -.56f, .27f, -.22f, .29f, .4f, 0, 1.2f)
                .over(0xFF3A2E00, p(0, -.18f, .27f, -.36f, .27f, -.18f, 0, 0), p(0, .16f, .28f, -.02f, .28f, .16f, 0, .34f))
                .over(0xFFD84315, p(0, .5f, .265f, .46f, 0, 1.2f))
                .engines(WARM, WARM_IN, 0, -.72f, .17f);
        // 橄榄色布雷机:扁宽的飞翼,中间弹舱里露出一颗带刺的雷
        looks[GameWorld.E_MINER] = new Look(0xFFDCE35B, 0xFF7C8219,
                0, -.56f, .34f, -.56f, .56f, -.34f, .96f, -.3f, 1.12f, -.06f, 1.02f, .2f, .58f, .24f, .36f, .5f, 0, .56f)
                .over(0xFF4A4E10, p(.6f, -.2f, .72f, -.2f, .62f, .14f, .5f, .14f), p(.82f, -.18f, .94f, -.16f, .84f, .13f, .72f, .14f));
        // 青绿护盾机:四只发射臂撑起能量罩
        looks[GameWorld.E_SHIELD] = new Look(0xFF5FE0CF, 0xFF00574E,
                0, -.56f, .24f, -.5f, .62f, -.84f, .82f, -.64f, .5f, -.24f, .5f, .18f, .82f, .58f, .62f, .78f, .28f, .46f, .16f, .74f, 0, .86f)
                .over(0xFF00423B, p(.3f, -.4f, .6f, -.68f, .68f, -.6f, .4f, -.26f), p(.38f, .2f, .68f, .56f, .6f, .64f, .28f, .32f))
                .engines(COLD, COLD_IN, 0, -.56f, .12f);
    }

    /**
     * angle 机头偏离正下方的角度;alert 神风机锁定时闪红;
     * extra 护盾机传剩余护盾(0~1),布雷机传飞行方向(正数向右),其余传 0。
     */
    void draw(Canvas c, Paint paint, int type, float x, float y, float r, float angle, float t,
              boolean flash, boolean alert, float extra) {
        Look k = looks[type];
        c.save();
        c.translate(x, y);
        if (angle != 0) c.rotate(angle);
        c.scale(r, r);
        paint.setStyle(Paint.Style.FILL);

        float flick = .5f + .5f * (float) Math.sin(t * 38);
        for (int i = 0; i < k.engines.length; i += 3) {
            for (int s = 1; s >= -1; s -= 2) {
                flame(c, paint, k, s * k.engines[i], k.engines[i + 1], k.engines[i + 2], 0, -1, flick);
                if (k.engines[i] == 0) break;
            }
        }
        if (type == GameWorld.E_MINER) flame(c, paint, k, extra > 0 ? -1.08f : 1.08f, -.04f, .13f, extra > 0 ? -1 : 1, 0, flick);

        for (int i = 0; i < k.under.size(); i++) layer(c, paint, k.under.get(i));
        paint.setColor(0xFFFFFFFF);         // 渐变会乘上画笔透明度,必须先还原成不透明
        paint.setShader(flash ? k.light : k.normal);      // 受击变亮,但仍看得清机型
        c.drawPath(k.hull, paint);
        paint.setShader(null);
        paint.setColor(0x30000000);
        c.drawPath(k.half, paint);
        for (int i = 0; i < k.over.size(); i++) layer(c, paint, k.over.get(i));

        if (type == GameWorld.E_DIVER && alert && (int) (t * 10) % 2 != 0) {      // 锁定:整机闪红
            paint.setColor(0xCCFF5722);
            c.drawPath(k.hull, paint);
        } else if (type == GameWorld.E_MINER) {
            paint.setColor(STEEL);
            c.drawCircle(0, 0, .43f, paint);
            paint.setColor(0xFF9E3B3B);
            c.drawPath(spikes, paint);
            c.drawCircle(0, 0, .24f, paint);
            int blink = (int) (110 + 120 * Math.sin(t * 9));
            paint.setColor(0xFF5A1F1F);
            c.drawCircle(0, 0, .13f, paint);
            paint.setColor(Math.max(40, blink) << 24 | 0xFF5252);
            c.drawCircle(0, 0, .13f, paint);
        } else if (type == GameWorld.E_SHIELD) {
            paint.setColor(extra > 0 ? 0xFF64FFDA : STEEL);     // 破盾后发射端熄灭
            for (int i = 0; i < 4; i++) c.drawCircle(i % 2 == 0 ? .73f : -.73f, i < 2 ? -.74f : .69f, .12f, paint);
            paint.setColor(0xFF00332E);
            c.drawCircle(0, .06f, .27f, paint);
            paint.setColor(extra > 0 ? 0xFFB2FFF0 : 0xFF6FA8A1);
            c.drawCircle(0, .06f, .17f, paint);
        }
        c.restore();
    }

    boolean has(int type) {
        return looks[type] != null;
    }

    private void layer(Canvas c, Paint paint, Layer l) {
        paint.setColor(l.color);
        c.drawPath(l.path, paint);
    }

    /** 尾焰:(dx, dy) 是喷射方向。 */
    private void flame(Canvas c, Paint paint, Look k, float x, float y, float half, int dx, int dy, float flick) {
        tongue(c, paint, x, y, half, dx, dy, half * (2.4f + 1.4f * flick), k.flame & 0xFFFFFF | 0x80000000);
        tongue(c, paint, x, y, half * .55f, dx, dy, half * (1.5f + .9f * flick), k.flameIn);
    }

    private void tongue(Canvas c, Paint paint, float x, float y, float half, int dx, int dy, float len, int color) {
        tongue.reset();
        tongue.moveTo(x - half * dy, y - half * dx);
        tongue.lineTo(x + len * dx, y + len * dy);
        tongue.lineTo(x + half * dy, y + half * dx);
        tongue.close();
        paint.setColor(color);
        c.drawPath(tongue, paint);
    }
}
