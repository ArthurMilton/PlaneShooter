package com.planeshooter.game;

import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 战前准备:用钻石购买本局强化(初始火力 / 强化装甲 / 炸弹挂载 / 金币磁铁),然后出战。 */
public class PrebattleActivity extends LocalizedActivity {

    // 钻石强化:kind 0 火力 1 装甲 2 炸弹 3 磁铁
    private static final int[] NAMES = {
            R.string.up_fire, R.string.up_armor, R.string.up_bomb, R.string.up_magnet};
    private static final int[] DESCS = {
            R.string.up_fire_desc, R.string.up_armor_desc, R.string.up_bomb_desc, R.string.up_magnet_desc};
    private static final int[] ICONS = {Art.I_GUN, Art.I_SHIELD, Art.I_BOMB, Art.I_MAGNET};
    private static final int[] MAXLV = {3, 2, 2, 3};

    private LinearLayout list;

    /** 第 level 级价格:30 钻石起,每级翻倍(30/60/120…)。 */
    private static long cost(int level) {
        return (long) (30 * Math.pow(2, level));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // shopMode=true:从局内补给站打开「基础补给」,不归零、不开新局
        boolean shopMode = getIntent().getBooleanExtra("shop", false);
        if (!shopMode) {
            // 新游戏的战前准备:把全部强化归零,本局重新用钻石配置
            Prefs.resetUpgrades(this);
        }

        TextView fight = null;
        if (!shopMode) {
            fight = UiUtil.makeButton(this, t(R.string.prebattle_fight), UiUtil.PRIMARY);
            UiUtil.onClick(fight, () -> {
                Intent i = new Intent(this, GameActivity.class);
                i.putExtra(GameActivity.EXTRA_CONTINUE, false);
                startActivity(i);
                finish();
            });
        }
        LinearLayout col = page(t(shopMode ? R.string.basic_title : R.string.prebattle_title), true, fight);
        col.addView(UiUtil.startText(this, t(shopMode ? R.string.basic_sub : R.string.prebattle_sub),
                14, Art.SUB, false), UiUtil.rowLp(this, 0));
        list = UiUtil.box(this, LinearLayout.VERTICAL);
        col.addView(list, UiUtil.rowLp(this, 4));
        refresh();
    }

    @Override
    void refresh() {
        super.refresh();
        list.removeAllViews();
        for (int i = 0; i < NAMES.length; i++) {
            final int kind = i;
            int level = Prefs.getUpgrade(this, kind);
            long price = level >= MAXLV[kind] ? -1 : cost(level);
            list.addView(UiUtil.upgradeRow(this, ICONS[kind], t(NAMES[kind]), t(DESCS[kind]),
                    UiUtil.levelPips(this, level, MAXLV[kind]), price, price - Prefs.getDiamonds(this), true,
                    () -> buy(kind)), UiUtil.rowLp(this, 10));
        }
    }

    private void buy(int kind) {
        int level = Prefs.getUpgrade(this, kind);
        if (level >= MAXLV[kind] || Prefs.getDiamonds(this) < cost(level)) return;
        Prefs.addDiamonds(this, -cost(level));
        Prefs.setUpgrade(this, kind, level + 1);
        SoundManager.get(this).play(SoundManager.POWERUP);
        refresh();
    }
}
