package com.planeshooter.game.engine;

import android.app.Activity;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.planeshooter.game.Extras;
import com.planeshooter.game.GameWorld;
import com.planeshooter.game.Prefs;

/** libGDX owns the GL thread, frames, input dispatch and lifecycle callbacks. */
public final class PlaneShooterGame extends ApplicationAdapter {
    private final Activity activity;
    private final GameWorld world;
    private final GameViewport viewport = new GameViewport();
    private final FixedStepClock clock = new FixedStepClock();
    private CanvasFrameRenderer renderer;
    private volatile int safeInsetTop;
    private int appliedSafeTop = -1;
    private volatile long renderedFrames;

    /** level 为闯关关卡序号,-1 表示无尽模式。 */
    public PlaneShooterGame(Activity activity, Prefs.SaveData save, boolean startPaused, int level) {
        this.activity = activity;
        world = Extras.get().newWorld(activity, save, startPaused, level);
    }

    @Override
    public void create() {
        renderer = new CanvasFrameRenderer();
        Gdx.input.setCatchKey(Input.Keys.BACK, true);
        Gdx.input.setInputProcessor(new InputAdapter() {
            @Override public boolean touchDown(int x, int y, int pointer, int button) {
                world.pointerDown(pointer, viewport.toWorldX(x), viewport.toWorldY(y));
                return true;
            }
            @Override public boolean touchDragged(int x, int y, int pointer) {
                world.pointerDragged(pointer, viewport.toWorldX(x), viewport.toWorldY(y));
                return true;
            }
            @Override public boolean touchUp(int x, int y, int pointer, int button) {
                world.pointerUp(pointer);
                return true;
            }
            @Override public boolean touchCancelled(int x, int y, int pointer, int button) {
                world.pointerUp(pointer);
                return true;
            }
            @Override public boolean keyUp(int keycode) {
                if (keycode != Input.Keys.BACK && keycode != Input.Keys.ESCAPE) return false;
                handleBack();
                return true;
            }
        });
    }

    @Override
    public void resize(int width, int height) {
        if (width <= 0 || height <= 0) return;
        viewport.resize(width, height);
        renderer.resize(GameViewport.WORLD_WIDTH, viewport.getWorldHeight());
        appliedSafeTop = Math.round(viewport.toWorldY(safeInsetTop));
        world.resize(GameViewport.WORLD_WIDTH, viewport.getWorldHeight(), appliedSafeTop);
    }

    @Override
    public void render() {
        int top = Math.round(viewport.toWorldY(safeInsetTop));
        if (top != appliedSafeTop) {
            appliedSafeTop = top;
            world.setSafeTop(top);
        }
        int steps = clock.consume(Gdx.graphics.getDeltaTime());
        for (int i = 0; i < steps; i++) world.advance(FixedStepClock.STEP);
        renderer.render(world);
        renderedFrames++;
    }

    @Override public void pause() {
        clock.reset();
        world.onActivityPause();
    }
    @Override public void resume() {
        clock.reset();
        world.onActivityResume();
    }

    public void setSafeInsetTop(int pixels) { safeInsetTop = Math.max(0, pixels); }
    public long getRenderedFrames() { return renderedFrames; }

    /** Call on the engine thread, including Android's back-gesture callback. */
    public void handleBack() {
        if (!world.handleBack()) activity.runOnUiThread(activity::finish);
    }

    @Override
    public void dispose() {
        world.onActivityPause();
        Gdx.input.setInputProcessor(null);
        if (renderer != null) {
            renderer.dispose();
            renderer = null;
        }
    }
}
