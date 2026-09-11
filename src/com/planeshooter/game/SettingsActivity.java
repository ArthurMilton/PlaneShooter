package com.planeshooter.game;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Locale;

/** 设置:音效 / 震动 / 难度 / 操作灵敏度。 */
public class SettingsActivity extends Activity {

    @SuppressWarnings("deprecation")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiUtil.applyImmersive(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(UiUtil.C_BG);
        scroll.setFillViewport(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = UiUtil.dp(this, 28);
        col.setPadding(pad, UiUtil.dp(this, 48), pad, pad);
        scroll.addView(col);

        TextView title = UiUtil.makeText(this, "设 置", 30, Color.WHITE, true);
        col.addView(title, vlp(0));

        // ---- 音效 ----
        col.addView(sectionLabel("声音与反馈"), vlp(28));

        final Switch swSound = makeSwitch("游戏音效", Prefs.isSoundOn(this));
        swSound.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                Prefs.setSoundOn(SettingsActivity.this, checked);
                if (checked) SoundManager.get(SettingsActivity.this).play(SoundManager.CLICK);
            }
        });
        col.addView(swSound, vlp(12));

        final Switch swMusic = makeSwitch("背景音乐", Prefs.isMusicOn(this));
        swMusic.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                Prefs.setMusicOn(SettingsActivity.this, checked);
                if (!checked) SoundManager.get(SettingsActivity.this).stopMusic();
            }
        });
        col.addView(swMusic, vlp(12));

        final Switch swVibrate = makeSwitch("震动反馈", Prefs.isVibrateOn(this));
        swVibrate.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean checked) {
                Prefs.setVibrateOn(SettingsActivity.this, checked);
                if (checked) SoundManager.get(SettingsActivity.this).vibrate(40);
            }
        });
        col.addView(swVibrate, vlp(12));

        // ---- 难度 ----
        col.addView(sectionLabel("难度(新游戏生效)"), vlp(28));

        RadioGroup rg = new RadioGroup(this);
        rg.setOrientation(RadioGroup.HORIZONTAL);
        String[] names = {"简单", "普通", "困难"};
        for (int i = 0; i < 3; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(1000 + i);
            rb.setText(names[i]);
            rb.setTextColor(Color.WHITE);
            rb.setTextSize(16);
            RadioGroup.LayoutParams rlp = new RadioGroup.LayoutParams(
                    RadioGroup.LayoutParams.WRAP_CONTENT, RadioGroup.LayoutParams.WRAP_CONTENT);
            rlp.rightMargin = UiUtil.dp(this, 18);
            rg.addView(rb, rlp);
        }
        rg.check(1000 + Prefs.getDifficulty(this));
        rg.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup g, int id) {
                Prefs.setDifficulty(SettingsActivity.this, id - 1000);
                SoundManager.get(SettingsActivity.this).play(SoundManager.CLICK);
            }
        });
        col.addView(rg, vlp(12));

        // ---- 操作方式 ----
        col.addView(sectionLabel("操作方式(暂停菜单中也可切换)"), vlp(28));

        RadioGroup rgCtrl = new RadioGroup(this);
        rgCtrl.setOrientation(RadioGroup.HORIZONTAL);
        String[] ctrlNames = {"相对拖动", "跟随手指"};
        for (int i = 0; i < 2; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(2000 + i);
            rb.setText(ctrlNames[i]);
            rb.setTextColor(Color.WHITE);
            rb.setTextSize(16);
            RadioGroup.LayoutParams rlp = new RadioGroup.LayoutParams(
                    RadioGroup.LayoutParams.WRAP_CONTENT, RadioGroup.LayoutParams.WRAP_CONTENT);
            rlp.rightMargin = UiUtil.dp(this, 18);
            rgCtrl.addView(rb, rlp);
        }
        rgCtrl.check(2000 + Prefs.getControlMode(this));
        rgCtrl.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup g, int id) {
                Prefs.setControlMode(SettingsActivity.this, id - 2000);
                SoundManager.get(SettingsActivity.this).play(SoundManager.CLICK);
            }
        });
        col.addView(rgCtrl, vlp(12));

        // ---- 灵敏度 ----
        col.addView(sectionLabel("操作灵敏度(仅相对拖动模式)"), vlp(28));

        final TextView sensLabel = UiUtil.makeText(this,
                String.format(Locale.getDefault(), "%d%%", Prefs.getSensitivity(this)),
                16, UiUtil.C_PRIMARY, true);
        sensLabel.setGravity(Gravity.START);

        SeekBar seek = new SeekBar(this);
        seek.setMax(150);                                  // 50% ~ 200%
        seek.setProgress(Prefs.getSensitivity(this) - 50);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                int v = progress + 50;
                Prefs.setSensitivity(SettingsActivity.this, v);
                sensLabel.setText(String.format(Locale.getDefault(), "%d%%", v));
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
        col.addView(seek, vlp(12));
        col.addView(sensLabel, vlp(6));

        TextView hint = UiUtil.makeText(this,
                "提示:手指在屏幕任意位置拖动即可操控战机,灵敏度越高战机移动越快。",
                13, 0x9990A4AE, false);
        hint.setGravity(Gravity.START);
        col.addView(hint, vlp(18));

        // ---- 返回 ----
        Button back = UiUtil.makeButton(this, "返 回", UiUtil.C_PRIMARY);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                UiUtil.dp(this, 220), LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = UiUtil.dp(this, 40);
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SoundManager.get(SettingsActivity.this).play(SoundManager.CLICK);
                finish();
            }
        });
        col.addView(back, blp);

        setContentView(scroll);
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

    @SuppressWarnings("deprecation")
    private Switch makeSwitch(String label, boolean checked) {
        Switch sw = new Switch(this);
        sw.setText(label);
        sw.setTextSize(17);
        sw.setTextColor(Color.WHITE);
        sw.setChecked(checked);
        sw.setPadding(0, UiUtil.dp(this, 6), 0, UiUtil.dp(this, 6));
        return sw;
    }

    @Override
    protected void onResume() {
        super.onResume();
        UiUtil.applyImmersive(this);
    }
}
