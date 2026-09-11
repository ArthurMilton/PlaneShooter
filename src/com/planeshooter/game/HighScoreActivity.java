package com.planeshooter.game;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/** 最高分排行榜(前十)。 */
public class HighScoreActivity extends Activity {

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

        TextView title = UiUtil.makeText(this, "最 高 分", 30, UiUtil.C_GOLD, true);
        col.addView(title, vlp(0));

        listCol = new LinearLayout(this);
        listCol.setOrientation(LinearLayout.VERTICAL);
        col.addView(listCol, vlp(24));

        Button clear = UiUtil.makeButton(this, "清空记录", UiUtil.C_WARN);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                UiUtil.dp(this, 220), LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = UiUtil.dp(this, 32);
        clp.gravity = Gravity.CENTER_HORIZONTAL;
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SoundManager.get(HighScoreActivity.this).play(SoundManager.CLICK);
                confirmClear();
            }
        });
        col.addView(clear, clp);

        Button back = UiUtil.makeButton(this, "返 回", UiUtil.C_PRIMARY);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                UiUtil.dp(this, 220), LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = UiUtil.dp(this, 14);
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SoundManager.get(HighScoreActivity.this).play(SoundManager.CLICK);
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
        listCol.removeAllViews();
        List<Prefs.ScoreEntry> scores = Prefs.getScores(this);
        if (scores.isEmpty()) {
            TextView empty = UiUtil.makeText(this, "暂无记录\n快去开一局,刷出你的成绩!", 16, 0xFF78909C, false);
            empty.setPadding(0, UiUtil.dp(this, 48), 0, UiUtil.dp(this, 48));
            listCol.addView(empty, vlp(0));
            return;
        }

        // 表头
        listCol.addView(makeRow("名次", "分数", "波数", "时间", true, Color.WHITE), vlp(0));

        for (int i = 0; i < scores.size(); i++) {
            Prefs.ScoreEntry e = scores.get(i);
            int color;
            if (i == 0) color = UiUtil.C_GOLD;
            else if (i == 1) color = 0xFFB0BEC5;
            else if (i == 2) color = 0xFFBC8F5F;
            else color = 0xFF90A4AE;
            listCol.addView(makeRow(
                    String.valueOf(i + 1),
                    String.format(Locale.getDefault(), "%,d", e.score),
                    String.valueOf(e.wave),
                    e.formatTime(),
                    false, color), vlp(4));
        }
    }

    private LinearLayout makeRow(String rank, String score, String wave, String time,
                                 boolean header, int color) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(UiUtil.dp(this, 8), UiUtil.dp(this, 8), UiUtil.dp(this, 8), UiUtil.dp(this, 8));
        if (!header) row.setBackgroundColor(0x14FFFFFF);

        row.addView(cell(rank, 1.2f, color, header));
        row.addView(cell(score, 2.4f, color, header));
        row.addView(cell(wave, 1.2f, color, header));
        row.addView(cell(time, 3.2f, color, header));
        return row;
    }

    private TextView cell(String text, float weight, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(color);
        t.setTextSize(14);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, weight);
        t.setLayoutParams(p);
        return t;
    }

    private void confirmClear() {
        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("清空记录")
                .setMessage("确定要清空所有最高分记录吗?该操作不可恢复。")
                .setPositiveButton("清空", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        Prefs.clearScores(HighScoreActivity.this);
                        refresh();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        UiUtil.applyImmersive(this);
    }
}
