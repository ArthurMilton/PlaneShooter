package com.planeshooter.game;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;

/** 程序化 UI 的小工具:按钮样式、沉浸式全屏等。 */
public final class UiUtil {

    public static final int C_BG = 0xFF06080F;          // 深空背景
    public static final int C_PRIMARY = 0xFF2196F3;     // 蓝
    public static final int C_ACCENT = 0xFF00E676;      // 绿(继续游戏)
    public static final int C_WARN = 0xFFFF5252;        // 红
    public static final int C_GOLD = 0xFFFFC107;        // 金

    private UiUtil() {
    }

    public static int dp(Context c, float v) {
        return (int) (c.getResources().getDisplayMetrics().density * v + 0.5f);
    }

    /** 全屏沉浸 + 刘海屏内容延伸。 */
    public static void applyImmersive(Activity a) {
        View decor = a.getWindow().getDecorView();
        decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams lp = a.getWindow().getAttributes();
            lp.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            a.getWindow().setAttributes(lp);
        }
    }

    private static GradientDrawable roundRect(Context c, int fill, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, 12));
        g.setStroke(dp(c, 2), stroke);
        return g;
    }

    /** 生成菜单按钮:圆角描边,按下高亮。 */
    public static Button makeButton(Context c, String text, int color) {
        Button b = new Button(c);
        b.setText(text);
        b.setTextSize(18);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        b.setPadding(dp(c, 24), dp(c, 12), dp(c, 24), dp(c, 12));

        int fill = (color & 0x00FFFFFF) | 0x33000000;        // 半透明填充
        int fillPressed = (color & 0x00FFFFFF) | 0x88000000; // 按下更实

        StateListDrawable sd = new StateListDrawable();
        sd.addState(new int[]{android.R.attr.state_pressed}, roundRect(c, fillPressed, color));
        sd.addState(new int[]{}, roundRect(c, fill, color));
        b.setBackground(sd);
        return b;
    }

    /** 普通文本标签。 */
    public static TextView makeText(Context c, String text, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        return t;
    }
}
