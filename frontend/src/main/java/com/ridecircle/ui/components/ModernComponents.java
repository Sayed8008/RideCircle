package com.ridecircle.ui.components;

import com.ridecircle.ui.theme.Theme;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.Timer;
import javax.swing.plaf.basic.BasicScrollBarUI;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Image;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Reusable custom-painted Swing components for the Campus Violet & Warm Gold glass UI.
 */
public final class ModernComponents {

    private ModernComponents() {
    }

    public static class GlassCard extends JPanel {
        private float hover = 0f;
        private boolean inside = false;
        private boolean selected = false;
        private int arc = 22;
        private Timer timer;

        public GlassCard() {
            this(22, true);
        }

        public GlassCard(int arc, boolean hoverable) {
            this.arc = arc;
            setOpaque(false);
            if (hoverable) {
                timer = new Timer(16, e -> {
                    hover = inside ? Math.min(1f, hover + 0.12f) : Math.max(0f, hover - 0.12f);
                    repaint();
                    if ((inside && hover >= 1f) || (!inside && hover <= 0f)) timer.stop();
                });
                addMouseListener(new MouseAdapter() {
                    @Override public void mouseEntered(MouseEvent e) { inside = true; timer.start(); }
                    @Override public void mouseExited(MouseEvent e) { inside = false; timer.start(); }
                });
            }
        }

        public void setSelected(boolean selected) {
            this.selected = selected;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            Theme.enableAA(g2);
            int w = getWidth();
            int h = getHeight();

            float t = selected ? 1f : hover;
            Color top = Theme.interpolate(new Color(255, 255, 255, 185), new Color(255, 255, 255, 225), t);
            Color bot = Theme.interpolate(new Color(255, 255, 255, 125), new Color(255, 255, 255, 175), t);
            g2.setPaint(new GradientPaint(0, 0, top, 0, h, bot));
            g2.fill(new RoundRectangle2D.Double(1, 1, w - 2, h - 2, arc, arc));

            Color border = Theme.interpolate(Theme.GLASS_BORDER, Theme.VIOLET_BRIGHT, selected ? 0.9f : t * 0.65f);
            g2.setColor(border);
            g2.setStroke(new BasicStroke(selected ? 1.6f : 1.2f));
            g2.draw(new RoundRectangle2D.Double(1, 1, w - 2, h - 2, arc, arc));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public enum ButtonStyle { PRIMARY, GOLD, EMERALD, ROSE, GHOST }

    public static class ModernButton extends JButton {
        private ButtonStyle style;
        private boolean hovered = false;

        public ModernButton(String text, ButtonStyle style) {
            super(text);
            this.style = style;
            setFont(Theme.bold(12));
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setBorder(BorderFactory.createEmptyBorder(8, 15, 8, 15));
            addMouseListener(new MouseAdapter() {
                @Override public void mouseEntered(MouseEvent e) { hovered = true; repaint(); }
                @Override public void mouseExited(MouseEvent e) { hovered = false; repaint(); }
            });
        }

        public void setButtonStyle(ButtonStyle style) {
            this.style = style;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            Theme.enableAA(g2);
            int w = getWidth();
            int h = getHeight();
            int arc = 14;

            switch (style) {
                case PRIMARY -> {
                    Color c1 = hovered ? Theme.VIOLET_BRIGHT : Theme.VIOLET;
                    Color c2 = hovered ? Theme.VIOLET : Theme.VIOLET_BRIGHT;
                    g2.setPaint(new GradientPaint(0, 0, c1, w, h, c2));
                    g2.fill(new RoundRectangle2D.Double(0, 0, w, h, arc, arc));
                    setForeground(Color.WHITE);
                }
                case GOLD -> {
                    g2.setPaint(new GradientPaint(0, 0, Theme.GOLD, w, h, Theme.GOLD_BRIGHT));
                    g2.fill(new RoundRectangle2D.Double(0, 0, w, h, arc, arc));
                    setForeground(Theme.GOLD_TEXT);
                }
                case EMERALD -> {
                    g2.setColor(hovered ? new Color(0xBB, 0xF7, 0xD0) : Theme.EMERALD_BG);
                    g2.fill(new RoundRectangle2D.Double(0, 0, w, h, arc, arc));
                    setForeground(Theme.EMERALD);
                }
                case ROSE -> {
                    g2.setColor(hovered ? new Color(0xFE, 0xCD, 0xD3) : Theme.ROSE_BG);
                    g2.fill(new RoundRectangle2D.Double(0, 0, w, h, arc, arc));
                    setForeground(Theme.ROSE);
                }
                case GHOST -> {
                    g2.setColor(hovered ? Color.WHITE : new Color(255, 255, 255, 200));
                    g2.fill(new RoundRectangle2D.Double(0, 0, w, h, arc, arc));
                    g2.setColor(Theme.SUBTLE_BORDER);
                    g2.draw(new RoundRectangle2D.Double(0.5, 0.5, w - 1, h - 1, arc, arc));
                    setForeground(Theme.TEXT_SECONDARY);
                }
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static class ModernTextField extends JTextField {
        private final String placeholder;
        private boolean focused = false;

        public ModernTextField(String placeholder) {
            this.placeholder = placeholder;
            setOpaque(false);
            setFont(Theme.body(13));
            setForeground(Theme.TEXT);
            setCaretColor(Theme.VIOLET);
            setBorder(BorderFactory.createEmptyBorder(9, 12, 9, 12));
            addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) { focused = true; repaint(); }
                @Override public void focusLost(FocusEvent e) { focused = false; repaint(); }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            Theme.enableAA(g2);
            g2.setColor(focused ? Color.WHITE : new Color(255, 255, 255, 215));
            g2.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 12, 12));
            g2.setColor(focused ? Theme.VIOLET : Theme.SUBTLE_BORDER);
            g2.setStroke(new BasicStroke(focused ? 1.6f : 1.1f));
            g2.draw(new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1, getHeight() - 1, 12, 12));
            g2.dispose();
            super.paintComponent(g);
            if (getText().isEmpty() && !focused && placeholder != null) {
                Graphics2D gp = (Graphics2D) g.create();
                Theme.enableAA(gp);
                gp.setColor(Theme.MUTED);
                gp.setFont(getFont());
                FontMetrics fm = gp.getFontMetrics();
                gp.drawString(placeholder, 12, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
                gp.dispose();
            }
        }
    }

    public static class ModernPasswordField extends JPasswordField {
        private final String placeholder;
        private boolean focused = false;

        public ModernPasswordField(String placeholder) {
            this.placeholder = placeholder;
            setOpaque(false);
            setFont(Theme.body(13));
            setForeground(Theme.TEXT);
            setCaretColor(Theme.VIOLET);
            setBorder(BorderFactory.createEmptyBorder(9, 12, 9, 12));
            addFocusListener(new FocusAdapter() {
                @Override public void focusGained(FocusEvent e) { focused = true; repaint(); }
                @Override public void focusLost(FocusEvent e) { focused = false; repaint(); }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            Theme.enableAA(g2);
            g2.setColor(focused ? Color.WHITE : new Color(255, 255, 255, 215));
            g2.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 12, 12));
            g2.setColor(focused ? Theme.VIOLET : Theme.SUBTLE_BORDER);
            g2.setStroke(new BasicStroke(focused ? 1.6f : 1.1f));
            g2.draw(new RoundRectangle2D.Double(0.5, 0.5, getWidth() - 1, getHeight() - 1, 12, 12));
            g2.dispose();
            super.paintComponent(g);
            if (getPassword().length == 0 && !focused && placeholder != null) {
                Graphics2D gp = (Graphics2D) g.create();
                Theme.enableAA(gp);
                gp.setColor(Theme.MUTED);
                gp.setFont(getFont());
                FontMetrics fm = gp.getFontMetrics();
                gp.drawString(placeholder, 12, (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
                gp.dispose();
            }
        }
    }

    public static class PillBadge extends JLabel {
        private Color bg;
        private Color fg;

        public PillBadge(String text, Color bg, Color fg) {
            super(text);
            this.bg = bg;
            this.fg = fg;
            setFont(Theme.bold(11));
            setForeground(fg);
            setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
        }

        public void updateColors(String text, Color bg, Color fg) {
            setText(text);
            this.bg = bg;
            this.fg = fg;
            setForeground(fg);
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            Theme.enableAA(g2);
            g2.setColor(bg);
            g2.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), getHeight(), getHeight()));
            g2.dispose();
            super.paintComponent(g);
        }
    }

    public static class ModernScrollBarUI extends BasicScrollBarUI {
        @Override
        protected void configureScrollBarColors() {
            thumbColor = new Color(124, 58, 237, 55);
            trackColor = new Color(0, 0, 0, 0);
        }

        @Override protected JButton createDecreaseButton(int orientation) { return zeroBtn(); }
        @Override protected JButton createIncreaseButton(int orientation) { return zeroBtn(); }

        private JButton zeroBtn() {
            JButton b = new JButton();
            b.setPreferredSize(new Dimension(0, 0));
            return b;
        }

        @Override
        protected void paintThumb(Graphics g, JComponent c, Rectangle r) {
            if (r.isEmpty() || !scrollbar.isEnabled()) return;
            Graphics2D g2 = (Graphics2D) g.create();
            Theme.enableAA(g2);
            g2.setColor(thumbColor);
            g2.fill(new RoundRectangle2D.Double(r.x + 2, r.y + 2, r.width - 4, r.height - 4, 8, 8));
            g2.dispose();
        }

        @Override
        protected void paintTrack(Graphics g, JComponent c, Rectangle r) {
        }
    }

    /**
     * Visual route header: ● Pickup ━━━ ● Destination
     */
    public static class RouteTitle extends JPanel {
        public RouteTitle(String pickup, String dest) {
            setOpaque(false);
            setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 7, 0));

            JPanel dotP = new Dot(Theme.VIOLET);
            JLabel pLbl = new JLabel(pickup);
            pLbl.setFont(Theme.bold(14));
            pLbl.setForeground(Theme.TEXT);

            JPanel line = new JPanel() {
                @Override protected void paintComponent(Graphics g) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    Theme.enableAA(g2);
                    g2.setPaint(new GradientPaint(0, 0, Theme.VIOLET, getWidth(), 0, Theme.GOLD));
                    g2.fillRoundRect(0, getHeight() / 2 - 1, getWidth(), 3, 3, 3);
                    g2.dispose();
                }
            };
            line.setOpaque(false);
            line.setPreferredSize(new Dimension(24, 14));

            JPanel dotD = new Dot(Theme.GOLD);
            JLabel dLbl = new JLabel(dest);
            dLbl.setFont(Theme.bold(14));
            dLbl.setForeground(Theme.TEXT);

            add(dotP);
            add(pLbl);
            add(line);
            add(dotD);
            add(dLbl);
        }
    }

    private static class Dot extends JPanel {
        private final Color color;
        Dot(Color color) {
            this.color = color;
            setOpaque(false);
            setPreferredSize(new Dimension(9, 14));
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            Theme.enableAA(g2);
            g2.setColor(color);
            g2.fillOval(0, (getHeight() - 8) / 2, 8, 8);
            g2.dispose();
        }
    }

    /**
     * Visual seat dots: ● ● ○
     */
    public static class SeatDots extends JPanel {
        private final int available;
        private final int total;
        public SeatDots(int available, int total) {
            this.available = available;
            this.total = Math.min(total, 6);
            setOpaque(false);
            setPreferredSize(new Dimension(this.total * 11 + 4, 14));
        }
        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            Theme.enableAA(g2);
            for (int i = 0; i < total; i++) {
                g2.setColor(i < available ? Theme.VIOLET_BRIGHT : new Color(0xD6, 0xD3, 0xE0));
                g2.fillOval(i * 11, 3, 7, 7);
            }
            g2.dispose();
        }
    }

    private static BufferedImage cachedAppIcon;
    private static boolean appIconAttempted = false;

    public static synchronized BufferedImage loadAppIcon() {
        if (!appIconAttempted) {
            appIconAttempted = true;
            try (InputStream in = ModernComponents.class.getResourceAsStream("/images/ridecircle-icon.png")) {
                if (in != null) {
                    cachedAppIcon = ImageIO.read(in);
                }
            } catch (Exception ignored) {
            }
        }
        return cachedAppIcon;
    }

    /**
     * Returns scaled window/taskbar icon variants from the bundled app icon resource.
     */
    public static List<Image> getAppIcons() {
        BufferedImage src = loadAppIcon();
        if (src == null) return List.of();
        int[] sizes = {16, 32, 64, 128, 256};
        List<Image> icons = new ArrayList<>(sizes.length);
        for (int s : sizes) {
            BufferedImage scaled = new BufferedImage(s, s, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = scaled.createGraphics();
            Theme.enableAA(g2);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g2.drawImage(src, 0, 0, s, s, null);
            g2.dispose();
            icons.add(scaled);
        }
        return icons;
    }

    /**
     * Crisp HiDPI-aware brand icon painted from the bundled app icon PNG.
     */
    public static class LogoIcon extends JPanel {
        private final int size;

        public LogoIcon(int size) {
            this.size = size;
            setOpaque(false);
            Dimension dim = new Dimension(size, size);
            setPreferredSize(dim);
            setMinimumSize(dim);
            setMaximumSize(dim);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            Theme.enableAA(g2);
            BufferedImage img = loadAppIcon();
            if (img != null) {
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g2.drawImage(img, 0, 0, size, size, null);
            } else {
                g2.setColor(Theme.VIOLET);
                g2.fill(new RoundRectangle2D.Double(0, 0, size, size, size * 0.28, size * 0.28));
            }
            g2.dispose();
        }
    }
}
