import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Random;

/** 生成各密度的启动图标 ic_launcher.png(运行:java GenIcon.java <res目录>)。 */
public class GenIcon {

    public static void main(String[] args) throws Exception {
        String resDir = args.length > 0 ? args[0] : "res";
        int[][] sizes = {
                {48, 0}, {72, 1}, {96, 2}, {144, 3}, {192, 4}
        };
        String[] dirs = {"mipmap-mdpi", "mipmap-hdpi", "mipmap-xhdpi", "mipmap-xxhdpi", "mipmap-xxxhdpi"};
        for (int[] s : sizes) {
            int size = s[0];
            File dir = new File(resDir, dirs[s[1]]);
            dir.mkdirs();
            BufferedImage img = draw(size);
            ImageIO.write(img, "png", new File(dir, "ic_launcher.png"));
            System.out.println("wrote " + dirs[s[1]] + "/ic_launcher.png (" + size + ")");
        }
    }

    static BufferedImage draw(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        float u = size / 100f; // 设计单位 100

        // 圆角背景:深空渐变
        RoundRectangle2D bg = new RoundRectangle2D.Float(0, 0, size, size, 22 * u, 22 * u);
        g.setPaint(new GradientPaint(0, 0, new Color(0x16, 0x2B, 0x5C),
                size, size, new Color(0x3A, 0x0F, 0x4F)));
        g.fill(bg);
        g.setClip(bg);

        // 星空
        Random r = new Random(99);
        for (int i = 0; i < 26; i++) {
            int a = 90 + r.nextInt(140);
            g.setColor(new Color(220, 235, 255, a));
            float sr = (0.8f + r.nextFloat() * 1.8f) * u;
            float x = r.nextFloat() * size;
            float y = r.nextFloat() * size;
            g.fillOval((int) (x - sr), (int) (y - sr), (int) (sr * 2), (int) (sr * 2));
        }

        float cx = size / 2f, cy = size * 0.52f, ps = 34 * u;

        // 尾焰
        Path2D flame = new Path2D.Float();
        flame.moveTo(cx - ps * 0.16, cy + ps * 0.62);
        flame.lineTo(cx, cy + ps * 1.25);
        flame.lineTo(cx + ps * 0.16, cy + ps * 0.62);
        flame.closePath();
        g.setPaint(new GradientPaint(0, (int) (cy + ps * 0.6), new Color(255, 167, 38),
                0, (int) (cy + ps * 1.25), new Color(255, 87, 34, 60)));
        g.fill(flame);

        // 机身光晕
        g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), ps * 1.5f,
                new float[]{0f, 1f},
                new Color[]{new Color(64, 196, 255, 70), new Color(64, 196, 255, 0)}));
        g.fillOval((int) (cx - ps * 1.5f), (int) (cy - ps * 1.5f), (int) (ps * 3), (int) (ps * 3));

        // 战机
        Path2D p = new Path2D.Float();
        p.moveTo(cx, cy - ps);
        p.lineTo(cx + ps * 0.2, cy - ps * 0.25);
        p.lineTo(cx + ps * 0.9, cy + ps * 0.4);
        p.lineTo(cx + ps * 0.6, cy + ps * 0.55);
        p.lineTo(cx + ps * 0.2, cy + ps * 0.38);
        p.lineTo(cx + ps * 0.26, cy + ps * 0.82);
        p.lineTo(cx, cy + ps * 0.62);
        p.lineTo(cx - ps * 0.26, cy + ps * 0.82);
        p.lineTo(cx - ps * 0.2, cy + ps * 0.38);
        p.lineTo(cx - ps * 0.6, cy + ps * 0.55);
        p.lineTo(cx - ps * 0.9, cy + ps * 0.4);
        p.lineTo(cx - ps * 0.2, cy - ps * 0.25);
        p.closePath();
        g.setPaint(new GradientPaint(0, (int) (cy - ps), new Color(0x80, 0xD8, 0xFF),
                0, (int) (cy + ps), new Color(0x15, 0x65, 0xC0)));
        g.fill(p);
        g.setColor(new Color(255, 255, 255, 160));
        g.setStroke(new BasicStroke(Math.max(1, u)));
        g.draw(p);

        // 座舱
        g.setColor(new Color(0xFF, 0xF5, 0x9D));
        float cr = ps * 0.15f;
        g.fillOval((int) (cx - cr), (int) (cy - ps * 0.18f - cr), (int) (cr * 2), (int) (cr * 2));

        g.dispose();
        return img;
    }
}
