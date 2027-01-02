package com.planeshooter.game;

import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Random;

/** 游戏主菜单:当前战机停在航母跑道上,下方是闯关和无尽模式,底部是机库、最高分、帮助。 */
public class MainMenuActivity extends LocalizedActivity {

    private UiUtil.Wallet wallet;
    private TextView best, shipName, shipStats, primarySub, endlessSub, btnNew;
    private DeckView deck;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 矮屏手机上收紧标题和跑道,尽量一屏放下
        boolean compact = getResources().getDisplayMetrics().heightPixels < UiUtil.dp(this, 700);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Art.BG);
        root.addView(new StarsView(this), match());

        // 屏幕太矮或系统字号很大时可以滚动,平时正好铺满
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout col = UiUtil.box(this, LinearLayout.VERTICAL);
        int side = UiUtil.sidePad(this);
        col.setPadding(side, 0, side, UiUtil.dp(this, 10));
        UiUtil.padForCutout(col, compact ? 14 : 24);
        scroll.addView(col);
        root.addView(scroll, match());

        col.addView(topBar(), UiUtil.rowLp(this, 0));

        // ---- 标题 ----
        TextView title = new UiUtil.FitText(this, t(R.string.title_main), compact ? 46 : 58, TypedValue.COMPLEX_UNIT_DIP, Art.INK, Art.HEAD);
        title.setIncludeFontPadding(false);
        col.addView(title, UiUtil.rowLp(this, compact ? 6 : 14));
        LinearLayout sub = UiUtil.box(this, LinearLayout.HORIZONTAL);
        sub.setGravity(Gravity.CENTER);
        sub.addView(stripe());
        TextView subText = UiUtil.makeText(this, t(R.string.title_sub), 14, Art.SUB, true);
        subText.setTypeface(Art.NUM);
        subText.setPadding(UiUtil.dp(this, 14), 0, UiUtil.dp(this, 14), 0);
        sub.addView(subText);
        sub.addView(stripe());
        col.addView(sub, UiUtil.rowLp(this, 4));
        best = UiUtil.makeText(this, "", 15, Art.COIN, true);
        col.addView(best, UiUtil.rowLp(this, compact ? 4 : 10));

        // ---- 跑道与当前战机 ----
        FrameLayout scene = new FrameLayout(this);
        deck = new DeckView(this);
        scene.addView(deck, match());
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        plp.bottomMargin = UiUtil.dp(this, compact ? 6 : 14);
        scene.addView(shipCard(), plp);
        UiUtil.onClick(scene, this::openHangar);
        scene.setContentDescription(t(R.string.menu_hangar));
        scene.setMinimumHeight(UiUtil.dp(this, compact ? 170 : 210));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
        slp.topMargin = UiUtil.dp(this, 8);
        col.addView(scene, slp);

        // ---- 主操作:闯关,从下一个没通过的关卡接着打 ----
        LinearLayout primary = UiUtil.box(this, LinearLayout.VERTICAL);
        primary.setGravity(Gravity.CENTER);
        primary.setBackground(UiUtil.buttonBackground(this, UiUtil.PRIMARY));
        primary.setMinimumHeight(UiUtil.dp(this, 74));
        primary.setPadding(UiUtil.dp(this, 18), UiUtil.dp(this, 6), UiUtil.dp(this, 18), UiUtil.dp(this, 8));
        TextView primaryTitle = new UiUtil.FitText(this, t(R.string.menu_levels), 26, TypedValue.COMPLEX_UNIT_SP, Art.ON_YELLOW, Art.HEAD);
        primaryTitle.setIncludeFontPadding(false);
        primarySub = UiUtil.makeText(this, "", 14, Art.ON_YELLOW_SUB, true);
        primary.addView(primaryTitle, UiUtil.rowLp(this, 0));
        primary.addView(primarySub, UiUtil.rowLp(this, 4));
        UiUtil.onClick(primary, () -> open(LevelsActivity.class));
        col.addView(primary, UiUtil.rowLp(this, 12));

        // ---- 无尽模式:有存档时是继续,旁边另有新游戏 ----
        LinearLayout endlessRow = UiUtil.box(this, LinearLayout.HORIZONTAL);
        LinearLayout endless = UiUtil.box(this, LinearLayout.VERTICAL);
        endless.setGravity(Gravity.CENTER);
        endless.setBackground(UiUtil.buttonBackground(this, UiUtil.NORMAL));
        endless.setMinimumHeight(UiUtil.dp(this, 58));
        endless.setPadding(UiUtil.dp(this, 10), UiUtil.dp(this, 5), UiUtil.dp(this, 10), UiUtil.dp(this, 6));
        endless.addView(new UiUtil.FitText(this, t(R.string.menu_endless), 17, TypedValue.COMPLEX_UNIT_SP, Art.INK, Art.BOLD),
                UiUtil.rowLp(this, 0));
        endlessSub = new UiUtil.FitText(this, "", 13, TypedValue.COMPLEX_UNIT_SP, Art.SUB, Art.PLAIN);
        endless.addView(endlessSub, UiUtil.rowLp(this, 0));
        UiUtil.onClick(endless, () -> startGame(Prefs.hasSave(this)));
        LinearLayout.LayoutParams elp = UiUtil.fillLp(this, 0);
        elp.weight = 1.7f;
        endlessRow.addView(endless, elp);

        btnNew = UiUtil.makeButton(this, t(R.string.menu_new), UiUtil.NORMAL);
        btnNew.setMinHeight(UiUtil.dp(this, 58));
        btnNew.setPadding(UiUtil.dp(this, 10), UiUtil.dp(this, 6), UiUtil.dp(this, 10), UiUtil.dp(this, 6));
        UiUtil.onClick(btnNew, () -> UiUtil.dialog(this, t(R.string.newgame_title), t(R.string.newgame_message),
                t(R.string.ok), UiUtil.PRIMARY, () -> startGame(false)));
        LinearLayout.LayoutParams nlp = UiUtil.fillLp(this, 10);
        nlp.height = LinearLayout.LayoutParams.MATCH_PARENT;     // 与左侧等高
        endlessRow.addView(btnNew, nlp);
        col.addView(endlessRow, UiUtil.rowLp(this, 10));

        // ---- 底部入口 ----
        LinearLayout nav = UiUtil.box(this, LinearLayout.HORIZONTAL);
        nav.addView(navItem(Art.I_HANGAR, R.string.menu_hangar, this::openHangar), UiUtil.fillLp(this, 0));
        nav.addView(navItem(Art.I_RANK, R.string.menu_scores, () -> open(HighScoreActivity.class)), UiUtil.fillLp(this, 0));
        nav.addView(navItem(Art.I_HELP, R.string.menu_help, () -> open(HelpActivity.class)), UiUtil.fillLp(this, 0));
        col.addView(nav, UiUtil.rowLp(this, 10));

        String version = "";
        try {
            version = "v" + getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        col.addView(UiUtil.makeText(this, version, 11, 0xFF5E7282, false), UiUtil.rowLp(this, 4));

        setContentView(root);
    }

    private static FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
    }

    private View topBar() {
        LinearLayout bar = UiUtil.box(this, LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        wallet = new UiUtil.Wallet(this, null);
        bar.addView(wallet);
        View gear = UiUtil.iconButton(this, Art.I_GEAR, Art.INK, t(R.string.menu_settings), true);
        UiUtil.onClick(gear, () -> open(SettingsActivity.class));
        bar.addView(gear, UiUtil.wrapLp(this, 10));
        return bar;
    }

    private View stripe() {
        View v = new View(this);
        v.setBackgroundColor(Art.YELLOW);
        v.setLayoutParams(new LinearLayout.LayoutParams(UiUtil.dp(this, 42), UiUtil.dp(this, 3)));
        return v;
    }

    private View shipCard() {
        LinearLayout card = UiUtil.box(this, LinearLayout.HORIZONTAL);
        card.setBackground(new UiUtil.CutDrawable(this, 0xEB0F161D, Art.LINE, 9));
        card.setPadding(UiUtil.dp(this, 14), UiUtil.dp(this, 7), UiUtil.dp(this, 12), UiUtil.dp(this, 9));
        LinearLayout info = UiUtil.box(this, LinearLayout.VERTICAL);
        shipName = UiUtil.startText(this, "", 17, Art.INK, true);
        shipStats = UiUtil.startText(this, "", 12, Art.SUB, false);
        info.addView(shipName);
        info.addView(shipStats);
        card.addView(info, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        android.widget.ImageView arrow = new android.widget.ImageView(this);
        arrow.setImageDrawable(new UiUtil.IconDrawable(this, Art.I_NEXT, Art.SUB, 7));
        card.addView(arrow, UiUtil.wrapLp(this, 12));
        return card;
    }

    private View navItem(int icon, int label, Runnable action) {
        TextView v = new UiUtil.FitText(this, t(label), 14, TypedValue.COMPLEX_UNIT_SP, Art.SUB, Art.BOLD);
        v.setCompoundDrawablesRelativeWithIntrinsicBounds(null, new UiUtil.IconDrawable(this, icon, Art.INK, 13), null, null);
        v.setCompoundDrawablePadding(UiUtil.dp(this, 5));
        v.setPadding(UiUtil.dp(this, 4), UiUtil.dp(this, 8), UiUtil.dp(this, 4), UiUtil.dp(this, 6));
        v.setBackground(UiUtil.pressable(this, 0, Art.RAISED, 0, 9));
        UiUtil.onClick(v, action);
        return v;
    }

    private void open(Class<?> page) {
        startActivity(new Intent(this, page));
    }

    private void openHangar() {
        open(HangarActivity.class);
    }

    private void startGame(boolean continueSave) {
        if (continueSave) {
            Intent i = new Intent(this, GameActivity.class);
            i.putExtra(GameActivity.EXTRA_CONTINUE, true);
            startActivity(i);
        } else {
            // 新游戏:先进入"战前准备"(钻石强化),再出战
            open(PrebattleActivity.class);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 从游戏 / 机库 / 设置返回后刷新
        wallet.refresh();
        long top = Prefs.getBestScore(this);
        best.setText(t(R.string.menu_best, Lang.number(top)));
        best.setVisibility(top > 0 ? View.VISIBLE : View.INVISIBLE);

        int ship = Prefs.getSelectedShip(this);
        shipName.setText(t(Ships.NAMES[ship]));
        shipName.setTextColor(Ships.TOP[ship]);
        shipStats.setText(t(R.string.ship_stats, Ships.ATK[ship], Ships.HP[ship], Ships.SLOTS[ship]));
        deck.show(ship, Prefs.getSelectedWing(this));

        Prefs.SaveData save = Prefs.loadGame(this);
        endlessSub.setText(save != null ? t(R.string.menu_continue) + " · " + t(R.string.hud_wave, save.wave)
                : t(R.string.menu_new));
        int next = Levels.next(this);
        primarySub.setText(next < 0 ? "★ " + Levels.starCount(this) + "/" + Levels.ALL.length * 3
                : "\u2066" + Levels.ALL[next].code() + "\u2069  " + Levels.ALL[next].name(this));
        btnNew.setVisibility(save != null ? View.VISIBLE : View.GONE);
    }

    /** 滚动闪烁的星空。 */
    private static final class StarsView extends View {
        private static final int COUNT = 100;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final long start = SystemClock.uptimeMillis();
        private final float[] x = new float[COUNT], y = new float[COUNT], r = new float[COUNT], v = new float[COUNT];

        StarsView(Context c) {
            super(c);
            Random rnd = new Random(13);
            for (int i = 0; i < COUNT; i++) {
                x[i] = rnd.nextFloat();
                y[i] = rnd.nextFloat();
                r[i] = 0.5f + rnd.nextFloat() * 2f;
                v[i] = 20 + rnd.nextFloat() * 70;
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            float s = w / 720f, t = (SystemClock.uptimeMillis() - start) / 1000f;
            for (int i = 0; i < COUNT; i++) {
                int a = Math.max(30, 90 + (int) (90 * Math.sin(t * 2.4 + i * 1.7)));
                paint.setColor(Color.argb(a, 190, 215, 255));
                canvas.drawCircle(x[i] * w, (y[i] * h + t * v[i] * s) % h, r[i] * s, paint);
            }
            postInvalidateOnAnimation();
        }
    }

    /** 航母跑道 + 当前装备的战机与僚机。 */
    private static final class DeckView extends View {
        private final long start = SystemClock.uptimeMillis();
        private int ship, wing;

        DeckView(Context c) {
            super(c);
        }

        void show(int ship, int wing) {
            this.ship = ship;
            this.wing = wing;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            float u = Math.min(w / 624f, h / 520f), cx = w / 2f;
            float free = h - UiUtil.dp(getContext(), 74), cy = Math.min(h * .43f, free * .5f);   // 下方留给战机信息牌
            float t = (SystemClock.uptimeMillis() - start) / 1000f;
            Art art = UiUtil.art();
            float bottom = Math.min(w * .48f, 330 * u);
            art.deck(c, cx, 4 * u, h, bottom * .46f, bottom, u, t * 90 * u);
            UiUtil.formation(c, art, ship, wing, cx, cy + 5 * u * (float) Math.sin(t * 1.6), Math.min(118 * u, free * .4f), t);
            postInvalidateOnAnimation();
        }
    }
}
