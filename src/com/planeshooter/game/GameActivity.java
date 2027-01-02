package com.planeshooter.game;

import android.content.Context;
import android.os.Bundle;
import android.os.Build;
import android.view.View;
import android.view.WindowManager;

import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import com.planeshooter.game.engine.PlaneShooterGame;

/** Android 宿主:libGDX 承载战斗,Android 页面继续承载菜单与机库。 */
public class GameActivity extends AndroidApplication {

    public static final String EXTRA_CONTINUE = "continue";
    /** 闯关关卡序号;没有时为无尽模式。 */
    public static final String EXTRA_LEVEL = "level";

    private PlaneShooterGame game;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Lang.wrap(base));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiUtil.applyImmersive(this);

        // savedInstanceState != null 说明 Activity 被系统重建过(熄屏/切后台被回收等),
        // 此时必须从自动存档恢复进度,绝不能开新局。
        boolean recreated = savedInstanceState != null;
        // 闯关不存局内进度:重建后本关从头开始,也不碰无尽模式的存档。
        int level = getIntent().getIntExtra(EXTRA_LEVEL, -1);
        boolean cont = level < 0 && (recreated || getIntent().getBooleanExtra(EXTRA_CONTINUE, false));
        Prefs.SaveData save = cont ? Prefs.loadGame(this) : null;
        // 重建恢复时以"暂停"状态进入,玩家点继续才开打
        game = new PlaneShooterGame(this, save, recreated && (save != null || level >= 0), level);
        AndroidApplicationConfiguration config = new AndroidApplicationConfiguration();
        config.useAccelerometer = false;
        config.useCompass = false;
        config.useGyroscope = false;
        config.disableAudio = true; // Existing synthesized SoundManager remains in charge.
        config.depth = 0;
        config.stencil = 0;
        config.renderUnderCutout = true;
        config.useImmersiveMode = true;
        View engineView = initializeForView(game, config);
        setContentView(engineView);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            engineView.setOnApplyWindowInsetsListener((view, insets) -> {
                game.setSafeInsetTop(insets.getDisplayCutout() == null
                        ? 0 : insets.getDisplayCutout().getSafeInsetTop());
                return insets;
            });
            engineView.requestApplyInsets();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean("recreated", true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        UiUtil.applyImmersive(this);
        Lang.useAsDefault(this);
        SoundManager.get(this).startMusic();
    }

    @Override
    protected void onPause() {
        SoundManager.get(this).stopMusic();
        // AndroidApplication waits for ApplicationListener.pause() to save on the GL thread.
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        postRunnable(() -> game.handleBack());
    }

    PlaneShooterGame getGame() { return game; }
}
