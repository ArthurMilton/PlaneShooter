package com.planeshooter.game;

import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** 设置:语言 / 音效 / 震动 / 难度 / 操作灵敏度。 */
public class SettingsActivity extends LocalizedActivity {

    private interface Toggle {
        void set(boolean on);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout col = page(t(R.string.settings_title), false, null);

        // ---- 语言 ----
        // 标题带上英文,误选了看不懂的语言也能找回来
        String langLabel = t(R.string.settings_language);
        LinearLayout lang = section(col, "🌐 " + langLabel + (langLabel.equals("Language") ? "" : " / Language"));
        String langName = Lang.NAMES[Lang.indexOf(Lang.current(this))];
        if (Lang.indexOf(Prefs.getLanguage(this)) < 0) langName = t(R.string.language_system) + " · " + langName;
        TextView btnLang = UiUtil.startText(this, langName, 17, Art.INK, true);
        btnLang.setMinHeight(UiUtil.dp(this, 48));
        btnLang.setBackground(UiUtil.pressable(this, 0, Art.RAISED, 0, 7));
        btnLang.setCompoundDrawablesRelativeWithIntrinsicBounds(
                null, null, new UiUtil.IconDrawable(this, Art.I_NEXT, Art.SUB, 8), null);
        UiUtil.onClick(btnLang, this::chooseLanguage);
        lang.addView(btnLang, UiUtil.rowLp(this, 0));

        // ---- 音效 ----
        LinearLayout feedback = section(col, t(R.string.settings_feedback));
        toggle(feedback, R.string.settings_sound, Prefs.isSoundOn(this), on -> {
            Prefs.setSoundOn(this, on);
        });
        toggle(feedback, R.string.settings_music, Prefs.isMusicOn(this), on -> {
            Prefs.setMusicOn(this, on);
            if (!on) SoundManager.get(this).stopMusic();
        });
        toggle(feedback, R.string.settings_vibrate, Prefs.isVibrateOn(this), on -> {
            Prefs.setVibrateOn(this, on);
            if (on) SoundManager.get(this).vibrate(40);
        });

        // ---- 难度 ----
        section(col, t(R.string.settings_difficulty)).addView(UiUtil.segmented(this,
                new String[]{t(R.string.difficulty_easy), t(R.string.difficulty_normal), t(R.string.difficulty_hard)},
                Prefs.getDifficulty(this), i -> Prefs.setDifficulty(this, i)), UiUtil.rowLp(this, 0));

        // ---- 操作方式 ----
        section(col, t(R.string.settings_control)).addView(UiUtil.segmented(this,
                new String[]{t(R.string.control_relative), t(R.string.control_follow)},
                Prefs.getControlMode(this), i -> Prefs.setControlMode(this, i)), UiUtil.rowLp(this, 0));

        // ---- 灵敏度 ----
        LinearLayout sens = section(col, t(R.string.settings_sensitivity));
        LinearLayout line = UiUtil.box(this, LinearLayout.HORIZONTAL);
        final TextView value = UiUtil.makeText(this, Prefs.getSensitivity(this) + "%", 18, Art.INK, true);
        value.setTypeface(Art.NUM);
        value.setMinWidth(UiUtil.dp(this, 58));
        SeekBar seek = new SeekBar(this);
        seek.setMax(150);                                  // 50% ~ 200%
        seek.setProgress(Prefs.getSensitivity(this) - 50);
        seek.setMinimumHeight(UiUtil.dp(this, 48));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int v = progress + 50;
                Prefs.setSensitivity(SettingsActivity.this, v);
                value.setText(v + "%");
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
        line.addView(seek, UiUtil.fillLp(this, 0));
        line.addView(value);
        sens.addView(line, UiUtil.rowLp(this, 0));
        sens.addView(UiUtil.startText(this, t(R.string.settings_hint), 13, Art.MUTED, false), UiUtil.rowLp(this, 4));
    }

    private LinearLayout section(LinearLayout parent, String title) {
        parent.addView(sectionLabel(title), UiUtil.rowLp(this, parent.getChildCount() == 0 ? 0 : 20));
        LinearLayout box = UiUtil.panel(this, LinearLayout.VERTICAL);
        box.setPadding(box.getPaddingLeft(), UiUtil.dp(this, 9), box.getPaddingRight(), UiUtil.dp(this, 9));
        parent.addView(box, UiUtil.rowLp(this, 7));
        return box;
    }

    private void toggle(LinearLayout parent, int label, boolean on, final Toggle action) {
        Switch sw = new Switch(this);
        sw.setText(t(label));
        sw.setTextSize(17);
        sw.setTextColor(Art.INK);
        sw.setChecked(on);
        sw.setMinHeight(UiUtil.dp(this, 48));
        sw.setSoundEffectsEnabled(false);
        sw.setOnCheckedChangeListener((b, checked) -> {
            action.set(checked);
            SoundManager.get(this).play(SoundManager.CLICK);
        });
        parent.addView(sw, UiUtil.rowLp(this, 0));
    }

    private void chooseLanguage() {
        String[] items = new String[Lang.NAMES.length + 1];
        items[0] = t(R.string.language_system);
        System.arraycopy(Lang.NAMES, 0, items, 1, Lang.NAMES.length);
        int checked = Lang.indexOf(Prefs.getLanguage(this)) + 1;   // 未选过 = 0 = 跟随系统
        UiUtil.choices(this, t(R.string.settings_language), items, checked, which -> {
            Prefs.setLanguage(this, which == 0 ? "" : Lang.TAGS[which - 1]);
            recreate();
        });
    }
}
