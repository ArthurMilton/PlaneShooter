package com.planeshooter.game;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/** 战前准备:用钻石购买永久强化(初始火力 / 强化装甲 / 炸弹挂载 / 金币磁铁),然后出战。 */
public class PrebattleActivity extends Activity {

    // 钻石永久强化:kind 0 火力 1 装甲 2 炸弹 3 磁铁
    private static final String[] NAMES = {"初始火力", "强化装甲", "炸弹挂载", "金币磁铁"};
    private static final String[] DESCS = {
            "开局火力等级 +1",
            "生命值上限 +25",
            "开局炸弹 +1",
            "扩大金币/道具吸附范围",
    };
    private static final int[] MAXLV = {3, 2, 2, 3};

    private TextView diamondText;
    private LinearLayout listCol;

    /** 第 level 级价格:30 钻石起,每级翻倍(30/60/120…)。 */
    private static long cost(int level) {
        return (long) (30 * Math.pow(2, level));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiUtil.applyImmersive(this);

        // shopMode=true:从局内补给站打开「基础补给」,不归零、不开新局
        final boolean shopMode = getIntent().getBooleanExtra("shop", false);
        if (!shopMode) {
            // 新游戏的战前准备:把全部强化归零,本局重新用钻石配置
            Prefs.resetUpgrades(this);
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(UiUtil.C_BG);
        scroll.setFillViewport(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = UiUtil.dp(this, 24);
        col.setPadding(pad, UiUtil.dp(this, 44), pad, pad);
        scroll.addView(col);

        TextView title = UiUtil.makeText(this, shopMode ? "基 础 补 给" : "战 前 准 备", 30, 0xFF40C4FF, true);
        col.addView(title, vlp(0));

        diamondText = UiUtil.makeText(this, "", 18, 0xFF80D8FF, true);
        col.addView(diamondText, vlp(8));

        TextView sub = UiUtil.makeText(this,
                shopMode ? "用钻石现场补强(立即生效)" : "每局开战前用钻石配置,本局生效,重开归零",
                13, 0x99B0BEC5, false);
        col.addView(sub, vlp(4));

        listCol = new LinearLayout(this);
        listCol.setOrientation(LinearLayout.VERTICAL);
        col.addView(listCol, vlp(14));

        if (!shopMode) {
            Button fight = UiUtil.makeButton(this, "出  战", UiUtil.C_ACCENT);
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                    UiUtil.dp(this, 240), LinearLayout.LayoutParams.WRAP_CONTENT);
            flp.topMargin = UiUtil.dp(this, 24);
            flp.gravity = Gravity.CENTER_HORIZONTAL;
            fight.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    SoundManager.get(PrebattleActivity.this).play(SoundManager.CLICK);
                    Intent i = new Intent(PrebattleActivity.this, GameActivity.class);
                    i.putExtra(GameActivity.EXTRA_CONTINUE, false);
                    startActivity(i);
                    finish();
                }
            });
            col.addView(fight, flp);
        }

        Button back = UiUtil.makeButton(this, "返 回", 0xFF9E9E9E);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                UiUtil.dp(this, 240), LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = UiUtil.dp(this, 12);
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SoundManager.get(PrebattleActivity.this).play(SoundManager.CLICK);
                finish();
            }
        });
        col.addView(back, blp);

        setContentView(scroll);
        refresh();
    }

    private LinearLayout.LayoutParams vlp(int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = UiUtil.dp(this, topDp);
        return p;
    }

    private void refresh() {
        diamondText.setText(String.format(Locale.getDefault(), "钻石:%,d", Prefs.getDiamonds(this)));
        listCol.removeAllViews();
        for (int i = 0; i < NAMES.length; i++) {
            listCol.addView(makeRow(i), vlp(12));
        }
    }

    private View makeRow(final int kind) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int p = UiUtil.dp(this, 14);
        row.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x14FFFFFF);
        bg.setCornerRadius(UiUtil.dp(this, 12));
        bg.setStroke(UiUtil.dp(this, 1), 0x3340C4FF);
        row.setBackground(bg);

        int level = Prefs.getUpgrade(this, kind);
        int maxLevel = MAXLV[kind];
        long diamonds = Prefs.getDiamonds(this);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView name = new TextView(this);
        name.setText(NAMES[kind]);
        name.setTextSize(17);
        name.setTextColor(Color.WHITE);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        info.addView(name);

        TextView desc = new TextView(this);
        desc.setText(DESCS[kind]);
        desc.setTextSize(13);
        desc.setTextColor(0xFF90A4AE);
        info.addView(desc);

        StringBuilder pips = new StringBuilder("等级  ");
        for (int i = 0; i < maxLevel; i++) pips.append(i < level ? "●" : "○");
        TextView lvl = new TextView(this);
        lvl.setText(pips.toString());
        lvl.setTextSize(13);
        lvl.setTextColor(level >= maxLevel ? 0xFF40C4FF : 0xFF80D8FF);
        info.addView(lvl);
        row.addView(info);

        Button buy = new Button(this);
        buy.setAllCaps(false);
        buy.setTextSize(14);
        buy.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable bbg = new GradientDrawable();
        bbg.setCornerRadius(UiUtil.dp(this, 10));
        if (level >= maxLevel) {
            buy.setText("已满级");
            buy.setTextColor(0xFFB0BEC5);
            bbg.setColor(0x22FFFFFF);
            buy.setEnabled(false);
        } else {
            final long c = cost(level);
            buy.setText(String.format(Locale.getDefault(), "%,d 钻", c));
            boolean afford = diamonds >= c;
            buy.setTextColor(afford ? Color.WHITE : 0xFF78909C);
            bbg.setColor(afford ? 0xCC1565C0 : 0x22FFFFFF);
            buy.setEnabled(afford);
            buy.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (Prefs.getDiamonds(PrebattleActivity.this) < c) return;
                    Prefs.addDiamonds(PrebattleActivity.this, -c);
                    Prefs.setUpgrade(PrebattleActivity.this, kind, Prefs.getUpgrade(PrebattleActivity.this, kind) + 1);
                    SoundManager.get(PrebattleActivity.this).play(SoundManager.POWERUP);
                    refresh();
                }
            });
        }
        buy.setBackground(bbg);
        buy.setPadding(UiUtil.dp(this, 16), UiUtil.dp(this, 8), UiUtil.dp(this, 16), UiUtil.dp(this, 8));
        row.addView(buy);
        return row;
    }

    @Override
    protected void onResume() {
        super.onResume();
        UiUtil.applyImmersive(this);
    }
}
