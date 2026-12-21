package com.planeshooter.game.engine;

/** 把屏幕像素映射到原游戏的 720 宽坐标,触摸与画面共用同一比例。 */
public final class GameViewport {
    public static final int WORLD_WIDTH = 720;
    private int screenWidth = 1;
    private int screenHeight = 1;
    private int worldHeight = 1280;

    public void resize(int width, int height) {
        if (width <= 0 || height <= 0) return;
        screenWidth = width;
        screenHeight = height;
        worldHeight = Math.max(1, Math.round((float) WORLD_WIDTH * height / width));
    }

    public int getWorldHeight() { return worldHeight; }
    public float toWorldX(float x) { return x * WORLD_WIDTH / screenWidth; }
    public float toWorldY(float y) { return y * worldHeight / screenHeight; }
}
