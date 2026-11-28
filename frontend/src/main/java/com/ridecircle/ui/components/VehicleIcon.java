package com.ridecircle.ui.components;

import com.ridecircle.model.enums.VehicleType;
import com.ridecircle.ui.theme.Theme;

import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.RoundRectangle2D;

/**
 * Distinct color-coded vector badge for Sedan, Scooter, Microbus, CNG, and Rickshaw.
 */
public class VehicleIcon extends JPanel {

    private final VehicleType type;

    public VehicleIcon(VehicleType type) {
        this.type = type != null ? type : VehicleType.SEDAN;
        setOpaque(false);
        setPreferredSize(new Dimension(54, 46));
        setToolTipText(this.type.getLabel());
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        Theme.enableAA(g2);

        int w = getWidth();
        int h = getHeight();
        Color bg = Theme.vehicleBg(type);
        Color fg = Theme.vehicleFg(type);

        g2.setColor(bg);
        g2.fill(new RoundRectangle2D.Double(0, 0, w, h, 14, 14));
        g2.setColor(new Color(fg.getRed(), fg.getGreen(), fg.getBlue(), 70));
        g2.setStroke(new BasicStroke(1.2f));
        g2.draw(new RoundRectangle2D.Double(0.5, 0.5, w - 1, h - 1, 14, 14));

        g2.translate((w - 40) / 2.0, (h - 24) / 2.0);
        switch (type) {
            case SEDAN -> drawSedan(g2, fg, bg);
            case SCOOTER -> drawScooter(g2, fg);
            case MICROBUS -> drawMicrobus(g2, fg, bg);
            case CNG -> drawCng(g2, fg, bg);
            case RICKSHAW -> drawRickshaw(g2, fg);
        }
        g2.dispose();
    }

    private void drawSedan(Graphics2D g2, Color fg, Color win) {
        GeneralPath body = new GeneralPath();
        body.moveTo(6, 14);
        body.lineTo(11, 6);
        body.lineTo(27, 6);
        body.lineTo(32, 14);
        body.lineTo(38, 15);
        body.lineTo(38, 19);
        body.lineTo(2, 19);
        body.lineTo(2, 15);
        body.closePath();
        g2.setColor(fg);
        g2.fill(body);

        GeneralPath glass = new GeneralPath();
        glass.moveTo(12, 8);
        glass.lineTo(25, 8);
        glass.lineTo(29, 13);
        glass.lineTo(9, 13);
        glass.closePath();
        g2.setColor(win);
        g2.fill(glass);

        drawWheels(g2, 10, 30, 19);
    }

    private void drawScooter(Graphics2D g2, Color fg) {
        g2.setColor(Theme.TEXT);
        g2.setStroke(new BasicStroke(2.2f));
        g2.draw(new Ellipse2D.Double(5, 13, 9, 9));
        g2.draw(new Ellipse2D.Double(26, 13, 9, 9));
        g2.setColor(fg);
        g2.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.drawLine(9, 17, 17, 9);
        g2.drawLine(17, 9, 25, 9);
        g2.drawLine(25, 9, 30, 17);
        g2.drawLine(17, 9, 14, 5);
    }

    private void drawMicrobus(Graphics2D g2, Color fg, Color win) {
        g2.setColor(fg);
        g2.fill(new RoundRectangle2D.Double(2, 5, 36, 14, 6, 6));
        g2.setColor(win);
        g2.fill(new RoundRectangle2D.Double(5, 8, 8, 5, 2, 2));
        g2.fill(new RoundRectangle2D.Double(15, 8, 8, 5, 2, 2));
        g2.fill(new RoundRectangle2D.Double(26, 8, 8, 5, 2, 2));
        drawWheels(g2, 10, 30, 19);
    }

    private void drawCng(Graphics2D g2, Color fg, Color win) {
        GeneralPath cab = new GeneralPath();
        cab.moveTo(6, 18);
        cab.lineTo(6, 9);
        cab.quadTo(12, 4, 24, 4);
        cab.quadTo(33, 4, 35, 14);
        cab.lineTo(38, 18);
        cab.closePath();
        g2.setColor(fg);
        g2.fill(cab);
        g2.setColor(win);
        g2.fill(new RoundRectangle2D.Double(10, 8, 9, 5, 2, 2));
        g2.setColor(new Color(0xFD, 0xE0, 0x47));
        g2.fill(new RoundRectangle2D.Double(22, 8, 9, 5, 2, 2));
        drawWheels(g2, 10, 31, 19);
    }

    private void drawRickshaw(Graphics2D g2, Color fg) {
        GeneralPath hood = new GeneralPath();
        hood.moveTo(6, 14);
        hood.lineTo(6, 5);
        hood.quadTo(15, 3, 20, 12);
        hood.lineTo(20, 16);
        hood.lineTo(6, 16);
        hood.closePath();
        g2.setColor(fg);
        g2.fill(hood);

        g2.setColor(Theme.TEXT);
        g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g2.drawLine(20, 15, 29, 9);
        g2.drawLine(29, 9, 33, 17);
        g2.draw(new Ellipse2D.Double(8, 14, 9, 9));
        g2.draw(new Ellipse2D.Double(28, 14, 9, 9));
    }

    private void drawWheels(Graphics2D g2, int x1, int x2, int y) {
        g2.setColor(Theme.TEXT);
        g2.fill(new Ellipse2D.Double(x1 - 3.5, y - 3.5, 7, 7));
        g2.fill(new Ellipse2D.Double(x2 - 3.5, y - 3.5, 7, 7));
    }
}
