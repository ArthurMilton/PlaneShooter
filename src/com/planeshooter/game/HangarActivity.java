package com.planeshooter.game;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 机库:先看后买。上方大图和数值对比,下方缩略图切换,底部一个购买/装备按钮。 */
public class HangarActivity extends LocalizedActivity {

    private static final int SHIP_COLS = 4, WING_COLS = 3;

    private boolean ships = true;       // 当前标签:战机 / 僚机
    private int shipView, wingView;     // 正在查看的型号(不一定拥有)

    private Preview preview;
    private TextView name, desc, skillName, skillDesc;
    private View skillPanel, attackRow, slotRow;
    private final TextView[] values = new TextView[2], deltas = new TextView[2];
    private final UiUtil.CompareBar[] bars = new UiUtil.CompareBar[2];
    private LinearLayout slots, grid;
    private FrameLayout action;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        shipView = Prefs.getSelectedShip(this);
        wingView = Prefs.getSelectedWing(this);

        action = new FrameLayout(this);
        LinearLayout col = page(t(R.string.hangar_title), true, action);

        col.addView(UiUtil.segmented(this, new String[]{t(R.string.tab_ships), t(R.string.tab_wings)}, 0, i -> {
            ships = i == 0;
            refresh();
        }), UiUtil.rowLp(this, 0));

        preview = new Preview(this);
        preview.setMinimumHeight(UiUtil.dp(this, 170));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1);
        plp.topMargin = UiUtil.dp(this, 8);
        col.addView(preview, plp);

        name = new UiUtil.FitText(this, "", 28, TypedValue.COMPLEX_UNIT_SP, Art.INK, Art.HEAD);
        name.setGravity(Gravity.START);
        col.addView(name, UiUtil.rowLp(this, 8));
        desc = UiUtil.startText(this, "", 14, Art.SUB, false);
        col.addView(desc, UiUtil.rowLp(this, 0));

        String[] labels = {t(R.string.stat_attack), t(R.string.stat_hp), t(R.string.stat_slots)};
        int labelW = labelWidth(labels);
        attackRow = statRow(0, labels[0], labelW);
        col.addView(attackRow, UiUtil.rowLp(this, 8));
        col.addView(statRow(1, labels[1], labelW), UiUtil.rowLp(this, 4));
        LinearLayout slotLine = UiUtil.box(this, LinearLayout.HORIZONTAL);
        slotLine.addView(UiUtil.startText(this, labels[2], 14, Art.SUB, true), fixed(labelW));
        slots = UiUtil.box(this, LinearLayout.HORIZONTAL);
        slotLine.addView(slots);
        slotRow = slotLine;
        col.addView(slotRow, UiUtil.rowLp(this, 4));

        LinearLayout skill = UiUtil.panel(this, LinearLayout.VERTICAL);
        skillName = UiUtil.startText(this, "", 16, Art.INK, true);
        UiUtil.startIcon(skillName, Art.I_SKILL, Art.SKILL, 9, 8);
        skillDesc = UiUtil.startText(this, "", 13, Art.SUB, false);
        skill.addView(skillName);
        skill.addView(skillDesc, UiUtil.rowLp(this, 3));
        skillPanel = skill;
        col.addView(skillPanel, UiUtil.rowLp(this, 10));

        grid = UiUtil.box(this, LinearLayout.VERTICAL);
        col.addView(grid, UiUtil.rowLp(this, 4));
        col.addView(UiUtil.startText(this, t(R.string.hangar_hint), 12, Art.MUTED, false), UiUtil.rowLp(this, 10));
        refresh();
    }

    // ================= 搭建 =================

    private int labelWidth(String[] labels) {
        Paint p = new Paint();
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 14, getResources().getDisplayMetrics()));
        float w = 0;
        for (String s : labels) w = Math.max(w, p.measureText(s));
        return (int) Math.min(w + UiUtil.dp(this, 14), getResources().getDisplayMetrics().widthPixels * .36f);
    }

    private LinearLayout.LayoutParams fixed(int width) {
        return new LinearLayout.LayoutParams(width, LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private View statRow(int i, String label, int labelW) {
        LinearLayout row = UiUtil.box(this, LinearLayout.HORIZONTAL);
        row.addView(UiUtil.startText(this, label, 14, Art.SUB, true), fixed(labelW));
        bars[i] = new UiUtil.CompareBar(this);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, UiUtil.dp(this, 12), 1);
        row.addView(bars[i], blp);
        values[i] = number(Art.INK);
        deltas[i] = number(Art.GREEN);
        row.addView(values[i], fixed(UiUtil.dp(this, 44)));
        row.addView(deltas[i], fixed(UiUtil.dp(this, 44)));
        return row;
    }

    private TextView number(int color) {
        TextView t = UiUtil.makeText(this, "", 16, color, true);
        t.setTypeface(Art.NUM);
        t.setTextDirection(View.TEXT_DIRECTION_LTR);      // 从右往左的语言里正负号也在数字前面
        t.setGravity(getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL
                ? Gravity.LEFT : Gravity.RIGHT);
        t.setSingleLine(true);
        return t;
    }

    // ================= 刷新 =================

    @Override
    void refresh() {
        super.refresh();
        int idx = ships ? shipView : wingView;
        int using = ships ? Prefs.getSelectedShip(this) : Prefs.getSelectedWing(this);
        preview.show(ships, shipView, wingView);
        name.setText(t(ships ? Ships.NAMES[idx] : Ships.WING_NAMES[idx]));
        name.setTextColor(ships ? Ships.TOP[idx] : Ships.WING_COLORS[idx]);
        desc.setText(t(ships ? Ships.DESCS[idx] : Ships.WING_DESCS[idx]));

        if (ships) stat(0, Ships.ATK, idx, using);
        stat(1, ships ? Ships.HP : Ships.WING_HP, idx, using);
        attackRow.setVisibility(ships ? View.VISIBLE : View.GONE);
        slotRow.setVisibility(ships ? View.VISIBLE : View.GONE);
        skillPanel.setVisibility(ships ? View.VISIBLE : View.GONE);
        if (ships) {
            slots.removeAllViews();
            for (int i = 0; i < 4; i++) {
                View v = new View(this);
                v.setBackground(new SlotDrawable(this, i < Ships.SLOTS[idx] ? Art.INK : 0xFF33424E));
                slots.addView(v, new LinearLayout.LayoutParams(UiUtil.dp(this, 26), UiUtil.dp(this, 22)));
            }
            slotRow.setContentDescription(t(R.string.stat_slots) + " " + Ships.SLOTS[idx]);
            skillName.setText(t(Ships.SHIP_SKILL[idx]));
            skillDesc.setText(t(Ships.SKILL_DESCS[idx]));
        }
        buildGrid(idx, using);
        buildAction(idx, using);
    }

    private void stat(int i, int[] table, int idx, int using) {
        float max = 0;
        for (int v : table) max = Math.max(max, v);
        bars[i].set(table[idx] / max, table[using] / max);
        values[i].setText(String.valueOf(table[idx]));
        int d = table[idx] - table[using];
        deltas[i].setText(d == 0 ? "" : (d > 0 ? "+" : "-") + Math.abs(d));
        deltas[i].setTextColor(d > 0 ? Art.GREEN : Art.RED);
    }

    private void buildGrid(int idx, int using) {
        grid.removeAllViews();
        int count = ships ? Ships.NAMES.length : Ships.WING_NAMES.length;
        int cols = ships ? SHIP_COLS : WING_COLS, owned = 0;
        LinearLayout row = null;
        for (int k = 0; k < count; k++) {
            int i = ships ? k : Ships.WING_ORDER[k];
            if (k % cols == 0) grid.addView(row = UiUtil.box(this, LinearLayout.HORIZONTAL), UiUtil.rowLp(this, 7));
            if (owned(i)) owned++;
            row.addView(thumb(i, i == idx, i == using), UiUtil.fillLp(this, k % cols == 0 ? 0 : 7));
        }
        if (ships) {
            TextView total = UiUtil.makeText(this, t(R.string.owned_count, owned + "/" + count), 13, Art.SUB, true);
            row.addView(total, UiUtil.fillLp(this, 7));
        }
    }

    private View thumb(final int i, boolean viewing, boolean using) {
        LinearLayout cell = UiUtil.box(this, LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setPadding(UiUtil.dp(this, 3), UiUtil.dp(this, 6), UiUtil.dp(this, 3), UiUtil.dp(this, 6));
        cell.setBackground(UiUtil.pressable(this, viewing ? Art.RAISED : Art.PANEL, Art.RAISED,
                viewing ? Art.YELLOW : Art.LINE, 8));
        View pic = new View(this);
        pic.setBackground(new ModelDrawable(ships, i));
        cell.addView(pic, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, UiUtil.dp(this, 48)));

        TextView label;
        if (using || owned(i)) {
            label = new UiUtil.FitText(this, t(using ? R.string.in_use : R.string.owned), 13,
                    TypedValue.COMPLEX_UNIT_SP, using ? Art.GREEN : Art.SUB, Art.BOLD);
        } else {
            label = priceText(i, 14, Art.INK);
        }
        LinearLayout.LayoutParams llp = fixed(LinearLayout.LayoutParams.WRAP_CONTENT);
        llp.topMargin = UiUtil.dp(this, 3);
        cell.addView(label, llp);
        cell.setContentDescription(t(ships ? Ships.NAMES[i] : Ships.WING_NAMES[i]) + ", " + label.getText());
        UiUtil.onClick(cell, () -> {
            if (ships) shipView = i;
            else wingView = i;
            refresh();
        });
        return cell;
    }

    private TextView priceText(int i, float sp, int color) {
        TextView t = new UiUtil.FitText(this, Lang.number(price(i)), sp, TypedValue.COMPLEX_UNIT_SP, color, Art.NUM);
        UiUtil.startIcon(t, diamond(i) ? Art.I_DIAMOND : Art.I_COIN, diamond(i) ? Art.DIAMOND : Art.COIN, sp * .43f, 4);
        return t;
    }

    /** 底部按钮:使用中 / 装备 / 购买并装备 / 还差多少。 */
    private void buildAction(final int idx, int using) {
        action.removeAllViews();
        TextView b;
        long missing = price(idx) - bank(idx);
        if (idx == using) {
            b = UiUtil.makeButton(this, t(R.string.in_use), UiUtil.NORMAL);
            b.setBackground(new UiUtil.CutDrawable(this, Art.DIM, Art.LINE, 14));
            b.setTextColor(Art.GREEN);
        } else if (owned(idx)) {
            b = UiUtil.makeButton(this, t(R.string.hangar_equip), UiUtil.PRIMARY);
            UiUtil.onClick(b, () -> equip(idx));
        } else if (missing > 0) {
            b = UiUtil.makeButton(this, t(diamond(idx) ? R.string.need_diamonds : R.string.need_coins,
                    Lang.number(missing)), UiUtil.NORMAL);
            b.setBackground(new UiUtil.CutDrawable(this, Art.DIM, Art.LINE, 14));
            b.setTextColor(Art.RED);
        } else {
            b = UiUtil.makeButton(this, "", UiUtil.PRIMARY);
            b.setText(android.text.TextUtils.concat(t(R.string.buy_equip) + "  ", UiUtil.iconText(
                    diamond(idx) ? Art.I_DIAMOND : Art.I_COIN, Art.ON_YELLOW, Lang.number(price(idx)))));
            b.setContentDescription(t(R.string.buy_equip) + ", " + Lang.number(price(idx)));
            UiUtil.onClick(b, () -> buy(idx));
        }
        b.setMinHeight(UiUtil.dp(this, 60));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        action.addView(b, p);
    }

    // ================= 数据 =================

    private boolean owned(int i) {
        return ships ? Prefs.isShipOwned(this, i) : Prefs.isWingOwned(this, i);
    }

    private long price(int i) {
        return ships ? Ships.PRICES[i] : Ships.WING_PRICES[i];
    }

    private boolean diamond(int i) {
        return ships ? Ships.DIAMOND[i] : Ships.WING_DIAMOND[i];
    }

    private long bank(int i) {
        return diamond(i) ? Prefs.getDiamonds(this) : Prefs.getCoins(this);
    }

    private void buy(int i) {
        if (owned(i) || bank(i) < price(i)) return;
        if (diamond(i)) Prefs.addDiamonds(this, -price(i));
        else Prefs.addCoins(this, -price(i));
        if (ships) Prefs.ownShip(this, i);
        else Prefs.ownWing(this, i);
        SoundManager.get(this).play(SoundManager.POWERUP);
        equip(i);
    }

    private void equip(int i) {
        if (ships) Prefs.setSelectedShip(this, i);
        else Prefs.setSelectedWing(this, i);
        refresh();
    }

    // ================= 图形 =================

    /** 缩略图里的战机或僚机。 */
    private static final class ModelDrawable extends UiUtil.Plain {
        private final boolean ship;
        private final int index;

        ModelDrawable(boolean ship, int index) {
            this.ship = ship;
            this.index = index;
        }

        @Override
        public void draw(Canvas c) {
            float x = getBounds().exactCenterX(), y = getBounds().exactCenterY(), r = getBounds().height() * .48f;
            if (ship) UiUtil.art().ship(c, index, x, y, Math.min(r, getBounds().width() * .43f), false);
            else UiUtil.art().wing(c, index, x, y + r * .06f, r * .9f);
        }
    }

    private static final class SlotDrawable extends UiUtil.Plain {
        private final int color;
        private final float r;

        SlotDrawable(Context c, int color) {
            this.color = color;
            r = UiUtil.dp(c, 9);
        }

        @Override
        public void draw(Canvas c) {
            UiUtil.art().wingMark(c, getBounds().exactCenterX(), getBounds().exactCenterY(), r, color);
        }
    }

    /** 跑道上的大图。 */
    private static final class Preview extends View {
        private boolean ships;
        private int ship, wing;

        Preview(Context c) {
            super(c);
        }

        void show(boolean ships, int ship, int wing) {
            this.ships = ships;
            this.ship = ship;
            this.wing = wing;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), cx = w / 2f;
            if (w == 0 || h == 0) return;
            float u = Math.min(w / 640f, h / 420f), t = android.os.SystemClock.uptimeMillis() / 1000f;
            Art art = UiUtil.art();
            float bottom = Math.min(w * .48f, 320 * u);
            art.deck(c, cx, 4 * u, h, bottom * .53f, bottom, u, t * 90 * u);
            if (ships) UiUtil.formation(c, art, ship, wing, cx, h * .5f, 150 * u, t);
            else {
                art.wingFlame(c, wing, cx, h * .5f, 110 * u, .5f + .5f * (float) Math.sin(t * 16));
                art.wing(c, wing, cx, h * .5f, 110 * u);
            }
            postInvalidateOnAnimation();
        }
    }
}
