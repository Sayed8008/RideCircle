package com.ridecircle.ui.components;

import com.ridecircle.model.Ride;
import com.ridecircle.model.enums.VehicleType;
import com.ridecircle.ui.theme.Theme;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.QuadCurve2D;
import java.awt.geom.RoundRectangle2D;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Interactive Graphics2D campus route map showing all 9 areas, live route arc, and moving vehicle marker.
 */
public class LiveMapPanel extends ModernComponents.GlassCard {

    private final Map<String, double[]> areaCoords = new LinkedHashMap<>();
    private String pickup = "Ashulia";
    private String destination = "Farmgate";
    private VehicleType vehicleType = VehicleType.SEDAN;
    private String hoveredArea = null;
    private float progress = 0f;

    private final JLabel routeTitle = new JLabel("Ashulia -> Farmgate");
    private final JLabel routeSub = new JLabel("Sedan · Live");
    private final MapCanvas canvas = new MapCanvas();

    public LiveMapPanel() {
        super(20, false);
        setLayout(new BorderLayout(0, 10));
        setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));

        // Normalized [0..1] coordinates for campus, Mirpur, and Dhaka areas
        areaCoords.put("Ashulia",     new double[]{0.14, 0.16});
        areaCoords.put("Savar",       new double[]{0.14, 0.34});
        areaCoords.put("Uttara",      new double[]{0.78, 0.16});
        areaCoords.put("Pallabi",     new double[]{0.34, 0.24});
        areaCoords.put("Mirpur-12",   new double[]{0.44, 0.22});
        areaCoords.put("Mirpur-11",   new double[]{0.46, 0.30});
        areaCoords.put("BUBT Campus", new double[]{0.28, 0.36});
        areaCoords.put("Mirpur-2",    new double[]{0.34, 0.44});
        areaCoords.put("Mirpur-1",    new double[]{0.26, 0.50});
        areaCoords.put("Mirpur-10",   new double[]{0.46, 0.42});
        areaCoords.put("Mirpur",      new double[]{0.38, 0.42});
        areaCoords.put("Kazipara",    new double[]{0.48, 0.52});
        areaCoords.put("Shewrapara",  new double[]{0.50, 0.60});
        areaCoords.put("Gulshan",     new double[]{0.82, 0.44});
        areaCoords.put("Banani",      new double[]{0.76, 0.56});
        areaCoords.put("Mohammadpur", new double[]{0.32, 0.72});
        areaCoords.put("Farmgate",    new double[]{0.64, 0.68});
        areaCoords.put("Dhanmondi",   new double[]{0.54, 0.82});

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JLabel title = new JLabel("Live Route Map");
        title.setFont(Theme.bold(14));
        title.setForeground(Theme.TEXT);
        ModernComponents.PillBadge liveBadge = new ModernComponents.PillBadge("LIVE", Theme.EMERALD_BG, Theme.EMERALD);
        header.add(title, BorderLayout.WEST);
        header.add(liveBadge, BorderLayout.EAST);

        ModernComponents.GlassCard footer = new ModernComponents.GlassCard(14, false);
        footer.setLayout(new BorderLayout());
        footer.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        routeTitle.setFont(Theme.bold(13));
        routeTitle.setForeground(Theme.TEXT);
        routeSub.setFont(Theme.body(11));
        routeSub.setForeground(Theme.MUTED);
        JPanel footText = new JPanel(new BorderLayout(0, 2));
        footText.setOpaque(false);
        footText.add(routeTitle, BorderLayout.NORTH);
        footText.add(routeSub, BorderLayout.SOUTH);
        footer.add(footText, BorderLayout.WEST);
        footer.add(new ModernComponents.PillBadge("Active", Theme.EMERALD_BG, Theme.EMERALD), BorderLayout.EAST);

        add(header, BorderLayout.NORTH);
        add(canvas, BorderLayout.CENTER);
        add(footer, BorderLayout.SOUTH);

        Timer anim = new Timer(50, e -> {
            if (!isShowing()) return;
            progress += 0.014f;
            if (progress > 1f) progress = 0f;
            canvas.repaint();
        });
        anim.start();
    }

    public void showRide(Ride ride) {
        if (ride == null) return;
        this.pickup = ride.getPickupAreaName();
        this.destination = ride.getDestinationAreaName();
        this.vehicleType = ride.getVehicleType() != null ? ride.getVehicleType() : VehicleType.SEDAN;
        this.progress = 0f;
        routeTitle.setText(pickup + " -> " + destination);
        routeSub.setText(vehicleType.getLabel() + " · " + ride.getAvailableSeats() + " seat(s) left");
        canvas.repaint();
    }

    private class MapCanvas extends JPanel {
        MapCanvas() {
            setOpaque(false);
            addMouseMotionListener(new MouseAdapter() {
                @Override
                public void mouseMoved(MouseEvent e) {
                    String found = null;
                    int w = getWidth(), h = getHeight();
                    for (var entry : areaCoords.entrySet()) {
                        int x = (int) (entry.getValue()[0] * w);
                        int y = (int) (entry.getValue()[1] * h);
                        if (Point.distance(e.getX(), e.getY(), x, y) < 18) {
                            found = entry.getKey();
                            break;
                        }
                    }
                    if ((found == null && hoveredArea != null) || (found != null && !found.equals(hoveredArea))) {
                        hoveredArea = found;
                        repaint();
                    }
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            Graphics2D g2 = (Graphics2D) g.create();
            Theme.enableAA(g2);
            int w = getWidth(), h = getHeight();

            g2.setColor(new Color(0xFE, 0xFC, 0xFA));
            g2.fill(new RoundRectangle2D.Double(0, 0, w, h, 16, 16));
            g2.setColor(Theme.SUBTLE_BORDER);
            g2.draw(new RoundRectangle2D.Double(0.5, 0.5, w - 1, h - 1, 16, 16));

            // Decorative subtle road network
            g2.setColor(new Color(124, 58, 237, 26));
            g2.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 0, new float[]{4f, 4f}, 0));
            drawLink(g2, w, h, "Ashulia", "Savar");
            drawLink(g2, w, h, "Savar", "Mirpur");
            drawLink(g2, w, h, "Mirpur", "Uttara");
            drawLink(g2, w, h, "Uttara", "Gulshan");
            drawLink(g2, w, h, "Gulshan", "Banani");
            drawLink(g2, w, h, "Banani", "Farmgate");
            drawLink(g2, w, h, "Mirpur", "Mohammadpur");
            drawLink(g2, w, h, "Mohammadpur", "Dhanmondi");
            drawLink(g2, w, h, "Dhanmondi", "Farmgate");

            // Active curved route
            double[] p = areaCoords.getOrDefault(pickup, new double[]{0.2, 0.25});
            double[] d = areaCoords.getOrDefault(destination, new double[]{0.65, 0.65});
            double x1 = p[0] * w, y1 = p[1] * h;
            double x2 = d[0] * w, y2 = d[1] * h;
            double cx = (x1 + x2) / 2.0;
            double cy = Math.min(y1, y2) - 28;

            g2.setColor(Theme.VIOLET);
            g2.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g2.draw(new QuadCurve2D.Double(x1, y1, cx, cy, x2, y2));

            // Animated moving vehicle dot along quadratic Bezier
            double t = progress;
            double mx = (1 - t) * (1 - t) * x1 + 2 * (1 - t) * t * cx + t * t * x2;
            double my = (1 - t) * (1 - t) * y1 + 2 * (1 - t) * t * cy + t * t * y2;
            g2.setColor(Theme.vehicleFg(vehicleType));
            g2.fill(new Ellipse2D.Double(mx - 7, my - 7, 14, 14));
            g2.setColor(Color.WHITE);
            g2.setStroke(new BasicStroke(2f));
            g2.draw(new Ellipse2D.Double(mx - 7, my - 7, 14, 14));

            // Area pins & labels
            g2.setFont(Theme.bold(10));
            FontMetrics fm = g2.getFontMetrics();
            for (var entry : areaCoords.entrySet()) {
                String name = entry.getKey();
                double ax = entry.getValue()[0] * w;
                double ay = entry.getValue()[1] * h;
                boolean isPick = name.equals(pickup);
                boolean isDest = name.equals(destination);
                boolean isHov = name.equals(hoveredArea);

                double r = (isPick || isDest || isHov) ? 6.0 : 4.0;
                Color pinColor = isPick ? Theme.VIOLET : isDest ? Theme.GOLD_BRIGHT : (isHov ? Theme.VIOLET_BRIGHT : new Color(0xA0, 0x9C, 0xB5));
                g2.setColor(pinColor);
                g2.fill(new Ellipse2D.Double(ax - r, ay - r, r * 2, r * 2));

                g2.setColor((isPick || isDest || isHov) ? Theme.TEXT : Theme.MUTED);
                int tw = fm.stringWidth(name);
                g2.drawString(name, (int) (ax - tw / 2.0), (int) (ay - 9));
            }
            g2.dispose();
        }

        private void drawLink(Graphics2D g2, int w, int h, String a, String b) {
            double[] p1 = areaCoords.get(a);
            double[] p2 = areaCoords.get(b);
            if (p1 == null || p2 == null) return;
            Path2D path = new Path2D.Double();
            path.moveTo(p1[0] * w, p1[1] * h);
            path.lineTo(p2[0] * w, p2[1] * h);
            g2.draw(path);
        }
    }
}
