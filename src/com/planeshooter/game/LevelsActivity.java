package com.planeshooter.game;

import android.content.Intent;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 闯关:选关,看指挥官简报和三星目标,然后出战。剧情都放在这一页,不打断战斗。 */
public class LevelsActivity extends LocalizedActivity {

    private static final int COLS = 3, NO_STAR = 0xFF3A4C5A;

    private int view;                   // 正在看的关卡
    private LinearLayout head, grid, detail;
    private FrameLayout action;
    private View more;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 从主菜单进来时,直接停在下一个要打的关卡
        int next = Levels.next(this);
        if (savedInstanceState == null && next >= 0) Prefs.setLevelView(this, next);

        LinearLayout foot = UiUtil.box(this, LinearLayout.HORIZONTAL);
        View hangar = UiUtil.iconButton(this, Art.I_HANGAR, Art.INK, t(R.string.menu_hangar), true);
        UiUtil.onClick(hangar, () -> startActivity(new Intent(this, HangarActivity.class)));
        foot.addView(hangar, new LinearLayout.LayoutParams(UiUtil.dp(this, 60), UiUtil.dp(this, 60)));
        action = new FrameLayout(this);
        foot.addView(action, UiUtil.fillLp(this, 10));

        LinearLayout col = page(t(R.string.menu_levels), false, foot);
        head = UiUtil.box(this, LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        col.addView(head, UiUtil.rowLp(this, 0));
        grid = UiUtil.box(this, LinearLayout.VERTICAL);
        col.addView(grid, UiUtil.rowLp(this, 4));
        detail = UiUtil.box(this, LinearLayout.VERTICAL);
        col.addView(detail, UiUtil.rowLp(this, 14));
        more = UiUtil.makeText(this, t(R.string.chapter_more), 13, Art.MUTED, false);
        col.addView(more, UiUtil.rowLp(this, 14));
    }

    /** 每次回到本页都刷新:刚打完一关时星星和开放的关卡会变。 */
    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    void refresh() {
        super.refresh();
        view = Math.max(0, Math.min(Prefs.getLevelView(this), Levels.ALL.length - 1));
        Levels.Level level = Levels.ALL[view];
        buildHead(level.chapter());
        buildGrid(level.chapter());
        buildDetail(level);
        buildAction(level);
        more.setVisibility(level.chapter() == Levels.CHAPTER_NAMES.length - 1 ? View.VISIBLE : View.GONE);
    }

    private void buildHead(int chapter) {
        head.removeAllViews();
        LinearLayout mid = UiUtil.box(this, LinearLayout.VERTICAL);
        mid.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView title = new UiUtil.FitText(this, chapterTitle(chapter), 19, TypedValue.COMPLEX_UNIT_SP, Art.INK, Art.BOLD);
        title.setGravity(Gravity.CENTER);
        mid.addView(title, UiUtil.rowLp(this, 0));
        TextView stars = UiUtil.makeText(this, Levels.starCount(this, chapter) + "/" + Levels.PER_CHAPTER * 3, 16, Art.YELLOW, true);
        stars.setTypeface(Art.NUM);
        UiUtil.startIcon(stars, Art.I_STAR, Art.YELLOW, 8, 5);
        mid.addView(stars, UiUtil.wrapLp(this, 0));

        head.addView(arrow(Art.I_BACK, chapter - 1), new LinearLayout.LayoutParams(UiUtil.dp(this, 48), UiUtil.dp(this, 48)));
        head.addView(mid, UiUtil.fillLp(this, 4));
        LinearLayout.LayoutParams end = new LinearLayout.LayoutParams(UiUtil.dp(this, 48), UiUtil.dp(this, 48));
        end.setMarginStart(UiUtil.dp(this, 4));
        head.addView(arrow(Art.I_NEXT, chapter + 1), end);
    }

    private String chapterTitle(int chapter) {
        return t(R.string.chapter_title, chapter + 1, t(Levels.CHAPTER_NAMES[chapter]));
    }

    /** 翻到上一章 / 下一章;到头时留空位,标题不会左右跳。 */
    private View arrow(int icon, int chapter) {
        if (chapter < 0 || chapter >= Levels.CHAPTER_NAMES.length) return new View(this);
        View v = UiUtil.iconButton(this, icon, Art.INK, chapterTitle(chapter), true);
        UiUtil.onClick(v, () -> {
            Prefs.setLevelView(this, Levels.firstOf(this, chapter));
            refresh();
        });
        return v;
    }

    private void buildGrid(int chapter) {
        grid.removeAllViews();
        LinearLayout row = null;
        for (int i = 0; i < Levels.PER_CHAPTER; i++) {
            if (i % COLS == 0) {
                row = UiUtil.box(this, LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                grid.addView(row, UiUtil.rowLp(this, 10));
            } else {
                View route = new View(this);          // 关卡之间的航线
                route.setBackgroundColor(Levels.open(this, chapter * Levels.PER_CHAPTER + i) ? Art.INK : Art.LINE);
                row.addView(route, new LinearLayout.LayoutParams(UiUtil.dp(this, 12), UiUtil.dp(this, 2)));
            }
            row.addView(tile(Levels.ALL[chapter * Levels.PER_CHAPTER + i]), UiUtil.fillLp(this, 0));
        }
    }

    private View tile(final Levels.Level level) {
        boolean open = Levels.open(this, level.index), viewing = level.index == view, boss = level.goal == Levels.BOSS;
        LinearLayout cell = UiUtil.box(this, LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(UiUtil.dp(this, 4), UiUtil.dp(this, 9), UiUtil.dp(this, 4), UiUtil.dp(this, 10));
        cell.setBackground(UiUtil.pressable(this, viewing ? Art.RAISED : open ? Art.PANEL : Art.DIM, Art.RAISED,
                viewing ? Art.INK : boss ? 0x80FF6B5E : Art.LINE, 9));
        TextView code = UiUtil.makeText(this, level.code(), 25, open ? Art.INK : Art.MUTED, true);
        code.setTypeface(Art.NUM);
        code.setIncludeFontPadding(false);
        code.setTextDirection(View.TEXT_DIRECTION_LTR);
        cell.addView(code, UiUtil.rowLp(this, 0));
        cell.addView(open ? stars(Prefs.getLevelStars(this, level.index)) : icon(Art.I_LOCK, Art.MUTED, 7),
                UiUtil.rowLp(this, 6));
        cell.setContentDescription(level.code() + ", " + level.name(this) + ", "
                + (open ? "★ " + Integer.bitCount(Prefs.getLevelStars(this, level.index)) + "/3" : lockedText(level)));
        UiUtil.onClick(cell, () -> {
            Prefs.setLevelView(this, level.index);
            refresh();
        });
        return cell;
    }

    private View stars(int got) {
        LinearLayout row = UiUtil.box(this, LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        for (int i = 0; i < 3; i++) row.addView(icon(Art.I_STAR, (got & 1 << i) != 0 ? Art.YELLOW : NO_STAR, 7));
        return row;
    }

    private ImageView icon(int kind, int color, float radius) {
        ImageView v = new ImageView(this);
        v.setImageDrawable(new UiUtil.IconDrawable(this, kind, color, radius));
        return v;
    }

    private void buildDetail(Levels.Level level) {
        detail.removeAllViews();
        TextView name = new UiUtil.FitText(this, level.name(this), 27, TypedValue.COMPLEX_UNIT_SP, Art.INK, Art.HEAD);
        name.setGravity(Gravity.START);
        detail.addView(name, UiUtil.rowLp(this, 0));
        detail.addView(UiUtil.startText(this, level.goalText(this), 16, Art.COIN, true), UiUtil.rowLp(this, 2));

        LinearLayout story = UiUtil.panel(this, LinearLayout.VERTICAL);
        story.addView(UiUtil.startText(this, t(R.string.level_brief), 13, Art.SUB, true), UiUtil.rowLp(this, 0));
        TextView brief = UiUtil.startText(this, level.brief(this), 16, Art.INK, false);
        brief.setLineSpacing(UiUtil.dp(this, 3), 1f);
        story.addView(brief, UiUtil.rowLp(this, 3));
        TextView tip = UiUtil.startText(this, t(level.tip), 14, Art.DIAMOND, false);
        UiUtil.startIcon(tip, Art.I_HELP, Art.DIAMOND, 9, 7);
        story.addView(tip, UiUtil.rowLp(this, 8));
        detail.addView(story, UiUtil.rowLp(this, 10));

        int got = Prefs.getLevelStars(this, level.index);
        for (int i = 0; i < 3; i++) {
            boolean has = (got & 1 << i) != 0;
            LinearLayout row = UiUtil.box(this, LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(icon(Art.I_STAR, has ? Art.YELLOW : NO_STAR, 9));
            row.addView(UiUtil.startText(this, t(Levels.STAR_TEXTS[i]), 15, has ? Art.INK : Art.SUB, false), UiUtil.fillLp(this, 9));
            if (!has) {
                TextView prize = UiUtil.makeText(this, "+" + Levels.STAR_DIAMONDS, 15, Art.DIAMOND, true);
                prize.setTypeface(Art.NUM);
                UiUtil.startIcon(prize, Art.I_DIAMOND, Art.DIAMOND, 7, 4);
                row.addView(prize, UiUtil.wrapLp(this, 10));
            }
            detail.addView(row, UiUtil.rowLp(this, i == 0 ? 12 : 7));
        }
    }

    private void buildAction(final Levels.Level level) {
        action.removeAllViews();
        TextView b;
        if (Levels.open(this, level.index)) {
            b = UiUtil.makeButton(this, "", UiUtil.PRIMARY);
            b.setText(t(R.string.prebattle_fight) + "  \u2066" + level.code() + "\u2069");
            UiUtil.onClick(b, () -> startActivity(new Intent(this, GameActivity.class)
                    .putExtra(GameActivity.EXTRA_LEVEL, level.index)));
        } else {
            b = UiUtil.makeButton(this, lockedText(level), UiUtil.NORMAL);
            b.setBackground(new UiUtil.CutDrawable(this, Art.DIM, Art.LINE, 14));
            b.setTextColor(Art.SUB);
        }
        b.setMinHeight(UiUtil.dp(this, 60));
        action.addView(b, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
    }

    private String lockedText(Levels.Level level) {
        return t(R.string.level_locked, "\u2066" + Levels.ALL[level.index - 1].code() + "\u2069");
    }
}
