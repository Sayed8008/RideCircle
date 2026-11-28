package com.ridecircle.ui.components;

import com.ridecircle.ui.theme.Theme;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;

/**
 * Warm Linen canvas with cached soft Violet and Gold ambient radial glows.
 */
public class AmbientPanel extends JPanel {

    private BufferedImage cachedBg;
    private int cachedW = -1;
    private int cachedH = -1;

    public AmbientPanel() {
        setOpaque(true);
    }

    @Override
    protected void paintComponent(Graphics g) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        if (cachedBg == null || cachedW != w || cachedH != h) {
            cachedW = w;
            cachedH = h;
            cachedBg = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2 = cachedBg.createGraphics();
            Theme.enableAA(g2);
            g2.setPaint(new GradientPaint(0, 0, Theme.CANVAS_TOP, w, h, Theme.CANVAS_BOT));
            g2.fillRect(0, 0, w, h);

            drawGlow(g2, w * 0.12f, h * 0.14f, Math.max(280f, w * 0.36f), new Color(139, 92, 246, 72));
            drawGlow(g2, w * 0.88f, h * 0.84f, Math.max(300f, w * 0.38f), new Color(245, 158, 11, 64));
            drawGlow(g2, w * 0.48f, h * 0.48f, Math.max(240f, w * 0.28f), new Color(167, 139, 250, 46));
            g2.dispose();
        }
        g.drawImage(cachedBg, 0, 0, null);
    }

    private void drawGlow(Graphics2D g2, float cx, float cy, float radius, Color centerColor) {
        RadialGradientPaint paint = new RadialGradientPaint(
                new Point2D.Float(cx, cy),
                radius,
                new float[]{0f, 1f},
                new Color[]{centerColor, new Color(centerColor.getRed(), centerColor.getGreen(), centerColor.getBlue(), 0)}
        );
        g2.setPaint(paint);
        g2.fillOval((int) (cx - radius), (int) (cy - radius), (int) (radius * 2), (int) (radius * 2));
    }
}
