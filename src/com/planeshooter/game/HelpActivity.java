package com.planeshooter.game;

import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 帮助:操作说明、道具、货币、连击、敌机图鉴、进度规则。 */
public class HelpActivity extends LocalizedActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout col = page(t(R.string.help_title), false, null);
        section(col, R.string.help_controls_title, R.string.help_controls_body);
        section(col, R.string.help_levels_title, R.string.help_levels_body);
        section(col, R.string.help_items_title, R.string.help_items_body);
        section(col, R.string.help_wingmen_title, R.string.help_wingmen_body);
        section(col, R.string.help_hangar_title, R.string.help_hangar_body);
        section(col, R.string.help_life_title, R.string.help_life_body);
        section(col, R.string.help_money_title, R.string.help_money_body);
        section(col, R.string.help_combo_title, R.string.help_combo_body);
        section(col, R.string.help_enemies_title, R.string.help_enemies_body);
        section(col, R.string.help_skill_title, R.string.help_skill_body);
        section(col, R.string.help_shop_title, R.string.help_shop_body);
        section(col, R.string.help_difficulty_title, R.string.help_difficulty_body);
        section(col, R.string.help_save_title, R.string.help_save_body);
    }

    private void section(LinearLayout parent, int head, int body) {
        LinearLayout box = UiUtil.panel(this, LinearLayout.VERTICAL);
        box.addView(UiUtil.startText(this, t(head), 18, Art.INK, true), UiUtil.rowLp(this, 0));
        TextView b = UiUtil.startText(this, t(body), 14, 0xFFC3CFD8, false);
        b.setLineSpacing(UiUtil.dp(this, 3), 1f);
        box.addView(b, UiUtil.rowLp(this, 8));
        parent.addView(box, UiUtil.rowLp(this, parent.getChildCount() == 0 ? 0 : 12));
    }
}
