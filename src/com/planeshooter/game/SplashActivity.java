package com.planeshooter.game;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.Random;

/**
 * Logo 启动页:展示游戏 Logo,屏幕中央倒计时显示剩余秒数,
 * 倒计时结束(或点击跳过)后进入主菜单。
 */
public class SplashActivity extends LocalizedActivity {

    private static final int SPLASH_SECONDS = 3;

    private SplashView view;
    private boolean navigated = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        view = new SplashView(this);
        setContentView(view);
        // 预热音效合成
        SoundManager.get(this);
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
        private final RectF arc = new RectF();

        SplashView(Context c) {
            super(c);
            setBackgroundColor(Art.BG);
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

            // 跑道从屏幕中部一直铺到底,战机停在上面
            Art art = UiUtil.art();
            float cx = w / 2f, planeY = h * 0.34f;
            art.deck(canvas, cx, planeY + 170 * s, h, 130 * s, 380 * s, s, sec * 220 * s);
            art.flame(canvas, 0, cx, planeY, 120 * s, 0.5f + 0.5f * (float) Math.sin(sec * 16));
            art.ship(canvas, 0, cx, planeY, 120 * s, false);

            // 标题
            String title = t(R.string.title_main), sub = t(R.string.title_sub);
            float titleY = h * 0.18f;
            art.text(canvas, title, cx, titleY, 104 * s, Art.INK, Art.CENTER, Art.HEAD, 640 * s);
            float half = art.text(canvas, sub, cx, titleY + 50 * s, 26 * s, Art.SUB, Art.CENTER, Art.NUM, 420 * s) / 2f;
            paint.setColor(Art.YELLOW);
            canvas.drawRect(cx - half - 96 * s, titleY + 38 * s, cx - half - 24 * s, titleY + 44 * s, paint);
            canvas.drawRect(cx + half + 24 * s, titleY + 38 * s, cx + half + 96 * s, titleY + 44 * s, paint);

            // ---- 倒计时:剩余秒数 + 圆环进度 ----
            float remain = SPLASH_SECONDS - sec;
            if (remain <= 0) {
                post(SplashActivity.this::goMenu);
                remain = 0;
            }
            int remainSec = (int) Math.ceil(remain);

            float ringY = h * 0.70f, ringR = 64 * s;
            paint.setColor(0xE60F161D);
            canvas.drawCircle(cx, ringY, ringR, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(8 * s);
            paint.setColor(Art.LINE);
            canvas.drawCircle(cx, ringY, ringR, paint);
            paint.setColor(Art.YELLOW);
            arc.set(cx - ringR, ringY - ringR, cx + ringR, ringY + ringR);
            canvas.drawArc(arc, -90, 360f * (remain / SPLASH_SECONDS), false, paint);
            paint.setStyle(Paint.Style.FILL);
            art.text(canvas, String.valueOf(remainSec), cx, ringY + 23 * s, 66 * s, Art.INK, Art.CENTER, Art.NUM, ringR * 2);

            float capY = ringY + ringR + 40 * s;
            art.panel(canvas, cx - 250 * s, capY, 500 * s, 104 * s, 0xE60F161D, 0, 14 * s, 0);
            art.text(canvas, t(R.string.splash_countdown, remainSec), cx, capY + 44 * s, 28 * s, Art.INK, Art.CENTER, Art.BOLD, 460 * s);
            art.text(canvas, t(R.string.splash_skip), cx, capY + 82 * s, 24 * s, Art.SUB, Art.CENTER, Art.PLAIN, 460 * s);

            postInvalidateOnAnimation();
        }
    }
}
