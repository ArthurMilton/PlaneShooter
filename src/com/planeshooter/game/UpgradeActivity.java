package com.planeshooter.game;

import android.app.Activity;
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

/** 强化商店:用游戏中拾取的金币购买永久强化。 */
public class UpgradeActivity extends Activity {

    private static final String[] NAMES = {"初始火力", "强化装甲", "炸弹挂载", "金币磁铁", "武器伤害"};
    private static final String[] DESCS = {
            "新游戏开局火力等级 +1",
            "生命值上限 +25(基础随战机)",
            "新游戏开局炸弹 +1",
            "扩大金币/道具的吸附范围",
            "全部武器伤害 +10%,可无限强化",
    };
    // 前四项各等级价格;长度即等级上限(武器伤害无上限,价格按公式增长)
    private static final long[][] COSTS = {
            {800, 2500, 6000},
            {1200, 3500},
            {1000, 3000},
            {600, 1800, 4000},
    };

    /** 武器伤害第 level 级的价格:800 × 1.5^level,越来越贵。 */
    private static long dmgCost(int level) {
        return (long) (800 * Math.pow(1.5, level));
    }

    private TextView coinText;
    private LinearLayout listCol;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiUtil.applyImmersive(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(UiUtil.C_BG);
        scroll.setFillViewport(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = UiUtil.dp(this, 24);
        col.setPadding(pad, UiUtil.dp(this, 48), pad, pad);
        scroll.addView(col);

        TextView title = UiUtil.makeText(this, "强 化 战 机", 30, UiUtil.C_ACCENT, true);
        col.addView(title, vlp(0));

        coinText = UiUtil.makeText(this, "", 18, UiUtil.C_GOLD, true);
        col.addView(coinText, vlp(10));

        listCol = new LinearLayout(this);
        listCol.setOrientation(LinearLayout.VERTICAL);
        col.addView(listCol, vlp(16));

        TextView hint = UiUtil.makeText(this,
                "金币在游戏中击坠敌机获得,自动累计。强化对「新游戏」生效。",
                13, 0x9990A4AE, false);
        col.addView(hint, vlp(16));

        Button back = UiUtil.makeButton(this, "返 回", UiUtil.C_PRIMARY);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                UiUtil.dp(this, 220), LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = UiUtil.dp(this, 24);
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SoundManager.get(UpgradeActivity.this).play(SoundManager.CLICK);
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
        coinText.setText(String.format(Locale.getDefault(), "金币:%,d", Prefs.getCoins(this)));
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
        bg.setStroke(UiUtil.dp(this, 1), 0x33FFFFFF);
        row.setBackground(bg);

        int level = Prefs.getUpgrade(this, kind);
        int maxLevel = kind == 4 ? Integer.MAX_VALUE : COSTS[kind].length;
        long coins = Prefs.getCoins(this);

        // 左侧:名称 + 描述 + 等级点
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        info.setLayoutParams(ilp);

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

        // 等级显示(无限项用数字,有限项用圆点)
        TextView lvl = new TextView(this);
        if (kind == 4) {
            lvl.setText("等级  Lv." + level + (level > 0 ? "(伤害 +" + level * 10 + "%)" : ""));
            lvl.setTextColor(level > 0 ? UiUtil.C_GOLD : UiUtil.C_PRIMARY);
        } else {
            StringBuilder pips = new StringBuilder("等级  ");
            for (int i = 0; i < maxLevel; i++) {
                pips.append(i < level ? "●" : "○");
            }
            lvl.setText(pips.toString());
            lvl.setTextColor(level >= maxLevel ? UiUtil.C_GOLD : UiUtil.C_PRIMARY);
        }
        lvl.setTextSize(13);
        info.addView(lvl);

        row.addView(info);

        // 右侧:购买按钮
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
            final long cost = kind == 4 ? dmgCost(level) : COSTS[kind][level];
            buy.setText(String.format(Locale.getDefault(), "%,d 金币", cost));
            boolean afford = coins >= cost;
            buy.setTextColor(afford ? Color.WHITE : 0xFF78909C);
            bbg.setColor(afford ? 0xCC2E7D32 : 0x22FFFFFF);
            buy.setEnabled(afford);
            final int lv = level;
            buy.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (Prefs.getCoins(UpgradeActivity.this) < cost) return;
                    Prefs.addCoins(UpgradeActivity.this, -cost);
                    Prefs.setUpgrade(UpgradeActivity.this, kind, lv + 1);
                    SoundManager.get(UpgradeActivity.this).play(SoundManager.POWERUP);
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
