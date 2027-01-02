package com.planeshooter.game;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ReplacementSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Random;

/** 菜单页面共用的部件:按钮、面板、图标、钱包、对话框、沉浸式全屏。配色与图形见 Art。 */
public final class UiUtil {

    // 按钮样式:主操作(每屏至多一个)/ 普通 / 危险
    static final int PRIMARY = 0, NORMAL = 1, DANGER = 2;

    static final int EXCHANGE_DIAMONDS = 20;
    static final int EXCHANGE_COINS = 10000;

    private static final int CONTENT_MAX_DP = 520;     // 平板上内容不拉满全屏

    private UiUtil() {
    }

    public static int dp(Context c, float v) {
        return (int) (c.getResources().getDisplayMetrics().density * v + 0.5f);
    }

    /** 全屏沉浸 + 刘海屏内容延伸。 */
    public static void applyImmersive(Activity a) {
        applyImmersive(a.getWindow());
    }

    private static void applyImmersive(Window w) {
        w.getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            w.setAttributes(lp);
        }
    }

    /** 顶部留白:至少 minDp,有刘海/挖孔时让开它。 */
    static void padForCutout(View v, int minDp) {
        final int min = dp(v.getContext(), minDp);
        v.setPaddingRelative(v.getPaddingStart(), min, v.getPaddingEnd(), v.getPaddingBottom());
        if (Build.VERSION.SDK_INT < 28) return;
        v.setOnApplyWindowInsetsListener((view, insets) -> {
            int safe = insets.getDisplayCutout() == null ? 0 : insets.getDisplayCutout().getSafeInsetTop();
            view.setPaddingRelative(view.getPaddingStart(), Math.max(min, safe + dp(view.getContext(), 8)),
                    view.getPaddingEnd(), view.getPaddingBottom());
            return insets;
        });
        v.requestApplyInsets();
    }

    /** 内容两侧的留白;宽屏上居中显示。 */
    static int sidePad(Context c) {
        int w = c.getResources().getDisplayMetrics().widthPixels;
        return Math.max(dp(c, 20), (w - dp(c, CONTENT_MAX_DP)) / 2);
    }

    /** 设置字号,文字超过 maxWidth 时按比例缩小;返回最终宽度。 */
    public static float fitText(Paint p, String text, float size, float maxWidth) {
        p.setTextSize(size);
        float w = p.measureText(text);
        if (w <= maxWidth) return w;
        p.setTextSize(size * maxWidth / w);
        return maxWidth;
    }

    // ================= 文字与布局 =================

    /** 普通文本标签(居中)。 */
    static TextView makeText(Context c, String text, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    /** 靠行首对齐的文本。 */
    static TextView startText(Context c, String text, float sp, int color, boolean bold) {
        TextView t = makeText(c, text, sp, color, bold);
        t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        return t;
    }

    /** 单行文字,放不下时缩小而不是换行或截断。 */
    static final class FitText extends TextView {
        private final float fullPx;

        FitText(Context c, String text, float size, int unit, int color, Typeface face) {
            super(c);
            fullPx = TypedValue.applyDimension(unit, size, getResources().getDisplayMetrics());
            setTextSize(TypedValue.COMPLEX_UNIT_PX, fullPx);
            setTextColor(color);
            setTypeface(face);
            setGravity(Gravity.CENTER);
            setSingleLine(true);
            setText(text);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            float room = View.MeasureSpec.getSize(widthSpec) - getCompoundPaddingLeft() - getCompoundPaddingRight();
            float px = fullPx;
            if (View.MeasureSpec.getMode(widthSpec) != View.MeasureSpec.UNSPECIFIED && room > 0) {
                TextPaint p = new TextPaint(getPaint());
                for (int i = 0; i < 4; i++) {        // 字宽不是严格按字号缩放的,缩完再量一次
                    p.setTextSize(px);
                    float w = Layout.getDesiredWidth(getText(), p);
                    if (w <= room - 1) break;
                    px *= (room - 1) / w;
                }
            }
            if (Math.abs(getTextSize() - px) > .01f) setTextSize(TypedValue.COMPLEX_UNIT_PX, px);
            super.onMeasure(widthSpec, heightSpec);
        }

        @Override
        protected void onTextChanged(CharSequence text, int start, int before, int after) {
            super.onTextChanged(text, start, before, after);
            requestLayout();      // 换了文字要重新计算字号
        }

        @Override
        public CharSequence getAccessibilityClassName() {
            return isClickable() ? android.widget.Button.class.getName() : super.getAccessibilityClassName();
        }
    }

    static LinearLayout.LayoutParams rowLp(Context c, int topDp) {
        return lp(c, LinearLayout.LayoutParams.MATCH_PARENT, 0, topDp);
    }

    static LinearLayout.LayoutParams wrapLp(Context c, int startDp) {
        LinearLayout.LayoutParams p = lp(c, LinearLayout.LayoutParams.WRAP_CONTENT, 0, 0);
        p.setMarginStart(dp(c, startDp));
        return p;
    }

    /** 横排中占满剩余宽度。 */
    static LinearLayout.LayoutParams fillLp(Context c, int startDp) {
        LinearLayout.LayoutParams p = lp(c, 0, 1, 0);
        p.setMarginStart(dp(c, startDp));
        return p;
    }

    private static LinearLayout.LayoutParams lp(Context c, int width, float weight, int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                width, LinearLayout.LayoutParams.WRAP_CONTENT, weight);
        p.topMargin = dp(c, topDp);
        return p;
    }

    static LinearLayout box(Context c, int orientation) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(orientation);
        if (orientation == LinearLayout.HORIZONTAL) l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /** 带内边距的切角面板。 */
    static LinearLayout panel(Context c, int orientation) {
        LinearLayout l = box(c, orientation);
        int p = dp(c, 14);
        l.setPadding(p, p, p, p);
        l.setBackground(new CutDrawable(c, Art.PANEL, Art.LINE, 10));
        return l;
    }

    // ================= 按钮 =================

    /** 切角背景,按下时变亮。 */
    static Drawable pressable(Context c, int fill, int pressed, int stroke, int cutDp) {
        StateListDrawable sd = new StateListDrawable();
        sd.addState(new int[]{android.R.attr.state_pressed}, new CutDrawable(c, pressed, stroke, cutDp));
        sd.addState(new int[]{android.R.attr.state_focused}, new CutDrawable(c, pressed, Art.INK, cutDp));
        sd.addState(new int[]{}, new CutDrawable(c, fill, stroke, cutDp));
        return sd;
    }

    static Drawable buttonBackground(Context c, int kind) {
        if (kind == PRIMARY) return pressable(c, Art.YELLOW, 0xFFFFDC7A, 0, 14);
        return pressable(c, Art.PANEL, Art.RAISED, kind == DANGER ? Art.RED : Art.INK, 11);
    }

    static TextView makeButton(Context c, String text, int kind) {
        TextView b = new FitText(c, text, kind == PRIMARY ? 21 : 17, TypedValue.COMPLEX_UNIT_SP,
                kind == PRIMARY ? Art.ON_YELLOW : kind == DANGER ? Art.RED : Art.INK, Typeface.DEFAULT_BOLD);
        b.setBackground(buttonBackground(c, kind));
        b.setPadding(dp(c, 18), dp(c, 8), dp(c, 18), dp(c, 8));
        b.setMinHeight(dp(c, kind == PRIMARY ? 60 : 50));
        return b;
    }

    /** 点击时带按键音;安卓自带的“嗒”声关掉,否则一次点击响两声,关了音效也还会响。 */
    static void onClick(final View v, final Runnable action) {
        v.setSoundEffectsEnabled(false);
        v.setOnClickListener(x -> {
            SoundManager.get(v.getContext()).play(SoundManager.CLICK);
            action.run();
        });
    }

    /** 方形图标按钮;label 供读屏使用。 */
    static ImageView iconButton(Context c, int kind, int color, String label, boolean framed) {
        ImageView v = new ImageView(c);
        v.setImageDrawable(new IconDrawable(c, kind, color, 12));
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setContentDescription(label);
        v.setBackground(framed ? pressable(c, Art.PANEL, Art.RAISED, Art.LINE, 7)
                : pressable(c, 0, Art.RAISED, 0, 7));
        v.setMinimumWidth(dp(c, 48));
        v.setMinimumHeight(dp(c, 48));
        return v;
    }

    /** 给文字前面加图标。 */
    static void startIcon(TextView t, int kind, int color, float radiusDp, int gapDp) {
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(
                new IconDrawable(t.getContext(), kind, color, radiusDp), null, null, null);
        t.setCompoundDrawablePadding(dp(t.getContext(), gapDp));
    }

    /** 图标紧跟在文字前面(居中的按钮用),大小随字号。 */
    static CharSequence iconText(final int kind, final int color, String text) {
        SpannableString s = new SpannableString("\uFFFC" + text);
        s.setSpan(new ReplacementSpan() {
            @Override
            public int getSize(Paint p, CharSequence t, int start, int end, Paint.FontMetricsInt fm) {
                return Math.round(p.getTextSize() * 1.3f);
            }

            @Override
            public void draw(Canvas c, CharSequence t, int start, int end, float x, int top, int y, int bottom, Paint p) {
                float size = p.getTextSize();
                art().icon(c, kind, x + size * .65f, y - size * .36f, size * .44f, color);
            }
        }, 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }

    /** 多选一的分段按钮。放不下时改为竖排。 */
    static LinearLayout segmented(Context c, String[] names, int selected, final Pick onPick) {
        Paint p = new Paint();
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 16, c.getResources().getDisplayMetrics()));
        float room = (float) (c.getResources().getDisplayMetrics().widthPixels - 2 * sidePad(c) - dp(c, 28))
                / names.length - dp(c, 28);
        boolean column = false;
        for (String n : names) column |= p.measureText(n) > room;

        final LinearLayout row = box(c, column ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        for (int i = 0; i < names.length; i++) {
            TextView t = makeText(c, names[i], 16, Art.INK, true);
            t.setPadding(dp(c, 8), dp(c, 6), dp(c, 8), dp(c, 6));
            t.setMinHeight(dp(c, 48));
            final int index = i;
            onClick(t, () -> {
                select(row, index);
                onPick.pick(index);
            });
            row.addView(t, column ? rowLp(c, i == 0 ? 0 : 6) : fillLp(c, i == 0 ? 0 : 6));
        }
        select(row, selected);
        return row;
    }

    private static void select(LinearLayout row, int index) {
        for (int i = 0; i < row.getChildCount(); i++) {
            TextView t = (TextView) row.getChildAt(i);
            boolean on = i == index;
            t.setTextColor(on ? Art.BG : Art.SUB);
            t.setBackground(on ? new CutDrawable(t.getContext(), Art.INK, 0, 9)
                    : pressable(t.getContext(), Art.PANEL, Art.RAISED, Art.LINE, 9));
            t.setSelected(on);
        }
    }

    interface Pick {
        void pick(int index);
    }

    /** 强化项:图标 + 名称 + 说明 + 等级 + 右侧价格按钮。missing 大于 0 表示还差多少钱;price 小于 0 表示已满级。 */
    static View upgradeRow(Context c, int icon, String name, String desc, View level,
                           long price, long missing, boolean diamond, Runnable onBuy) {
        LinearLayout row = panel(c, LinearLayout.HORIZONTAL);
        ImageView pic = new ImageView(c);
        pic.setImageDrawable(new IconDrawable(c, icon, Art.YELLOW, 14));
        row.addView(pic);
        LinearLayout info = box(c, LinearLayout.VERTICAL);
        info.addView(startText(c, name, 17, Art.INK, true), rowLp(c, 0));
        info.addView(startText(c, desc, 13, Art.SUB, false), rowLp(c, 1));
        info.addView(level, rowLp(c, 7));
        row.addView(info, fillLp(c, 12));

        TextView buy;
        if (price < 0) {
            buy = makeText(c, Lang.text(c, R.string.level_max), 14, Art.GREEN, true);
        } else if (missing > 0) {
            buy = makeText(c, Lang.text(c, diamond ? R.string.need_diamonds : R.string.need_coins,
                    Lang.number(missing)), 13, Art.RED, true);
            buy.setBackground(new CutDrawable(c, Art.BG, 0, 8));
        } else {
            buy = makeText(c, "", 17, Art.INK, true);
            buy.setText(iconText(diamond ? Art.I_DIAMOND : Art.I_COIN, diamond ? Art.DIAMOND : Art.COIN, Lang.number(price)));
            buy.setTypeface(Art.NUM);
            buy.setBackground(pressable(c, Art.RAISED, Art.LINE, diamond ? Art.DIAMOND : Art.COIN, 8));
            buy.setContentDescription(name + ", " + Lang.number(price));
            buy.setOnClickListener(v -> onBuy.run());      // 买成时自己会响
            buy.setSoundEffectsEnabled(false);
        }
        buy.setPadding(dp(c, 12), dp(c, 6), dp(c, 12), dp(c, 6));
        buy.setMinHeight(dp(c, 48));
        buy.setMinWidth(dp(c, 82));
        buy.setMaxWidth(dp(c, 118));
        row.addView(buy, wrapLp(c, 10));
        return row;
    }

    /** 等级格:已升的亮,未升的暗。 */
    static View levelPips(Context c, int level, int max) {
        LinearLayout row = box(c, LinearLayout.HORIZONTAL);
        for (int i = 0; i < max; i++) {
            View v = new View(c);
            v.setBackground(new CutDrawable(c, i < level ? Art.GREEN : 0xFF33424E, 0, 3));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(c, 24), dp(c, 8));
            p.setMarginEnd(dp(c, 5));
            row.addView(v, p);
        }
        row.setContentDescription(Lang.text(c, R.string.level_label) + " " + level + "/" + max);
        return row;
    }

    // ================= 钱包与兑换 =================

    /** 金币 + 钻石 + 兑换按钮。 */
    static final class Wallet extends LinearLayout {
        private final TextView coins, diamonds;

        Wallet(final Activity a, final Runnable onChanged) {
            super(a);
            setGravity(Gravity.CENTER_VERTICAL);
            coins = money(a, Art.I_COIN, Art.COIN);
            diamonds = money(a, Art.I_DIAMOND, Art.DIAMOND);
            addView(coins);
            addView(diamonds, wrapLp(a, 14));
            View plus = iconButton(a, Art.I_PLUS, Art.YELLOW, Lang.text(a, R.string.exchange_title), true);
            UiUtil.onClick(plus, () -> exchangeDialog(a, () -> {
                refresh();
                if (onChanged != null) onChanged.run();
            }));
            addView(plus, wrapLp(a, 10));
            refresh();
        }

        private static TextView money(Context c, int icon, int color) {
            TextView t = new TextView(c);
            t.setTextSize(17);
            t.setTypeface(Art.NUM);
            t.setTextColor(Art.INK);
            t.setSingleLine(true);
            startIcon(t, icon, color, 7.5f, 5);
            return t;
        }

        void refresh() {
            coins.setText(Lang.number(Prefs.getCoins(getContext())));
            diamonds.setText(Lang.number(Prefs.getDiamonds(getContext())));
        }
    }

    /** 钻石兑换金币,先确认再扣。 */
    static void exchangeDialog(final Activity a, final Runnable onChanged) {
        long missing = EXCHANGE_DIAMONDS - Prefs.getDiamonds(a);
        if (missing > 0) {
            dialog(a, Lang.text(a, R.string.exchange_title),
                    Lang.text(a, R.string.exchange_message, EXCHANGE_DIAMONDS, Lang.number(EXCHANGE_COINS))
                            + "\n" + Lang.text(a, R.string.need_diamonds, Lang.number(missing)),
                    null, NORMAL, null);
            return;
        }
        dialog(a, Lang.text(a, R.string.exchange_title),
                Lang.text(a, R.string.exchange_message, EXCHANGE_DIAMONDS, Lang.number(EXCHANGE_COINS)),
                Lang.text(a, R.string.exchange_ok), PRIMARY, () -> {
                    if (Prefs.getDiamonds(a) < EXCHANGE_DIAMONDS) return;
                    Prefs.addDiamonds(a, -EXCHANGE_DIAMONDS);
                    Prefs.addCoins(a, EXCHANGE_COINS);
                    SoundManager.get(a).play(SoundManager.POWERUP);
                    if (onChanged != null) onChanged.run();
                });
    }

    // ================= 对话框 =================

    /** 确认框;okText 为 null 时只有关闭按钮。 */
    static Dialog dialog(Activity a, String title, String message, String okText, int okKind, final Runnable onOk) {
        final Dialog d = new Dialog(a);
        LinearLayout col = dialogBody(a, title);
        TextView msg = startText(a, message, 16, Art.SUB, false);
        msg.setLineSpacing(dp(a, 3), 1f);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(msg);
        col.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        if (okText != null) {
            TextView ok = makeButton(a, okText, okKind);
            onClick(ok, () -> {
                d.dismiss();
                onOk.run();
            });
            col.addView(ok, rowLp(a, 18));
        }
        TextView close = makeButton(a, Lang.text(a, okText == null ? R.string.ok : R.string.cancel), NORMAL);
        onClick(close, d::dismiss);
        col.addView(close, rowLp(a, okText == null ? 18 : 10));
        show(d, col);
        return d;
    }

    /** 单选列表。 */
    static Dialog choices(Activity a, String title, String[] items, int checked, final Pick onPick) {
        final Dialog d = new Dialog(a);
        LinearLayout col = dialogBody(a, title);
        final ScrollView scroll = new ScrollView(a);
        LinearLayout list = box(a, LinearLayout.VERTICAL);
        scroll.addView(list);
        for (int i = 0; i < items.length; i++) {
            final TextView t = startText(a, items[i], 17, i == checked ? Art.YELLOW : Art.INK, i == checked);
            t.setMinHeight(dp(a, 48));
            t.setPadding(dp(a, 10), 0, dp(a, 10), 0);
            t.setBackground(pressable(a, 0, Art.RAISED, 0, 7));
            if (i == checked) {
                t.setCompoundDrawablesRelativeWithIntrinsicBounds(
                        null, null, new IconDrawable(a, Art.I_CHECK, Art.YELLOW, 8), null);
                scroll.post(() -> scroll.scrollTo(0, t.getTop() - dp(a, 96)));
            }
            final int index = i;
            onClick(t, () -> {
                d.dismiss();
                onPick.pick(index);
            });
            list.addView(t, rowLp(a, 0));
        }
        col.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        TextView close = makeButton(a, Lang.text(a, R.string.cancel), NORMAL);
        onClick(close, d::dismiss);
        col.addView(close, rowLp(a, 14));
        show(d, col);
        return d;
    }

    private static LinearLayout dialogBody(Context c, String title) {
        LinearLayout col = box(c, LinearLayout.VERTICAL);
        int p = dp(c, 22);
        col.setPadding(p, p, p, p);
        col.setBackground(new CutDrawable(c, Art.DECK, Art.LINE, 16));
        TextView head = startText(c, title, 21, Art.INK, true);
        head.setPadding(0, 0, 0, dp(c, 10));
        col.addView(head, rowLp(c, 0));
        return col;
    }

    private static void show(Dialog d, View body) {
        Context c = body.getContext();
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout frame = new FrameLayout(c);
        int side = Math.max(dp(c, 24), (c.getResources().getDisplayMetrics().widthPixels - dp(c, 440)) / 2);
        frame.setPadding(side, dp(c, 40), side, dp(c, 40));
        frame.addView(body, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        onClick(frame, d::dismiss);   // 点空白处关闭
        body.setClickable(true);
        d.setContentView(frame);
        Window w = d.getWindow();
        w.setBackgroundDrawable(new ColorDrawable(0));
        w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        w.setDimAmount(0.7f);
        w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        w.getDecorView().setLayoutDirection(Lang.isRtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        if (Lang.isRtl()) w.getDecorView().setTextDirection(View.TEXT_DIRECTION_RTL);
        applyImmersive(w);
        d.show();
    }

    // ================= 图形 =================

    private static final Art ART = new Art();     // 仅界面线程使用

    static Art art() {
        ART.rtl = Lang.isRtl();
        return ART;
    }

    /** 展示用编队:战机居中,按僚机位在周围摆上僚机。size 为战机半高。 */
    static void formation(Canvas c, Art art, int ship, int wing, float cx, float cy, float size, float time) {
        float s = size * Math.min(1.15f, Ships.SCALE[ship]);
        float r = size * .36f, gap = size * (Ships.SCALE[ship] > 1.2f ? 1.5f : 1.24f);
        float flick = .5f + .5f * (float) Math.sin(time * 16);
        for (int i = 0; i < Ships.SLOTS[ship]; i++) {
            int side = i % 2 == 0 ? -1 : 1;
            float x = cx + side * (i < 2 ? gap : size * .72f), y = cy + size * (i < 2 ? .55f : -.72f);
            art.wingFlame(c, wing, x, y, r, 1 - flick);
            art.wing(c, wing, x, y, r);
        }
        art.flame(c, ship, cx, cy, s, flick);
        art.ship(c, ship, cx, cy, s, false);
    }

    /** 切角底板。 */
    static final class CutDrawable extends Plain {
        private final int fill, stroke;
        private final float cut, line;
        private final RectF r = new RectF();

        CutDrawable(Context c, int fill, int stroke, float cutDp) {
            this.fill = fill;
            this.stroke = stroke;
            cut = dp(c, cutDp);
            line = Math.max(1, dp(c, 1.3f));
        }

        @Override
        public void draw(Canvas c) {
            r.set(getBounds());
            if (stroke != 0) r.inset(line / 2, line / 2);
            if (fill != 0 || stroke != 0) art().panel(c, r, fill, stroke, cut, line);
        }
    }

    static final class IconDrawable extends Plain {
        private final int kind, color, size;
        private final float radius;

        IconDrawable(Context c, int kind, int color, float radiusDp) {
            this.kind = kind;
            this.color = color;
            radius = c.getResources().getDisplayMetrics().density * radiusDp;
            size = (int) Math.ceil(radius * 2.2f);
        }

        @Override
        public void draw(Canvas c) {
            art().icon(c, kind, getBounds().exactCenterX(), getBounds().exactCenterY(), radius, color);
        }

        @Override
        public int getIntrinsicWidth() {
            return size;
        }

        @Override
        public int getIntrinsicHeight() {
            return size;
        }
    }

    /** 页面背景:深色底 + 稀疏星点。 */
    static final class StarsDrawable extends Plain {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;

        StarsDrawable(Context c) {
            density = c.getResources().getDisplayMetrics().density;
        }

        @Override
        public void draw(Canvas c) {
            c.drawColor(Art.BG);
            Random r = new Random(9);
            for (int i = 0; i < 45; i++) {
                float x = getBounds().width() * r.nextFloat(), y = getBounds().height() * r.nextFloat();
                p.setColor((int) (40 + r.nextFloat() * 110) << 24 | 0xBED7FF);
                c.drawCircle(x, y, (.3f + r.nextFloat()) * density, p);
            }
        }
    }

    abstract static class Plain extends Drawable {
        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter f) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** 数值条:base 为当前装备的数值,value 为正在看的;多出的部分用绿色,少的部分用红色。 */
    static final class CompareBar extends View {
        private float value, base;
        private final Path path = new Path();
        private final RectF r = new RectF();

        CompareBar(Context c) {
            super(c);
        }

        void set(float value, float base) {
            this.value = value;
            this.base = base;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), k = h * .4f;
            Art a = art();
            r.set(0, 0, w, h);
            Art.cut(path, r, k);
            c.save();
            c.clipPath(path);
            a.p.setShader(null);
            a.p.setStyle(Paint.Style.FILL);
            segment(c, a, 0, 1, 0xFF26343F);
            segment(c, a, 0, Math.min(value, base), Art.INK);
            segment(c, a, Math.min(value, base), Math.max(value, base), value > base ? Art.GREEN : 0xFF8A4640);
            c.restore();
        }

        private void segment(Canvas c, Art a, float from, float to, int color) {
            float w = getWidth();
            a.p.setColor(color);
            if (Lang.isRtl()) c.drawRect(w * (1 - to), 0, w * (1 - from), getHeight(), a.p);
            else c.drawRect(w * from, 0, w * to, getHeight(), a.p);
        }
    }
}
