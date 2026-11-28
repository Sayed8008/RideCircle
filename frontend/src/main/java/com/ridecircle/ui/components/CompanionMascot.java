package com.ridecircle.ui.components;

import com.ridecircle.ui.theme.Theme;

import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.QuadCurve2D;
import java.awt.geom.RoundRectangle2D;

/**
 * Animated Graphics2D cartoon ride-buddy companion ("Pip").
 */
public class CompanionMascot extends JPanel {

    private final boolean mini;
    private String speech = "Ready to ride?";
    private double phase = 0;
    private int blinkTick = 0;
    private Timer animTimer;

    public CompanionMascot(boolean mini) {
        this.mini = mini;
        setOpaque(false);
        setPreferredSize(mini ? new Dimension(38, 38) : new Dimension(200, 195));
        if (!mini) {
            animTimer = new Timer(55, e -> {
                if (!isShowing()) return;
                phase += 0.10;
                blinkTick = (blinkTick + 1) % 90;
                repaint();
            });
            animTimer.start();
        }
    }

    public void setSpeech(String speech) {
        this.speech = speech;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        Theme.enableAA(g2);

        if (mini) {
            paintMini(g2);
        } else {
            paintFull(g2);
        }
        g2.dispose();
    }

    private void paintMini(Graphics2D g2) {
        int w = getWidth();
        int h = getHeight();
        g2.setColor(Theme.VIOLET_SOFT);
        g2.fill(new RoundRectangle2D.Double(0, 0, w, h, 12, 12));

        double cx = w / 2.0;
        double cy = h / 2.0 + 3;
        g2.setColor(new Color(0xFE, 0xF3, 0xC7));
        g2.fill(new Ellipse2D.Double(cx - 11, cy - 11, 22, 22));
        g2.setColor(Theme.TEXT);
        g2.setStroke(new BasicStroke(1.8f));
        g2.draw(new Ellipse2D.Double(cx - 11, cy - 11, 22, 22));

        // Helmet
        g2.setColor(Theme.GOLD);
        g2.fill(new Arc2D.Double(cx - 11.5, cy - 13, 23, 19, 0, 180, Arc2D.CHORD));
        g2.setColor(Theme.TEXT);
        g2.draw(new Arc2D.Double(cx - 11.5, cy - 13, 23, 19, 0, 180, Arc2D.CHORD));

        // Eyes & smile
        g2.fill(new Ellipse2D.Double(cx - 5, cy - 1, 2.8, 2.8));
        g2.fill(new Ellipse2D.Double(cx + 2.2, cy - 1, 2.8, 2.8));
        g2.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.draw(new QuadCurve2D.Double(cx - 3.5, cy + 4, cx, cy + 7.5, cx + 3.5, cy + 4));
    }

    private void paintFull(Graphics2D g2) {
        int cx = getWidth() / 2;
        int floatY = (int) (Math.sin(phase) * 5);

        // Speech bubble
        if (speech != null && !speech.isEmpty()) {
            g2.setFont(Theme.bold(12));
            FontMetrics fm = g2.getFontMetrics();
            int bw = fm.stringWidth(speech) + 28;
            int bh = 28;
            int bx = cx - bw / 2;
            int by = 6 + floatY;
            g2.setColor(Theme.GLASS_STRONG);
            g2.fill(new RoundRectangle2D.Double(bx, by, bw, bh, 28, 28));
            g2.setColor(Theme.SUBTLE_BORDER);
            g2.setStroke(new BasicStroke(1.2f));
            g2.draw(new RoundRectangle2D.Double(bx, by, bw, bh, 28, 28));
            g2.setColor(Theme.TEXT);
            g2.drawString(speech, bx + 14, by + 18);
        }

        int baseY = 50 + floatY;

        // Ground shadow
        g2.setColor(new Color(30, 27, 46, 20));
        g2.fill(new Ellipse2D.Double(cx - 34, 174, 68, 12));

        // Waving left arm
        double waveOffset = Math.sin(phase * 1.8) * 10;
        g2.setColor(Theme.VIOLET);
        g2.setStroke(new BasicStroke(10f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.draw(new QuadCurve2D.Double(cx - 28, baseY + 84, cx - 44, baseY + 72, cx - 42, baseY + 52 + waveOffset));
        g2.setColor(new Color(0xFD, 0xE6, 0x8A));
        g2.fill(new Ellipse2D.Double(cx - 48, baseY + 46 + waveOffset, 12, 12));
        g2.setColor(Theme.TEXT);
        g2.setStroke(new BasicStroke(2f));
        g2.draw(new Ellipse2D.Double(cx - 48, baseY + 46 + waveOffset, 12, 12));

        // Right arm
        g2.setColor(Theme.VIOLET);
        g2.setStroke(new BasicStroke(10f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.draw(new QuadCurve2D.Double(cx + 28, baseY + 84, cx + 42, baseY + 90, cx + 36, baseY + 102));

        // Hoodie body
        g2.setColor(Theme.VIOLET);
        g2.fill(new RoundRectangle2D.Double(cx - 28, baseY + 70, 56, 44, 34, 34));
        g2.setColor(Theme.TEXT);
        g2.setStroke(new BasicStroke(2.4f));
        g2.draw(new RoundRectangle2D.Double(cx - 28, baseY + 70, 56, 44, 34, 34));
        g2.setColor(new Color(0xC4, 0xB5, 0xFD));
        g2.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.drawLine(cx - 12, baseY + 88, cx + 12, baseY + 88);

        // Head
        g2.setColor(new Color(0xFE, 0xF3, 0xC7));
        g2.fill(new Ellipse2D.Double(cx - 28, baseY + 22, 56, 56));
        g2.setColor(Theme.TEXT);
        g2.setStroke(new BasicStroke(2.4f));
        g2.draw(new Ellipse2D.Double(cx - 28, baseY + 22, 56, 56));

        // Gold Helmet
        g2.setColor(Theme.GOLD);
        g2.fill(new Arc2D.Double(cx - 30, baseY + 16, 60, 56, 0, 180, Arc2D.CHORD));
        g2.setColor(Theme.TEXT);
        g2.draw(new Arc2D.Double(cx - 30, baseY + 16, 60, 56, 0, 180, Arc2D.CHORD));

        // Visor
        g2.setColor(new Color(0xFE, 0xF9, 0xC3));
        g2.fill(new RoundRectangle2D.Double(cx - 20, baseY + 29, 40, 12, 12, 12));
        g2.setColor(Theme.TEXT);
        g2.setStroke(new BasicStroke(1.8f));
        g2.draw(new RoundRectangle2D.Double(cx - 20, baseY + 29, 40, 12, 12, 12));

        // Eyes (blink every ~4s)
        boolean blinking = blinkTick >= 114;
        g2.setColor(Theme.TEXT);
        if (blinking) {
            g2.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.drawLine(cx - 13, baseY + 54, cx - 7, baseY + 54);
            g2.drawLine(cx + 7, baseY + 54, cx + 13, baseY + 54);
        } else {
            g2.fill(new Ellipse2D.Double(cx - 13, baseY + 51, 6.5, 6.5));
            g2.fill(new Ellipse2D.Double(cx + 6.5, baseY + 51, 6.5, 6.5));
            g2.setColor(Color.WHITE);
            g2.fill(new Ellipse2D.Double(cx - 11.5, baseY + 52, 2.2, 2.2));
            g2.fill(new Ellipse2D.Double(cx + 8, baseY + 52, 2.2, 2.2));
        }

        // Cheeks & smile
        g2.setColor(new Color(0xFD, 0xA4, 0xAF));
        g2.fill(new Ellipse2D.Double(cx - 21, baseY + 59, 8, 4.5));
        g2.fill(new Ellipse2D.Double(cx + 13, baseY + 59, 8, 4.5));

        g2.setColor(Theme.TEXT);
        g2.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.draw(new QuadCurve2D.Double(cx - 7, baseY + 62, cx, baseY + 69, cx + 7, baseY + 62));
    }
}
