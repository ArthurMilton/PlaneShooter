package com.planeshooter.game;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.SystemClock;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputProcessor;
import com.planeshooter.game.engine.PlaneShooterGame;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Run only on the disposable emulator created by tools/test-engine.ps1. */
public final class EngineSmokeInstrumentation extends Instrumentation {
    private GameActivity activity;
    private boolean isolated;

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        isolated = arguments != null && "true".equals(arguments.getString("isolated"));
        start();
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            check(isolated, "Use a disposable emulator and pass -e isolated true");
            Prefs.clearSave(getTargetContext());
            Prefs.resetUpgrades(getTargetContext());
            Prefs.setSelectedShip(getTargetContext(), 0);
            Prefs.setControlMode(getTargetContext(), 0);
            Intent intent = new Intent(getTargetContext(), GameActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity = (GameActivity) startActivitySync(intent);
            awaitFrames(activity.getGame(), 10);
            captureFrame("engine-play.png");
            onGl(() -> {
                GameWorld world = world();
                check((int) get(world, "state") == 0, "New run must be playing");
                check(Gdx.gl.glGetError() == 0, "OpenGL frame upload must succeed");
                check(!((java.util.List<?>) get(world, "pBullets")).isEmpty(), "Automatic firing must run");

                Object player = get(world, "player");
                float x = (float) get(player, "x");
                InputProcessor input = Gdx.input.getInputProcessor();
                int sx = Gdx.graphics.getWidth() / 2;
                int sy = Gdx.graphics.getHeight() * 3 / 4;
                input.touchDown(sx, sy, 0, 0);
                input.touchDragged(sx + 60, sy, 0);
                check((float) get(player, "x") > x, "Dragging must move the ship");
                RectF bomb = (RectF) get(world, "bombBtn");
                int bx = Math.round(bomb.centerX() * Gdx.graphics.getWidth() / 720f);
                int by = Math.round(bomb.centerY() * Gdx.graphics.getHeight() / (int) get(world, "H"));
                int bombs = (int) get(world, "bombs");
                input.touchDown(bx, by, 1, 0);
                input.touchUp(bx, by, 1, 0);
                check((int) get(world, "movePid") == 0, "Bomb finger must not release movement finger");
                world.advance(1f / 60f);
                check((int) get(world, "bombs") == bombs - 1, "Second finger must trigger bomb");
                input.touchCancelled(sx, sy, 0, 0);
                check((int) get(world, "movePid") == -1, "Cancelled touch must release movement");

                world.handleBack();
                float time = (float) get(world, "playTime");
                world.advance(0.04f);
                check((float) get(world, "playTime") == time, "Paused run must not advance");
                set(world, "hp", 61f);
                set(world, "score", 1234L);
                activity.getGame().pause();
                Prefs.SaveData saved = Prefs.loadGame(activity);
                check(saved != null && saved.lives == 61 && saved.score == 1234L, "Pause must preserve save");
                activity.getGame().resume();
                check((int) get(world, "state") == 1, "Resume must await player confirmation");

                GameWorld restored = new GameWorld(activity, saved, true);
                restored.resize(720, (int) get(world, "H"), 0);
                check((int) get(restored, "state") == 1 && (float) get(restored, "hp") == 61f,
                        "Recreated world must restore HP and pause");
                set(world, "state", 4);
                Prefs.setUpgrade(activity, 4, 3);
                activity.getGame().resume();
                check(Math.abs((float) get(world, "pDmgMult") - 1.3f) < 0.001f,
                        "Returning from shop must apply upgrades");
                set(world, "state", 1);
            });

            // Exercise every ship, wing and S-skill through the real Canvas/OpenGL bridge.
            onGl(() -> {
                GameWorld world = world();
                for (int ship = 0; ship < Ships.NAMES.length; ship++) {
                    Prefs.ownShip(activity, ship);
                    Prefs.setSelectedShip(activity, ship);
                    Prefs.ownWing(activity, ship % Ships.WING_NAMES.length);
                    Prefs.setSelectedWing(activity, ship % Ships.WING_NAMES.length);
                    invoke(world, "startGame", new Class<?>[]{Prefs.SaveData.class}, new Object[]{null});
                    set(world, "wingStock", 4);
                    invoke(world, "deployWingmen", new Class<?>[0]);
                    invoke(world, "startWave", new Class<?>[]{int.class}, 10);
                    invoke(world, "spawnBoss", new Class<?>[0]);
                    Object boss = get(world, "boss");
                    set(boss, "entering", false);
                    set(boss, "y", 230f);
                    set(world, "bannerTimer", 0f);
                    set(world, "skillActiveT", 6f);
                    for (int frame = 0; frame < 4; frame++) {
                        world.advance(1f / 60f);
                        activity.getGame().render();
                    }
                    check(Gdx.gl.glGetError() == 0, "Ship/skill frame must render: " + ship);
                }
            });
            awaitFrames(activity.getGame(), activity.getGame().getRenderedFrames() + 3);
            captureFrame("engine-skill.png");
            onGl(() -> activity.getGame().pause());

            // Exercise AndroidActivity -> native help page -> GL resume, including context recreation.
            Instrumentation.ActivityMonitor monitor = addMonitor(HelpActivity.class.getName(), null, false);
            runOnMainSync(() -> activity.startActivity(new Intent(activity, HelpActivity.class)));
            Activity help = monitor.waitForActivityWithTimeout(10000);
            check(help != null, "Native help Activity must open");
            long frameCount = activity.getGame().getRenderedFrames();
            runOnMainSync(help::finish);
            awaitFrames(activity.getGame(), frameCount + 5);
            removeMonitor(monitor);

            Instrumentation.ActivityMonitor recreatedMonitor = addMonitor(GameActivity.class.getName(), null, false);
            runOnMainSync(activity::recreate);
            Activity recreated = recreatedMonitor.waitForActivityWithTimeout(15000);
            check(recreated instanceof GameActivity, "Android Activity must recreate");
            activity = (GameActivity) recreated;
            awaitFrames(activity.getGame(), 5);
            onGl(() -> check((int) get(world(), "state") == 1, "Recreated Activity must pause the restored run"));
            removeMonitor(recreatedMonitor);
            result.putString("stream", "PASS: GL rendering, auto fire, touch, multi-touch bomb, cancel, pause/save/resume, shop upgrades, 7 ships/6 wings/S skills, native help, Activity recreation\n");
            runOnMainSync(activity::finish);
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("stream", "FAIL: " + android.util.Log.getStackTraceString(error));
            if (activity != null) runOnMainSync(activity::finish);
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private GameWorld world() throws Exception { return (GameWorld) get(activity.getGame(), "world"); }
    private void captureFrame(String name) throws Exception {
        Bitmap screenshot = getUiAutomation().takeScreenshot();
        check(screenshot != null, "Rendered screen must be capturable");
        try (FileOutputStream output = new FileOutputStream(new File(activity.getExternalFilesDir(null), name))) {
            check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output), "Screenshot write failed");
        } finally {
            screenshot.recycle();
        }
    }
    private static Object get(Object owner, String name) throws Exception {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }
    private static void set(Object owner, String name, Object value) throws Exception {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(owner, value);
    }
    private static void invoke(Object owner, String name, Class<?>[] types, Object... args) throws Exception {
        Method method = owner.getClass().getDeclaredMethod(name, types);
        method.setAccessible(true);
        method.invoke(owner, args);
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    private static void awaitFrames(PlaneShooterGame game, long target) {
        long deadline = SystemClock.uptimeMillis() + 30000;
        while (game.getRenderedFrames() < target && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(50);
        check(game.getRenderedFrames() >= target, "Timed out waiting for libGDX frames");
    }
    private interface CheckedAction { void run() throws Exception; }
    private void onGl(CheckedAction action) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<Throwable> error = new AtomicReference<>();
        activity.postRunnable(() -> {
            try { action.run(); } catch (Throwable failure) { error.set(failure); } finally { done.countDown(); }
        });
        check(done.await(30, TimeUnit.SECONDS), "GL callback timed out");
        if (error.get() != null) throw new AssertionError("GL check failed", error.get());
    }
}
