package com.planeshooter.game.engine;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.opengl.GLUtils;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.PixmapTextureData;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Disposable;
import com.planeshooter.game.GameWorld;

/**
 * 迁移期绘制桥:保留 Canvas 的中文、渐变、路径和特效,由 libGDX 显示整帧纹理。
 * Bitmap、纹理与 SpriteBatch 重复使用;只在尺寸改变时重新分配。
 * 仍有 CPU 光栅化与逐帧上传成本,并不代表已完成原生 SpriteBatch 渲染迁移。
 */
public final class CanvasFrameRenderer implements Disposable {
    private final SpriteBatch batch = new SpriteBatch();
    private final Matrix4 projection = new Matrix4();
    private Bitmap bitmap;
    private Canvas canvas;
    private Texture texture;
    private TextureRegion region;

    public void resize(int width, int height) {
        if (bitmap != null && bitmap.getWidth() == width && bitmap.getHeight() == height) return;
        releaseFrame();
        bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        canvas = new Canvas(bitmap);
        // Managed texture: libGDX recreates it after Android loses the GL context.
        Pixmap blank = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        texture = new Texture(new PixmapTextureData(blank, Pixmap.Format.RGBA8888, false, false, true));
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        region = new TextureRegion(texture);
        // SpriteBatch already places v=0 at the top of its quad, matching Bitmap's first row.
        projection.setToOrtho2D(0, 0, width, height);
        batch.setProjectionMatrix(projection);
        batch.disableBlending(); // The completed frame is opaque.
    }

    public void render(GameWorld world) {
        if (canvas == null) return;
        bitmap.eraseColor(0xFF05060C); // Clear exposed edges during camera shake.
        world.draw(canvas);
        texture.bind(0);
        GLUtils.texSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, 0, bitmap);
        Gdx.gl.glClearColor(0.02f, 0.025f, 0.05f, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        batch.begin();
        batch.draw(region, 0, 0, bitmap.getWidth(), bitmap.getHeight());
        batch.end();
    }

    private void releaseFrame() {
        if (texture != null) {
            Pixmap backing = ((PixmapTextureData) texture.getTextureData()).consumePixmap();
            texture.dispose();
            backing.dispose();
            texture = null;
        }
        if (bitmap != null) {
            canvas = null;
            bitmap.recycle();
            bitmap = null;
        }
        region = null;
    }

    @Override
    public void dispose() {
        releaseFrame();
        batch.dispose();
    }
}
