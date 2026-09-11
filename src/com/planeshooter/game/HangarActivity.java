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

/** 机库:购买/切换战机与僚机类型。 */
public class HangarActivity extends Activity {

    private TextView coinText;
    private LinearLayout shipCol, wingCol;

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

        TextView title = UiUtil.makeText(this, "机 库", 30, 0xFF8C9EFF, true);
        col.addView(title, vlp(0));

        coinText = UiUtil.makeText(this, "", 18, UiUtil.C_GOLD, true);
        col.addView(coinText, vlp(10));

        col.addView(sectionLabel("战机(前 4 架金币购买,后 3 架钻石购买)"), vlp(20));
        shipCol = new LinearLayout(this);
        shipCol.setOrientation(LinearLayout.VERTICAL);
        col.addView(shipCol, vlp(8));

        col.addView(sectionLabel("僚机类型(前 3 种金币,后 3 种钻石;击坠掉 W 部署)"), vlp(24));
        wingCol = new LinearLayout(this);
        wingCol.setOrientation(LinearLayout.VERTICAL);
        col.addView(wingCol, vlp(8));

        TextView hint = UiUtil.makeText(this,
                "切换战机/僚机类型对「新游戏」生效;僚机血量为主机上限的 80%。",
                13, 0x9990A4AE, false);
        col.addView(hint, vlp(14));

        Button exch = UiUtil.makeButton(this, "兑换:20 钻 → 10000 金", 0xFF26A69A);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                UiUtil.dp(this, 280), LinearLayout.LayoutParams.WRAP_CONTENT);
        elp.topMargin = UiUtil.dp(this, 18);
        elp.gravity = Gravity.CENTER_HORIZONTAL;
        exch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Prefs.getDiamonds(HangarActivity.this) >= 20) {
                    Prefs.addDiamonds(HangarActivity.this, -20);
                    Prefs.addCoins(HangarActivity.this, 10000);
                    SoundManager.get(HangarActivity.this).play(SoundManager.POWERUP);
                    refresh();
                } else {
                    SoundManager.get(HangarActivity.this).play(SoundManager.CLICK);
                }
            }
        });
        col.addView(exch, elp);

        Button back = UiUtil.makeButton(this, "返 回", UiUtil.C_PRIMARY);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                UiUtil.dp(this, 220), LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = UiUtil.dp(this, 14);
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SoundManager.get(HangarActivity.this).play(SoundManager.CLICK);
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

    private TextView sectionLabel(String text) {
        TextView t = UiUtil.makeText(this, text, 14, 0xFF607D8B, true);
        t.setGravity(Gravity.START);
        return t;
    }

    private void refresh() {
        coinText.setText(String.format(Locale.getDefault(), "金币:%,d    钻石:%,d",
                Prefs.getCoins(this), Prefs.getDiamonds(this)));
        shipCol.removeAllViews();
        for (int i = 0; i < Ships.NAMES.length; i++) {
            shipCol.addView(makeRow(true, i), vlp(10));
        }
        wingCol.removeAllViews();
        for (int i = 0; i < Ships.WING_NAMES.length; i++) {
            wingCol.addView(makeRow(false, i), vlp(10));
        }
    }

    private View makeRow(final boolean isShip, final int idx) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int p = UiUtil.dp(this, 13);
        row.setPadding(p, p, p, p);

        boolean owned = isShip ? Prefs.isShipOwned(this, idx) : Prefs.isWingOwned(this, idx);
        boolean selected = idx == (isShip ? Prefs.getSelectedShip(this) : Prefs.getSelectedWing(this));
        final long price = isShip ? Ships.PRICES[idx] : Ships.WING_PRICES[idx];
        final boolean diamond = isShip ? Ships.DIAMOND[idx] : Ships.WING_DIAMOND[idx];
        long bank = diamond ? Prefs.getDiamonds(this) : Prefs.getCoins(this);
        int accent = isShip ? Ships.TOP[idx] : Ships.WING_COLORS[idx];

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(selected ? 0x2200E676 : 0x14FFFFFF);
        bg.setCornerRadius(UiUtil.dp(this, 12));
        bg.setStroke(UiUtil.dp(this, selected ? 2 : 1), selected ? UiUtil.C_ACCENT : 0x33FFFFFF);
        row.setBackground(bg);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setLayoutParams(new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView name = new TextView(this);
        name.setText((isShip ? Ships.NAMES[idx] : Ships.WING_NAMES[idx]) + (selected ? "(使用中)" : ""));
        name.setTextSize(16);
        name.setTextColor(accent);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        info.addView(name);

        TextView desc = new TextView(this);
        desc.setText(isShip ? Ships.shipDesc(idx) : Ships.WING_DESCS[idx]);
        desc.setTextSize(13);
        desc.setTextColor(0xFF90A4AE);
        info.addView(desc);
        row.addView(info);

        Button btn = new Button(this);
        btn.setAllCaps(false);
        btn.setTextSize(14);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable bbg = new GradientDrawable();
        bbg.setCornerRadius(UiUtil.dp(this, 10));
        if (selected) {
            btn.setText("已装备");
            btn.setTextColor(0xFF80CBC4);
            bbg.setColor(0x2200E676);
            btn.setEnabled(false);
        } else if (owned) {
            btn.setText("装 备");
            btn.setTextColor(Color.WHITE);
            bbg.setColor(0xCC1565C0);
            btn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (isShip) Prefs.setSelectedShip(HangarActivity.this, idx);
                    else Prefs.setSelectedWing(HangarActivity.this, idx);
                    SoundManager.get(HangarActivity.this).play(SoundManager.CLICK);
                    refresh();
                }
            });
        } else {
            boolean afford = bank >= price;
            btn.setText(String.format(Locale.getDefault(), "%,d %s", price, diamond ? "钻石" : "金币"));
            btn.setTextColor(afford ? Color.WHITE : 0xFF78909C);
            bbg.setColor(afford ? (diamond ? 0xCC1565C0 : 0xCC2E7D32) : 0x22FFFFFF);
            btn.setEnabled(afford);
            btn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    long have = diamond ? Prefs.getDiamonds(HangarActivity.this) : Prefs.getCoins(HangarActivity.this);
                    if (have < price) return;
                    if (diamond) Prefs.addDiamonds(HangarActivity.this, -price);
                    else Prefs.addCoins(HangarActivity.this, -price);
                    if (isShip) {
                        Prefs.ownShip(HangarActivity.this, idx);
                        Prefs.setSelectedShip(HangarActivity.this, idx);
                    } else {
                        Prefs.ownWing(HangarActivity.this, idx);
                        Prefs.setSelectedWing(HangarActivity.this, idx);
                    }
                    SoundManager.get(HangarActivity.this).play(SoundManager.POWERUP);
                    refresh();
                }
            });
        }
        btn.setBackground(bbg);
        btn.setPadding(UiUtil.dp(this, 14), UiUtil.dp(this, 8), UiUtil.dp(this, 14), UiUtil.dp(this, 8));
        row.addView(btn);
        return row;
    }

    @Override
    protected void onResume() {
        super.onResume();
        UiUtil.applyImmersive(this);
    }
}
