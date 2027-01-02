package com.planeshooter.game;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

import java.util.Random;

/**
 * 战斗画面最底层:深空渐变和 5 团缓慢飘动的星云(行星和星星在 GameWorld 里现画,它们很便宜)。
 * 整帧由 CPU 绘制,这两样若每帧全屏重算,会占掉一帧的绝大部分时间。所以显示的是一张画好的底图,
 * 每帧只需拷贝;下一张分 BANDS 帧一条一条画,画完才整张换上,画面上不会出现接缝。
 */
class Backdrop {

    static final int BANDS = 12;
    private static final int[] COLORS = {0x2E7C4DFF, 0x2E4DD0E1, 0x2EAB47BC, 0x265C6BC0, 0x2C26A69A};
    static final int CLOUDS = COLORS.length;

    private final int w, h;
    private final float s;
    final float[] x = new float[CLOUDS], y = new float[CLOUDS], r = new float[CLOUDS], vy = new float[CLOUDS];
    /** 正在画的那张图用的星云位置:一张图从头到尾必须用同一组位置。 */
    final float[] shotX = new float[CLOUDS], shotY = new float[CLOUDS];

    private final Shader sky;
    private final Shader[] clouds = new Shader[CLOUDS];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG), copy = new Paint();
    private final Bitmap[] images = new Bitmap[2];
    private final Canvas[] canvases = new Canvas[2];
    private int shown = -1;         // 正在显示哪一张,-1 表示还没画过
    private int band = BANDS;       // 后台那张画到第几条,BANDS 表示没有在画
    private float moved;            // 上次显示之后,最快的星云飘了多远

    Backdrop(int w, int h, float s, Random rnd) {
        this.w = w;
        this.h = h;
        this.s = s;
        sky = new LinearGradient(0, 0, 0, h, 0xFF0A1026, 0xFF05060C, Shader.TileMode.CLAMP);
        for (int i = 0; i < CLOUDS; i++) {
            r[i] = (240 + rnd.nextFloat() * 220) * s;
            x[i] = rnd.nextFloat() * w;
            y[i] = rnd.nextFloat() * h;
            vy[i] = (16 + rnd.nextFloat() * 14) * s;
            clouds[i] = new RadialGradient(0, 0, r[i], COLORS[i], COLORS[i] & 0x00FFFFFF, Shader.TileMode.CLAMP);
        }
        copy.setFilterBitmap(false);    // 原样拷贝,不做缩放滤波
    }

    void update(float dt, Random rnd) {
        float fastest = 0;
        for (int i = 0; i < CLOUDS; i++) {
            y[i] += vy[i] * dt;
            fastest = Math.max(fastest, vy[i] * dt);
            if (y[i] - r[i] > h) {
                y[i] = -r[i];
                x[i] = rnd.nextFloat() * w;
            }
        }
        moved += fastest;
    }

    void draw(Canvas c) {
        c.drawBitmap(images[prepare()], 0, 0, copy);
    }

    /** 推进后台那张图,返回现在该显示哪一张。 */
    int prepare() {
        if (shown < 0) {                // 第一帧:只能一次画完
            snapshot();
            paint(0, 0, h);
            moved = 0;
            return shown = 0;
        }
        int n = moved > 1.2f * s ? 3 : 1;       // 胜利后加速飞离时飘得快,换得也要勤
        moved = 0;
        for (; n > 0; n--) {
            if (band == BANDS) {
                if (still()) break;             // 暂停时星云不动,不用重画
                snapshot();
                band = 0;
            }
            paint(1 - shown, h * band / BANDS, h * (band + 1) / BANDS);
            if (++band == BANDS) shown = 1 - shown;
        }
        return shown;
    }

    private void snapshot() {
        System.arraycopy(x, 0, shotX, 0, CLOUDS);
        System.arraycopy(y, 0, shotY, 0, CLOUDS);
    }

    private boolean still() {
        for (int i = 0; i < CLOUDS; i++) if (x[i] != shotX[i] || y[i] != shotY[i]) return false;
        return true;
    }

    /** 把 top~bottom 这一条画到第 image 张图上。 */
    void paint(int image, int top, int bottom) {
        if (images[image] == null) {
            images[image] = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            images[image].setHasAlpha(false);
            images[image].setDensity(Bitmap.DENSITY_NONE);
            canvases[image] = new Canvas(images[image]);
        }
        Canvas c = canvases[image];
        c.save();
        c.clipRect(0, top, w, bottom);
        paint.setShader(sky);
        c.drawRect(0, 0, w, h, paint);
        for (int i = 0; i < CLOUDS; i++) {
            if (shotY[i] + r[i] < top || shotY[i] - r[i] > bottom) continue;
            c.save();
            c.translate(shotX[i], shotY[i]);
            paint.setShader(clouds[i]);
            c.drawCircle(0, 0, r[i], paint);
            c.restore();
        }
        c.restore();
    }

    /** 屏幕大小变了:旧的两张图立刻释放,不等垃圾回收。 */
    void release() {
        for (int i = 0; i < 2; i++) {
            if (images[i] != null) images[i].recycle();
            images[i] = null;
            canvases[i] = null;
        }
        shown = -1;
        band = BANDS;
    }
}
