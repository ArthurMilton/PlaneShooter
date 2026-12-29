package com.planeshooter.game;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

/** 强化商店:用游戏中拾取的金币购买永久强化。 */
public class UpgradeActivity extends LocalizedActivity {

    private static final int DAMAGE = 4;
    private static final int[] NAMES = {
            R.string.up_fire, R.string.up_armor, R.string.up_bomb, R.string.up_magnet, R.string.up_damage};
    private static final int[] DESCS = {
            R.string.up_fire_desc, R.string.up_armor_desc, R.string.up_bomb_desc, R.string.up_magnet_desc,
            R.string.up_damage_desc};
    private static final int[] ICONS = {Art.I_GUN, Art.I_SHIELD, Art.I_BOMB, Art.I_MAGNET, Art.I_GUN};
    // 前四项各等级价格;长度即等级上限(武器伤害无上限,价格按公式增长)
    private static final long[][] COSTS = {
            {800, 2500, 6000},
            {1200, 3500},
            {1000, 3000},
            {600, 1800, 4000},
    };

    private LinearLayout list;

    /** 该项下一级的价格;已满级返回 -1。武器伤害为 800 × 1.5^level,越来越贵。 */
    private static long cost(int kind, int level) {
        if (kind == DAMAGE) return (long) (800 * Math.pow(1.5, level));
        return level < COSTS[kind].length ? COSTS[kind][level] : -1;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout col = page(t(R.string.upgrade_title), true, null);
        list = UiUtil.box(this, LinearLayout.VERTICAL);
        col.addView(list, UiUtil.rowLp(this, 0));
        col.addView(UiUtil.startText(this, t(R.string.upgrade_hint), 13, Art.MUTED, false), UiUtil.rowLp(this, 16));
        refresh();
    }

    @Override
    void refresh() {
        super.refresh();
        list.removeAllViews();
        for (int i = 0; i < NAMES.length; i++) {
            final int kind = i;
            int level = Prefs.getUpgrade(this, kind);
            long price = cost(kind, level);
            View lv = kind == DAMAGE
                    ? UiUtil.startText(this, "Lv." + level
                    + (level > 0 ? " " + t(R.string.up_damage_bonus, level * 10) : ""), 13, Art.GREEN, true)
                    : UiUtil.levelPips(this, level, COSTS[kind].length);
            list.addView(UiUtil.upgradeRow(this, ICONS[kind], t(NAMES[kind]), t(DESCS[kind]), lv,
                    price, price - Prefs.getCoins(this), false, () -> buy(kind)), UiUtil.rowLp(this, 10));
        }
    }

    private void buy(int kind) {
        int level = Prefs.getUpgrade(this, kind);
        long price = cost(kind, level);
        if (price < 0 || Prefs.getCoins(this) < price) return;
        Prefs.addCoins(this, -price);
        Prefs.setUpgrade(this, kind, level + 1);
        SoundManager.get(this).play(SoundManager.POWERUP);
        refresh();
    }
}
