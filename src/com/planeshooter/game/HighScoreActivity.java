package com.planeshooter.game;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** 最高分排行榜(前十)。 */
public class HighScoreActivity extends LocalizedActivity {

    private static final int[] MEDALS = {Art.YELLOW, 0xFFC9D3DB, 0xFFD69A63};   // 金 / 银 / 铜

    private LinearLayout list;
    private TextView clear;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout col = page(t(R.string.scores_title), false, null);
        list = UiUtil.box(this, LinearLayout.VERTICAL);
        col.addView(list, UiUtil.rowLp(this, 0));
        clear = UiUtil.makeButton(this, t(R.string.scores_clear), UiUtil.DANGER);
        UiUtil.onClick(clear, () -> UiUtil.dialog(this, t(R.string.scores_clear), t(R.string.scores_clear_message),
                t(R.string.scores_clear_ok), UiUtil.DANGER, () -> {
                    Prefs.clearScores(this);
                    refresh();
                }));
        col.addView(clear, UiUtil.rowLp(this, 24));
        refresh();
    }

    @Override
    void refresh() {
        super.refresh();
        list.removeAllViews();
        List<Prefs.ScoreEntry> scores = Prefs.getScores(this);
        clear.setVisibility(scores.isEmpty() ? View.GONE : View.VISIBLE);
        if (scores.isEmpty()) {
            TextView empty = UiUtil.makeText(this, t(R.string.scores_empty), 16, Art.SUB, false);
            empty.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    null, new UiUtil.IconDrawable(this, Art.I_RANK, Art.LINE, 34), null, null);
            empty.setCompoundDrawablePadding(UiUtil.dp(this, 18));
            list.addView(empty, UiUtil.rowLp(this, 90));
            return;
        }
        for (int i = 0; i < scores.size(); i++) list.addView(row(i, scores.get(i)), UiUtil.rowLp(this, i == 0 ? 0 : 8));
    }

    private View row(int i, Prefs.ScoreEntry e) {
        LinearLayout row = UiUtil.box(this, LinearLayout.HORIZONTAL);
        int color = i < MEDALS.length ? MEDALS[i] : Art.MUTED;
        row.setBackground(new UiUtil.CutDrawable(this, Art.PANEL, i == 0 ? Art.YELLOW : Art.LINE, 9));
        int v = UiUtil.dp(this, i == 0 ? 14 : 9);
        row.setPadding(UiUtil.dp(this, 14), v, UiUtil.dp(this, 14), v);

        TextView rank = UiUtil.makeText(this, String.valueOf(i + 1), 22, color, true);
        rank.setTypeface(Art.NUM);
        rank.setMinWidth(UiUtil.dp(this, 32));
        row.addView(rank);

        LinearLayout mid = UiUtil.box(this, LinearLayout.VERTICAL);
        TextView score = UiUtil.startText(this, Lang.number(e.score), i == 0 ? 27 : 20, Art.INK, true);
        score.setTypeface(Art.NUM);
        mid.addView(score, UiUtil.rowLp(this, 0));
        mid.addView(UiUtil.startText(this, e.formatTime(), 12, Art.SUB, false), UiUtil.rowLp(this, 0));
        row.addView(mid, UiUtil.fillLp(this, 12));

        row.addView(UiUtil.makeText(this, t(R.string.hud_wave, e.wave), 15, i == 0 ? Art.YELLOW : Art.SUB, true),
                UiUtil.wrapLp(this, 8));
        return row;
    }
}
