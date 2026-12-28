package com.planeshooter.game;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 原生页面的公共部分:沉浸式全屏,按所选语言显示,语言改变后自动刷新;并提供统一的页面骨架。 */
abstract class LocalizedActivity extends Activity {

    private String shownLang;
    private UiUtil.Wallet wallet;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Lang.wrap(base));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        shownLang = Lang.current(this);
        UiUtil.applyImmersive(this);
        Lang.applyDirection(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        UiUtil.applyImmersive(this);
        Lang.useAsDefault(this);
        // 在设置页换了语言后返回:重建本页
        if (!shownLang.equals(Lang.current(this))) recreate();
    }

    String t(int id, Object... args) {
        return Lang.text(this, id, args);
    }

    /**
     * 标准页面:固定的顶栏(返回 + 标题,可带钱包)、可滚动的内容、固定在底部的 footer(可为空)。
     * 返回内容列,往里加控件即可。
     */
    LinearLayout page(String title, boolean withWallet, View footer) {
        LinearLayout root = UiUtil.box(this, LinearLayout.VERTICAL);
        root.setBackground(new UiUtil.StarsDrawable(this));
        int side = UiUtil.sidePad(this);

        LinearLayout header = UiUtil.box(this, LinearLayout.HORIZONTAL);
        header.setPaddingRelative(side - UiUtil.dp(this, 14), 0, side, UiUtil.dp(this, 8));
        UiUtil.padForCutout(header, 24);
        View back = UiUtil.iconButton(this, Art.I_BACK, Art.INK, t(R.string.back), false);
        UiUtil.onClick(back, this::finish);
        header.addView(back);
        TextView head = new UiUtil.FitText(this, title, 25, android.util.TypedValue.COMPLEX_UNIT_SP, Art.INK, Art.HEAD);
        head.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        boolean ownRow = false;       // 标题较长时另起一行,免得被钱包挤成小字
        if (withWallet) {
            wallet = new UiUtil.Wallet(this, this::refresh);
            wallet.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
            float room = getResources().getDisplayMetrics().widthPixels - 2 * side - UiUtil.dp(this, 44)
                    - wallet.getMeasuredWidth();
            ownRow = head.getPaint().measureText(title) * .75f > room;
        }
        header.addView(ownRow ? new android.widget.Space(this) : head, UiUtil.fillLp(this, 2));
        if (withWallet) header.addView(wallet, UiUtil.wrapLp(this, 8));
        root.addView(header);
        if (ownRow) {
            head.setPadding(side, 0, side, UiUtil.dp(this, 4));
            root.addView(head, UiUtil.rowLp(this, 0));
        }

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout col = UiUtil.box(this, LinearLayout.VERTICAL);
        col.setPadding(side, UiUtil.dp(this, 6), side, UiUtil.dp(this, 24));
        scroll.addView(col);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));

        if (footer != null) {
            LinearLayout foot = UiUtil.box(this, LinearLayout.VERTICAL);
            foot.setPadding(side, UiUtil.dp(this, 10), side, UiUtil.dp(this, 24));
            foot.addView(footer, UiUtil.rowLp(this, 0));
            root.addView(foot);
        }
        setContentView(root);
        return col;
    }

    /** 金币、钻石或装备变化后刷新页面。 */
    void refresh() {
        if (wallet != null) wallet.refresh();
    }

    /** 小节标题。 */
    TextView sectionLabel(String text) {
        return UiUtil.startText(this, text, 14, Art.SUB, true);
    }
}
