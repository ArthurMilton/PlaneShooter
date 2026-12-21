package com.planeshooter.game.engine;

import org.junit.Test;
import static org.junit.Assert.*;

public class GameViewportTest {
    @Test public void fullHdTouchMatchesCanvasCoordinates() {
        GameViewport viewport = new GameViewport();
        viewport.resize(1080, 1920);
        assertEquals(1280, viewport.getWorldHeight());
        assertEquals(360f, viewport.toWorldX(540), 0.01f);
        assertEquals(640f, viewport.toWorldY(960), 0.01f);
        assertEquals(720f, viewport.toWorldX(1080), 0.01f);
    }

    @Test public void tallPhoneAndCutoutUseSameMapping() {
        GameViewport viewport = new GameViewport();
        viewport.resize(1080, 2400);
        assertEquals(1600, viewport.getWorldHeight());
        assertEquals(80f, viewport.toWorldY(120), 0.01f);
        assertEquals(1600f, viewport.toWorldY(2400), 0.01f);
    }

    @Test public void transientZeroSizeDoesNotDestroyMapping() {
        GameViewport viewport = new GameViewport();
        viewport.resize(720, 1280);
        viewport.resize(0, 0);
        assertEquals(1280, viewport.getWorldHeight());
        assertEquals(360f, viewport.toWorldX(360), 0.01f);
    }
}
