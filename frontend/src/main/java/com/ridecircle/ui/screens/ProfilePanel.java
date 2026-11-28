package com.ridecircle.ui.screens;

import com.ridecircle.model.BookingRequest;
import com.ridecircle.model.Ride;
import com.ridecircle.model.User;
import com.ridecircle.ui.AppContext;
import com.ridecircle.ui.components.CompanionMascot;
import com.ridecircle.ui.components.ModernComponents;
import com.ridecircle.ui.components.VehicleIcon;
import com.ridecircle.ui.theme.Theme;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Profile & Ride History/Archive screen (dates & ratings live here only).
 */
public class ProfilePanel extends JPanel {

    private static final DateTimeFormatter ARCHIVE_FMT = DateTimeFormatter.ofPattern("MMM dd, yyyy · hh:mm a");

    private final AppContext ctx;
    private final Consumer<String> onToast;
    private final JPanel content = new JPanel();

    public ProfilePanel(AppContext ctx, Consumer<String> onToast) {
        this.ctx = ctx;
        this.onToast = onToast;

        setOpaque(false);
        setLayout(new BorderLayout());

        content.setOpaque(false);
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.setBorder(BorderFactory.createEmptyBorder(18, 22, 22, 22));

        JScrollPane scroll = new JScrollPane(content);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUI(new ModernComponents.ModernScrollBarUI());
        scroll.getVerticalScrollBar().setUnitIncrement(16);

        add(buildTopBar(), BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);
    }

    private JPanel buildTopBar() {
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.setBorder(BorderFactory.createEmptyBorder(16, 22, 12, 22));
        JLabel title = new JLabel("Profile");
        title.setFont(Theme.heading(20));
        title.setForeground(Theme.TEXT);
        top.add(title, BorderLayout.WEST);
        top.add(new ModernComponents.PillBadge("Verified Student", Theme.EMERALD_BG, Theme.EMERALD), BorderLayout.EAST);
        return top;
    }

    public void refresh() {
        content.removeAll();
        User user = ctx.getCurrentUser();
        if (user == null) return;

        double avg = ctx.ratingService.averageForUser(user.getUserId());
        int totalRatings = ctx.ratingService.countForUser(user.getUserId());
        Map<Integer, Integer> breakdown = ctx.ratingService.breakdownForUser(user.getUserId());
        List<BookingRequest> finderHistory = ctx.bookingService.getFinderHistory(user.getUserId());
        List<Ride> hostHistory = ctx.rideService.getHostHistory(user.getUserId());
        int totalRides = finderHistory.size() + hostHistory.size();

        JPanel topGrid = new JPanel(new GridLayout(1, 2, 16, 0));
        topGrid.setOpaque(false);
        topGrid.setMaximumSize(new Dimension(Integer.MAX_VALUE, 230));

        // Left: Student summary card
        ModernComponents.GlassCard heroCard = new ModernComponents.GlassCard(20, false);
        heroCard.setLayout(new BoxLayout(heroCard, BoxLayout.Y_AXIS));
        heroCard.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        CompanionMascot avatar = new CompanionMascot(true);
        avatar.setPreferredSize(new Dimension(56, 56));
        avatar.setMaximumSize(new Dimension(56, 56));
        avatar.setAlignmentX(CENTER_ALIGNMENT);

        JLabel nameLbl = new JLabel(user.getName());
        nameLbl.setFont(Theme.heading(18));
        nameLbl.setForeground(Theme.TEXT);
        nameLbl.setAlignmentX(CENTER_ALIGNMENT);

        JLabel metaLbl = new JLabel("ID: " + user.getStudentId() + " · " + user.getEmail());
        metaLbl.setFont(Theme.body(12));
        metaLbl.setForeground(Theme.MUTED);
        metaLbl.setAlignmentX(CENTER_ALIGNMENT);

        JPanel stats = new JPanel(new GridLayout(1, 3, 10, 0));
        stats.setOpaque(false);
        stats.setMaximumSize(new Dimension(Integer.MAX_VALUE, 64));
        stats.add(statBox(String.format("★ %.1f", avg), "Rating", Theme.AMBER));
        stats.add(statBox(String.valueOf(totalRides), "Archived", Theme.VIOLET_DEEP));
        stats.add(statBox(String.valueOf(totalRatings), "Reviews", Theme.EMERALD));

        heroCard.add(avatar);
        heroCard.add(Box.createVerticalStrut(8));
        heroCard.add(nameLbl);
        heroCard.add(Box.createVerticalStrut(3));
        heroCard.add(metaLbl);
        heroCard.add(Box.createVerticalStrut(14));
        heroCard.add(stats);

        // Right: Rating Breakdown
        ModernComponents.GlassCard ratingCard = new ModernComponents.GlassCard(20, false);
        ratingCard.setLayout(new BoxLayout(ratingCard, BoxLayout.Y_AXIS));
        ratingCard.setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));
        JLabel rTitle = new JLabel("Rating Breakdown");
        rTitle.setFont(Theme.bold(15));
        rTitle.setForeground(Theme.TEXT);
        ratingCard.add(rTitle);
        ratingCard.add(Box.createVerticalStrut(14));
        int maxCount = Math.max(1, totalRatings);
        for (int star = 5; star >= 3; star--) {
            int cnt = breakdown.getOrDefault(star, 0);
            ratingCard.add(barRow(star + " ★", cnt, maxCount));
            ratingCard.add(Box.createVerticalStrut(10));
        }

        topGrid.add(heroCard);
        topGrid.add(ratingCard);
        content.add(topGrid);
        content.add(Box.createVerticalStrut(18));

        JLabel histTitle = new JLabel("Ride History & Archive");
        histTitle.setFont(Theme.bold(15));
        histTitle.setForeground(Theme.TEXT);
        histTitle.setAlignmentX(LEFT_ALIGNMENT);
        content.add(histTitle);
        content.add(Box.createVerticalStrut(10));

        if (finderHistory.isEmpty() && hostHistory.isEmpty()) {
            JLabel empty = new JLabel("No completed or expired rides yet.");
            empty.setFont(Theme.body(13));
            empty.setForeground(Theme.MUTED);
            content.add(empty);
        } else {
            for (BookingRequest b : finderHistory) {
                content.add(bookingArchiveCard(b, user.getUserId()));
                content.add(Box.createVerticalStrut(10));
            }
            for (Ride r : hostHistory) {
                content.add(hostArchiveCard(r));
                content.add(Box.createVerticalStrut(10));
            }
        }

        content.revalidate();
        content.repaint();
    }

    private JPanel statBox(String val, String lbl, Color color) {
        ModernComponents.GlassCard box = new ModernComponents.GlassCard(12, false);
        box.setLayout(new BorderLayout(0, 2));
        box.setBorder(BorderFactory.createEmptyBorder(10, 8, 10, 8));
        JLabel v = new JLabel(val, JLabel.CENTER);
        v.setFont(Theme.heading(16));
        v.setForeground(color);
        JLabel l = new JLabel(lbl, JLabel.CENTER);
        l.setFont(Theme.bold(10));
        l.setForeground(Theme.MUTED);
        box.add(v, BorderLayout.CENTER);
        box.add(l, BorderLayout.SOUTH);
        return box;
    }

    private JPanel barRow(String label, int count, int total) {
        JPanel row = new JPanel(new BorderLayout(10, 0));
        row.setOpaque(false);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
        JLabel l = new JLabel(label);
        l.setFont(Theme.bold(12));
        l.setForeground(Theme.TEXT_SECONDARY);
        JLabel c = new JLabel(String.valueOf(count));
        c.setFont(Theme.bold(12));
        c.setForeground(Theme.MUTED);

        JPanel bar = new JPanel() {
            @Override
            protected void paintComponent(java.awt.Graphics g) {
                java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
                Theme.enableAA(g2);
                g2.setColor(Theme.VIOLET_SOFT);
                g2.fillRoundRect(0, 6, getWidth(), 8, 8, 8);
                int fw = (int) (getWidth() * (count / (double) total));
                if (fw > 0) {
                    g2.setColor(Theme.VIOLET);
                    g2.fillRoundRect(0, 6, fw, 8, 8, 8);
                }
                g2.dispose();
            }
        };
        bar.setOpaque(false);
        row.add(l, BorderLayout.WEST);
        row.add(bar, BorderLayout.CENTER);
        row.add(c, BorderLayout.EAST);
        return row;
    }

    private JPanel bookingArchiveCard(BookingRequest b, Long userId) {
        ModernComponents.GlassCard card = new ModernComponents.GlassCard(16, true);
        card.setLayout(new BorderLayout(14, 0));
        card.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 76));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        left.setOpaque(false);
        left.add(new VehicleIcon(b.getVehicleType()));

        JPanel info = new JPanel(new GridLayout(2, 1, 0, 3));
        info.setOpaque(false);
        JLabel route = new JLabel(b.getPickupAreaName() + "  ->  " + b.getDestinationAreaName());
        route.setFont(Theme.bold(14));
        route.setForeground(Theme.TEXT);
        String dateStr = b.getCreatedAt() != null ? b.getCreatedAt().format(ARCHIVE_FMT) : "";
        JLabel meta = new JLabel(b.getRequestedSeats() + " seat(s) · " + dateStr);
        meta.setFont(Theme.body(11));
        meta.setForeground(Theme.MUTED);
        info.add(route);
        info.add(meta);
        left.add(info);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        right.setOpaque(false);
        JLabel fare = new JLabel("৳" + b.getFare().intValue());
        fare.setFont(Theme.heading(15));
        right.add(fare);
        right.add(new ModernComponents.PillBadge(b.getStatus().name(), Theme.statusBg(b.getStatus()), Theme.statusFg(b.getStatus())));

        if (!ctx.ratingService.hasRated(b.getRideId(), userId)) {
            ModernComponents.ModernButton rateBtn = new ModernComponents.ModernButton("★ Rate", ModernComponents.ButtonStyle.GOLD);
            rateBtn.addActionListener(e -> openRateDialog(b.getRideId(), b.getPickupAreaName() + " -> " + b.getDestinationAreaName()));
            right.add(rateBtn);
        }

        card.add(left, BorderLayout.WEST);
        card.add(right, BorderLayout.EAST);
        return card;
    }

    private JPanel hostArchiveCard(Ride r) {
        ModernComponents.GlassCard card = new ModernComponents.GlassCard(16, true);
        card.setLayout(new BorderLayout(14, 0));
        card.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 76));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        left.setOpaque(false);
        left.add(new VehicleIcon(r.getVehicleType()));

        JPanel info = new JPanel(new GridLayout(2, 1, 0, 3));
        info.setOpaque(false);
        JLabel route = new JLabel(r.getPickupAreaName() + "  ->  " + r.getDestinationAreaName());
        route.setFont(Theme.bold(14));
        route.setForeground(Theme.TEXT);
        String dateStr = r.getCreatedAt() != null ? r.getCreatedAt().format(ARCHIVE_FMT) : "";
        JLabel meta = new JLabel("Host · " + dateStr);
        meta.setFont(Theme.body(11));
        meta.setForeground(Theme.MUTED);
        info.add(route);
        info.add(meta);
        left.add(info);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        right.setOpaque(false);
        JLabel fare = new JLabel("৳" + r.getFare().intValue());
        fare.setFont(Theme.heading(15));
        right.add(fare);
        right.add(new ModernComponents.PillBadge(r.getStatus().name(), Theme.statusBg(r.getStatus()), Theme.statusFg(r.getStatus())));

        card.add(left, BorderLayout.WEST);
        card.add(right, BorderLayout.EAST);
        return card;
    }

    private void openRateDialog(Long rideId, String routeLabel) {
        JFrame owner = (JFrame) SwingUtilities.getWindowAncestor(this);
        JDialog dlg = new JDialog(owner, "Rate Ride", true);
        dlg.setSize(340, 220);
        dlg.setLocationRelativeTo(owner);

        JPanel body = new JPanel();
        body.setBackground(Theme.CANVAS_MID);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));

        JLabel title = new JLabel(routeLabel);
        title.setFont(Theme.bold(14));
        title.setAlignmentX(CENTER_ALIGNMENT);

        JComboBox<Integer> stars = new JComboBox<>(new Integer[]{5, 4, 3, 2, 1});
        JComboBox<String> tags = new JComboBox<>(new String[]{"Punctual", "Friendly", "Safe", "Clean"});

        ModernComponents.ModernButton submit = new ModernComponents.ModernButton("Submit Rating", ModernComponents.ButtonStyle.PRIMARY);
        submit.setAlignmentX(CENTER_ALIGNMENT);
        submit.addActionListener(e -> {
            try {
                ctx.ratingService.submitRating(rideId, ctx.getCurrentUser().getUserId(),
                        (Integer) stars.getSelectedItem(), (String) tags.getSelectedItem());
                dlg.dispose();
                onToast.accept("Rating submitted!");
                refresh();
            } catch (Exception ex) {
                onToast.accept(ex.getMessage());
            }
        });

        body.add(title);
        body.add(Box.createVerticalStrut(12));
        body.add(stars);
        body.add(Box.createVerticalStrut(8));
        body.add(tags);
        body.add(Box.createVerticalStrut(14));
        body.add(submit);

        dlg.setContentPane(body);
        dlg.setVisible(true);
    }
}
