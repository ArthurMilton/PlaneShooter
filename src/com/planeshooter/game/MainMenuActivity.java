package com.planeshooter.game;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;
import java.util.Random;

/** 游戏主菜单:继续游戏(有存档时)/ 新游戏 / 最高分 / 设置 / 退出。 */
public class MainMenuActivity extends Activity {

    private Button btnContinue;
    private TextView bestText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiUtil.applyImmersive(this);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(UiUtil.C_BG);

        // 动态星空背景
        root.addView(new MenuBackgroundView(this),
                new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));

        // 按钮列
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = UiUtil.dp(this, 32);
        col.setPadding(pad, 0, pad, UiUtil.dp(this, 24));

        bestText = UiUtil.makeText(this, "", 15, UiUtil.C_GOLD, false);
        bestText.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                // 点击货币栏:20 钻石兑换 10000 金币
                if (Prefs.getDiamonds(MainMenuActivity.this) >= 20) {
                    Prefs.addDiamonds(MainMenuActivity.this, -20);
                    Prefs.addCoins(MainMenuActivity.this, 10000);
                    SoundManager.get(MainMenuActivity.this).play(SoundManager.POWERUP);
                    onResume();   // 刷新显示
                } else {
                    SoundManager.get(MainMenuActivity.this).play(SoundManager.CLICK);
                }
            }
        });
        col.addView(bestText, lp(0));

        btnContinue = UiUtil.makeButton(this, "继 续 游 戏", UiUtil.C_ACCENT);
        btnContinue.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SoundManager.get(MainMenuActivity.this).play(SoundManager.CLICK);
                startGame(true);
            }
        });
        col.addView(btnContinue, lp(14));

        Button btnNew = UiUtil.makeButton(this, "新 游 戏", UiUtil.C_PRIMARY);
        btnNew.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SoundManager.get(MainMenuActivity.this).play(SoundManager.CLICK);
                if (Prefs.hasSave(MainMenuActivity.this)) {
                    confirmNewGame();
                } else {
                    startGame(false);
                }
            }
        });
        col.addView(btnNew, lp(14));

        Button btnHangar = UiUtil.makeButton(this, "机  库", 0xFF8C9EFF);
        btnHangar.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SoundManager.get(MainMenuActivity.this).play(SoundManager.CLICK);
                startActivity(new Intent(MainMenuActivity.this, HangarActivity.class));
            }
        });
        col.addView(btnHangar, lp(12));

        Button btnScore = UiUtil.makeButton(this, "最 高 分", UiUtil.C_GOLD);
        btnScore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SoundManager.get(MainMenuActivity.this).play(SoundManager.CLICK);
                startActivity(new Intent(MainMenuActivity.this, HighScoreActivity.class));
            }
        });
        col.addView(btnScore, lp(14));

        Button btnSettings = UiUtil.makeButton(this, "设  置", 0xFF9E9E9E);
        btnSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SoundManager.get(MainMenuActivity.this).play(SoundManager.CLICK);
                startActivity(new Intent(MainMenuActivity.this, SettingsActivity.class));
            }
        });
        col.addView(btnSettings, lp(12));

        Button btnHelp = UiUtil.makeButton(this, "帮  助", 0xFF26A69A);
        btnHelp.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SoundManager.get(MainMenuActivity.this).play(SoundManager.CLICK);
                startActivity(new Intent(MainMenuActivity.this, HelpActivity.class));
            }
        });
        col.addView(btnHelp, lp(12));

        Button btnExit = UiUtil.makeButton(this, "退  出", UiUtil.C_WARN);
        btnExit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        col.addView(btnExit, lp(12));

        String verName = "";
        try {
            verName = "v" + getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        TextView ver = UiUtil.makeText(this, verName, 12, 0x6690A4AE, false);
        col.addView(ver, lp(18));

        FrameLayout.LayoutParams colLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        colLp.gravity = Gravity.BOTTOM;
        root.addView(col, colLp);

        setContentView(root);
    }

    private LinearLayout.LayoutParams lp(int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                UiUtil.dp(this, 260), LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = UiUtil.dp(this, topDp);
        return p;
    }

    private void confirmNewGame() {
        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("开始新游戏")
                .setMessage("当前有未完成的游戏进度,开始新游戏将清除该进度。确定继续吗?")
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        startGame(false);
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    private void startGame(boolean continueSave) {
        if (continueSave) {
            Intent i = new Intent(this, GameActivity.class);
            i.putExtra(GameActivity.EXTRA_CONTINUE, true);
            startActivity(i);
        } else {
            // 新游戏:先进入"战前准备"(钻石强化),再出战
            startActivity(new Intent(this, PrebattleActivity.class));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        UiUtil.applyImmersive(this);
        // 从游戏 / 设置返回后刷新
        boolean hasSave = Prefs.hasSave(this);
        btnContinue.setVisibility(hasSave ? View.VISIBLE : View.GONE);
        long best = Prefs.getBestScore(this);
        long coins = Prefs.getCoins(this);
        long diamonds = Prefs.getDiamonds(this);
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.getDefault(), "金币:%,d    钻石:%,d", coins, diamonds));
        sb.append("\n(点此:20 钻 → 10000 金)");
        if (best > 0) {
            sb.append(String.format(Locale.getDefault(), "\n历史最高分:%,d", best));
        }
        bestText.setText(sb.toString());
    }

    /** 主菜单动态背景:滚动星空 + 标题 + 巡航的小战机。 */
    private static class MenuBackgroundView extends View {

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final long start = SystemClock.uptimeMillis();
        private float[] sx, sy, sr, sv;

        MenuBackgroundView(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w == 0) return;
            float s = w / 720f;
            float t = (SystemClock.uptimeMillis() - start) / 1000f;

            if (sx == null) {
                Random r = new Random(13);
                int n = 100;
                sx = new float[n];
                sy = new float[n];
                sr = new float[n];
                sv = new float[n];
                for (int i = 0; i < n; i++) {
                    sx[i] = r.nextFloat() * w;
                    sy[i] = r.nextFloat() * h;
                    sr[i] = (0.5f + r.nextFloat() * 2f) * s;
                    sv[i] = (20 + r.nextFloat() * 70) * s;
                }
            }

            // 星空
            paint.setStyle(Paint.Style.FILL);
            for (int i = 0; i < sx.length; i++) {
                float y = (sy[i] + t * sv[i]) % h;
                int a = 90 + (int) (90 * Math.sin(t * 2.4 + i * 1.7));
                if (a < 30) a = 30;
                paint.setColor(Color.argb(a, 190, 215, 255));
                canvas.drawCircle(sx[i], y, sr[i], paint);
            }

            // 标题
            float cx = w / 2f;
            float titleY = h * 0.20f;
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(86 * s);
            paint.setShader(new LinearGradient(cx - 200 * s, 0, cx + 200 * s, 0,
                    0xFF40C4FF, 0xFFAB47BC, Shader.TileMode.CLAMP));
            canvas.drawText("星河战机", cx, titleY, paint);
            paint.setShader(null);
            paint.setTextSize(24 * s);
            paint.setColor(0xFF78909C);
            canvas.drawText("— PLANE SHOOTER —", cx, titleY + 46 * s, paint);

            // 巡航小战机
            float px = cx + (float) Math.sin(t * 0.8) * w * 0.28f;
            float py = h * 0.34f + (float) Math.sin(t * 1.7) * 24 * s;
            drawSmallPlane(canvas, px, py, 40 * s);

            postInvalidateOnAnimation();
        }

        private void drawSmallPlane(Canvas canvas, float x, float y, float size) {
            path.reset();
            path.moveTo(x, y - size);
            path.lineTo(x + size * 0.8f, y + size * 0.45f);
            path.lineTo(x + size * 0.2f, y + size * 0.35f);
            path.lineTo(x, y + size * 0.6f);
            path.lineTo(x - size * 0.2f, y + size * 0.35f);
            path.lineTo(x - size * 0.8f, y + size * 0.45f);
            path.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFF4FC3F7);
            canvas.drawPath(path, paint);
            paint.setColor(0xAAFFA726);
            float flick = 0.7f + 0.3f * (float) Math.sin(SystemClock.uptimeMillis() / 50.0);
            path.reset();
            path.moveTo(x - size * 0.1f, y + size * 0.55f);
            path.lineTo(x, y + size * (0.85f + 0.2f * flick));
            path.lineTo(x + size * 0.1f, y + size * 0.55f);
            path.close();
            canvas.drawPath(path, paint);
        }
    }
}
