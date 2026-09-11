package com.planeshooter.game;

import android.app.Activity;
import android.os.Bundle;

/** 游戏 Activity:承载 GameView,处理生命周期与返回键。 */
public class GameActivity extends Activity {

    public static final String EXTRA_CONTINUE = "continue";

    private GameView gameView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiUtil.applyImmersive(this);

        // savedInstanceState != null 说明 Activity 被系统重建过(熄屏/切后台被回收等),
        // 此时必须从自动存档恢复进度,绝不能开新局。
        boolean recreated = savedInstanceState != null;
        boolean cont = recreated || getIntent().getBooleanExtra(EXTRA_CONTINUE, false);
        Prefs.SaveData save = cont ? Prefs.loadGame(this) : null;
        // 重建恢复时以"暂停"状态进入,玩家点继续才开打
        gameView = new GameView(this, save, recreated && save != null);
        setContentView(gameView);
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
        SoundManager.get(this).startMusic();
    }

    @Override
    protected void onPause() {
        super.onPause();
        SoundManager.get(this).stopMusic();
        // 切后台:自动暂停并保存进度
        gameView.onActivityPause();
    }

    @Override
    public void onBackPressed() {
        if (!gameView.handleBack()) {
            super.onBackPressed();
        }
    }
}
