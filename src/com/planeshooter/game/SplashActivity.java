package com.planeshooter.game;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.Random;

/**
 * Logo 启动页:展示游戏 Logo,屏幕中央倒计时显示剩余秒数,
 * 倒计时结束(或点击跳过)后进入主菜单。
 */
public class SplashActivity extends Activity {

    private static final int SPLASH_SECONDS = 3;

    private SplashView view;
    private boolean navigated = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiUtil.applyImmersive(this);
        view = new SplashView(this);
        setContentView(view);
        // 预热音效合成
        SoundManager.get(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        UiUtil.applyImmersive(this);
    }

    private void goMenu() {
        if (navigated) return;
        navigated = true;
        startActivity(new Intent(this, MainMenuActivity.class));
        finish();
    }

    private class SplashView extends View {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final long startTime = SystemClock.uptimeMillis();
        private final float[] starX = new float[80];
        private final float[] starY = new float[80];
        private final float[] starR = new float[80];
        private boolean starsInit = false;
        private final Path planePath = new Path();

        SplashView(Context c) {
            super(c);
            setBackgroundColor(UiUtil.C_BG);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                goMenu();
                return true;
            }
            return super.onTouchEvent(e);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            float s = w / 720f; // 设计宽度 720

            if (!starsInit) {
                Random r = new Random(7);
                for (int i = 0; i < starX.length; i++) {
                    starX[i] = r.nextFloat() * w;
                    starY[i] = r.nextFloat() * h;
                    starR[i] = (0.6f + r.nextFloat() * 1.8f) * s;
                }
                starsInit = true;
            }

            long elapsed = SystemClock.uptimeMillis() - startTime;
            float sec = elapsed / 1000f;

            // 星空背景(缓慢下移 + 闪烁)
            paint.setStyle(Paint.Style.FILL);
            for (int i = 0; i < starX.length; i++) {
                float y = (starY[i] + sec * 30f * s) % h;
                int alpha = 120 + (int) (100 * Math.sin(sec * 3 + i));
                if (alpha < 30) alpha = 30;
                paint.setColor(Color.argb(alpha, 200, 220, 255));
                canvas.drawCircle(starX[i], y, starR[i], paint);
            }

            float cx = w / 2f;
            float logoY = h * 0.34f;

            // 战机 Logo
            drawPlane(canvas, cx, logoY - 130 * s, 90 * s);

            // 标题
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(92 * s);
            paint.setShader(new LinearGradient(cx - 200 * s, 0, cx + 200 * s, 0,
                    0xFF40C4FF, 0xFFAB47BC, Shader.TileMode.CLAMP));
            canvas.drawText("星河战机", cx, logoY + 60 * s, paint);
            paint.setShader(null);

            paint.setTextSize(26 * s);
            paint.setColor(0xFF90A4AE);
            canvas.drawText("— PLANE SHOOTER —", cx, logoY + 110 * s, paint);

            // ---- 倒计时:剩余秒数 + 圆环进度 ----
            float remain = SPLASH_SECONDS - sec;
            if (remain <= 0) {
                post(new Runnable() {
                    @Override
                    public void run() {
                        goMenu();
                    }
                });
                remain = 0;
            }
            int remainSec = (int) Math.ceil(remain);
            if (remainSec < 0) remainSec = 0;

            float ringY = h * 0.66f;
            float ringR = 64 * s;

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(6 * s);
            paint.setColor(0x33FFFFFF);
            canvas.drawCircle(cx, ringY, ringR, paint);

            paint.setColor(0xFF40C4FF);
            paint.setStrokeCap(Paint.Cap.ROUND);
            RectF arc = new RectF(cx - ringR, ringY - ringR, cx + ringR, ringY + ringR);
            float sweep = 360f * (remain / SPLASH_SECONDS);
            canvas.drawArc(arc, -90, sweep, false, paint);

            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE);
            paint.setTextSize(64 * s);
            canvas.drawText(String.valueOf(remainSec), cx, ringY + 22 * s, paint);

            paint.setTextSize(26 * s);
            paint.setColor(0xFF90A4AE);
            canvas.drawText(remainSec + " 秒后进入游戏", cx, ringY + ringR + 50 * s, paint);
            paint.setTextSize(24 * s);
            paint.setColor(0x8890A4AE);
            canvas.drawText("点击屏幕跳过", cx, ringY + ringR + 90 * s, paint);

            postInvalidateOnAnimation();
        }

        /** 画一架朝上的战机。 */
        private void drawPlane(Canvas canvas, float x, float y, float size) {
            planePath.reset();
            // 机身
            planePath.moveTo(x, y - size);                       // 机头
            planePath.lineTo(x + size * 0.18f, y - size * 0.3f);
            planePath.lineTo(x + size * 0.85f, y + size * 0.35f); // 右翼尖
            planePath.lineTo(x + size * 0.6f, y + size * 0.5f);
            planePath.lineTo(x + size * 0.18f, y + size * 0.35f);
            planePath.lineTo(x + size * 0.25f, y + size * 0.8f);  // 右尾翼
            planePath.lineTo(x, y + size * 0.62f);
            planePath.lineTo(x - size * 0.25f, y + size * 0.8f);  // 左尾翼
            planePath.lineTo(x - size * 0.18f, y + size * 0.35f);
            planePath.lineTo(x - size * 0.6f, y + size * 0.5f);
            planePath.lineTo(x - size * 0.85f, y + size * 0.35f); // 左翼尖
            planePath.lineTo(x - size * 0.18f, y - size * 0.3f);
            planePath.close();

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(x, y - size, x, y + size,
                    0xFF80D8FF, 0xFF1565C0, Shader.TileMode.CLAMP));
            canvas.drawPath(planePath, paint);
            paint.setShader(null);

            // 座舱
            paint.setColor(0xFFFFF59D);
            canvas.drawCircle(x, y - size * 0.18f, size * 0.13f, paint);

            // 尾焰
            long t = SystemClock.uptimeMillis();
            float flick = 0.7f + 0.3f * (float) Math.sin(t / 60.0);
            paint.setColor(0xCCFFA726);
            planePath.reset();
            planePath.moveTo(x - size * 0.12f, y + size * 0.72f);
            planePath.lineTo(x, y + size * (0.95f + 0.25f * flick));
            planePath.lineTo(x + size * 0.12f, y + size * 0.72f);
            planePath.close();
            canvas.drawPath(planePath, paint);
        }
    }
}
