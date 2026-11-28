package com.ridecircle.ui.screens;

import com.ridecircle.model.Area;
import com.ridecircle.model.BookingRequest;
import com.ridecircle.model.Ride;
import com.ridecircle.model.User;
import com.ridecircle.model.enums.BookingStatus;
import com.ridecircle.model.enums.VehicleType;
import com.ridecircle.ui.AppContext;
import com.ridecircle.ui.components.CompanionMascot;
import com.ridecircle.ui.components.LiveMapPanel;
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
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Host workspace: instant ride publishing (max 60 min), nested expandable request sub-tiles, and LiveMapPanel.
 */
public class HostPanel extends JPanel {

    private final AppContext ctx;
    private final Consumer<String> onToast;

    private final JPanel feedPanel = new JPanel();
    private final LiveMapPanel mapPanel = new LiveMapPanel();
    private final Set<Long> expandedRideIds = new HashSet<>();
    private final List<TimerEntry> activeTimers = new ArrayList<>();
    private final Timer countdownTimer;

    public HostPanel(AppContext ctx, Consumer<String> onToast) {
        this.ctx = ctx;
        this.onToast = onToast;

        setOpaque(false);
        setLayout(new BorderLayout());

        add(buildTopBar(), BorderLayout.NORTH);
        add(buildBody(), BorderLayout.CENTER);

        countdownTimer = new Timer(1000, e -> tickTimers());
        countdownTimer.start();
    }

    private JPanel buildTopBar() {
        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.setBorder(BorderFactory.createEmptyBorder(16, 22, 12, 22));

        JLabel title = new JLabel("Host");
        title.setFont(Theme.heading(20));
        title.setForeground(Theme.TEXT);

        ModernComponents.ModernButton pubBtn = new ModernComponents.ModernButton("+ Publish Ride", ModernComponents.ButtonStyle.GOLD);
        pubBtn.addActionListener(e -> openPublishDialog());

        top.add(title, BorderLayout.WEST);
        top.add(pubBtn, BorderLayout.EAST);
        return top;
    }

    private JPanel buildBody() {
        JPanel split = new JPanel(new BorderLayout(16, 0));
        split.setOpaque(false);
        split.setBorder(BorderFactory.createEmptyBorder(4, 20, 18, 20));
        mapPanel.setPreferredSize(new Dimension(360, 0));

        feedPanel.setOpaque(false);
        feedPanel.setLayout(new BoxLayout(feedPanel, BoxLayout.Y_AXIS));

        JScrollPane scroll = new JScrollPane(feedPanel);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUI(new ModernComponents.ModernScrollBarUI());
        scroll.getVerticalScrollBar().setUnitIncrement(16);

        split.add(scroll, BorderLayout.CENTER);
        split.add(mapPanel, BorderLayout.EAST);
        return split;
    }

    public void refresh() {
        activeTimers.clear();
        feedPanel.removeAll();
        User user = ctx.getCurrentUser();
        if (user == null) return;

        List<Ride> rides = ctx.rideService.getLiveHostRides(user.getUserId());
        if (rides.isEmpty()) {
            ModernComponents.GlassCard empty = new ModernComponents.GlassCard(18, false);
            empty.setLayout(new BoxLayout(empty, BoxLayout.Y_AXIS));
            empty.setBorder(BorderFactory.createEmptyBorder(26, 20, 26, 20));
            empty.setMaximumSize(new Dimension(Integer.MAX_VALUE, 240));
            CompanionMascot m = new CompanionMascot(false);
            m.setSpeech("Publish a ride!");
            m.setAlignmentX(CENTER_ALIGNMENT);
            empty.add(m);
            feedPanel.add(empty);
        } else {
            mapPanel.showRide(rides.get(0));
            for (Ride r : rides) {
                feedPanel.add(buildHostRideGroup(r, user));
                feedPanel.add(Box.createVerticalStrut(12));
            }
        }

        feedPanel.revalidate();
        feedPanel.repaint();
    }

    private JPanel buildHostRideGroup(Ride r, User user) {
        List<BookingRequest> requests = ctx.bookingService.getLiveRequestsForRide(r.getRideId());
        boolean expanded = expandedRideIds.contains(r.getRideId()) || (!requests.isEmpty() && expandedRideIds.isEmpty());
        if (expanded) expandedRideIds.add(r.getRideId());

        JPanel group = new JPanel();
        group.setOpaque(false);
        group.setLayout(new BoxLayout(group, BoxLayout.Y_AXIS));

        ModernComponents.GlassCard card = new ModernComponents.GlassCard(16, true);
        card.setLayout(new BorderLayout(12, 0));
        card.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 84));
        card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        card.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                mapPanel.showRide(r);
                if (expandedRideIds.contains(r.getRideId())) expandedRideIds.remove(r.getRideId());
                else expandedRideIds.add(r.getRideId());
                refresh();
            }
        });

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        left.setOpaque(false);
        left.add(new VehicleIcon(r.getVehicleType()));

        JPanel info = new JPanel(new GridLayout(2, 1, 0, 4));
        info.setOpaque(false);
        ModernComponents.RouteTitle route = new ModernComponents.RouteTitle(r.getPickupAreaName(), r.getDestinationAreaName());

        JPanel meta = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        meta.setOpaque(false);
        long sec = secondsUntil(r.getExpiresAt());
        ModernComponents.PillBadge timer = new ModernComponents.PillBadge(
                Theme.formatCountdown(sec), Theme.timerBg(sec), Theme.timerFg(sec));
        activeTimers.add(new TimerEntry(timer, r.getExpiresAt()));

        ModernComponents.SeatDots dots = new ModernComponents.SeatDots(r.getAvailableSeats(), r.getTotalSeats());
        JLabel seats = new JLabel(r.getAvailableSeats() + "/" + r.getTotalSeats() + " seats");
        seats.setFont(Theme.bold(11));
        seats.setForeground(Theme.MUTED);

        meta.add(timer);
        meta.add(dots);
        meta.add(seats);
        info.add(route);
        info.add(meta);
        left.add(info);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 7, 6));
        right.setOpaque(false);
        JLabel fare = new JLabel("৳" + r.getFare().intValue());
        fare.setFont(Theme.heading(15));

        if (!requests.isEmpty()) {
            String reqLbl = requests.size() + (requests.size() == 1 ? " Req ▾" : " Reqs ▾");
            right.add(new ModernComponents.PillBadge(reqLbl, Theme.AMBER_BG, Theme.AMBER));
        }

        ModernComponents.ModernButton doneBtn = new ModernComponents.ModernButton("Done", ModernComponents.ButtonStyle.GHOST);
        doneBtn.addActionListener(e -> {
            try {
                ctx.rideService.completeRide(r.getRideId(), user.getUserId());
                onToast.accept("Ride completed & archived");
                refresh();
            } catch (Exception ex) {
                onToast.accept(ex.getMessage());
            }
        });

        ModernComponents.ModernButton revokeBtn = new ModernComponents.ModernButton("Revoke", ModernComponents.ButtonStyle.ROSE);
        revokeBtn.addActionListener(e -> {
            try {
                ctx.rideService.revokeRide(r.getRideId(), user.getUserId());
                onToast.accept("Ride revoked");
                refresh();
            } catch (Exception ex) {
                onToast.accept(ex.getMessage());
            }
        });

        right.add(fare);
        right.add(doneBtn);
        right.add(revokeBtn);

        card.add(left, BorderLayout.WEST);
        card.add(right, BorderLayout.EAST);
        group.add(card);

        // Nested expandable request sub-tiles
        if (expanded && !requests.isEmpty()) {
            JPanel drawer = new JPanel();
            drawer.setOpaque(false);
            drawer.setLayout(new BoxLayout(drawer, BoxLayout.Y_AXIS));
            drawer.setBorder(BorderFactory.createEmptyBorder(6, 18, 0, 12));
            for (BookingRequest b : requests) {
                drawer.add(buildRequestSubTile(b, user));
                drawer.add(Box.createVerticalStrut(6));
            }
            group.add(drawer);
        }

        return group;
    }

    private JPanel buildRequestSubTile(BookingRequest b, User user) {
        ModernComponents.GlassCard sub = new ModernComponents.GlassCard(12, false);
        sub.setLayout(new BorderLayout(10, 0));
        sub.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        sub.setMaximumSize(new Dimension(Integer.MAX_VALUE, 56));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        left.setOpaque(false);
        JLabel name = new JLabel(b.getFinderName() + "  ★ " + String.format("%.1f", b.getFinderRating()));
        name.setFont(Theme.bold(12));
        name.setForeground(Theme.TEXT);

        JLabel seats = new JLabel("· " + b.getRequestedSeats() + " seat(s)");
        seats.setFont(Theme.body(11));
        seats.setForeground(Theme.MUTED);
        left.add(name);
        left.add(seats);

        if (b.getStatus() == BookingStatus.PENDING && b.getExpiresAt() != null) {
            long sec = secondsUntil(b.getExpiresAt());
            ModernComponents.PillBadge timer = new ModernComponents.PillBadge(
                    Theme.formatCountdown(sec), Theme.timerBg(sec), Theme.timerFg(sec));
            activeTimers.add(new TimerEntry(timer, b.getExpiresAt()));
            left.add(timer);
        }

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        right.setOpaque(false);
        if (b.getStatus() == BookingStatus.PENDING) {
            ModernComponents.ModernButton acc = new ModernComponents.ModernButton("Accept", ModernComponents.ButtonStyle.EMERALD);
            acc.addActionListener(e -> {
                try {
                    ctx.bookingService.acceptRequest(b.getRequestId(), user.getUserId());
                    onToast.accept("Accepted " + b.getRequestedSeats() + " seat(s)");
                    refresh();
                } catch (Exception ex) {
                    onToast.accept(ex.getMessage());
                }
            });
            ModernComponents.ModernButton rej = new ModernComponents.ModernButton("Reject", ModernComponents.ButtonStyle.ROSE);
            rej.addActionListener(e -> {
                try {
                    ctx.bookingService.rejectRequest(b.getRequestId(), user.getUserId());
                    onToast.accept("Request rejected");
                    refresh();
                } catch (Exception ex) {
                    onToast.accept(ex.getMessage());
                }
            });
            right.add(acc);
            right.add(rej);
        } else {
            right.add(new ModernComponents.PillBadge("ACCEPTED", Theme.EMERALD_BG, Theme.EMERALD));
        }

        sub.add(left, BorderLayout.WEST);
        sub.add(right, BorderLayout.EAST);
        return sub;
    }

    private void openPublishDialog() {
        JFrame owner = (JFrame) SwingUtilities.getWindowAncestor(this);
        JDialog dlg = new JDialog(owner, "Publish Ride", true);
        dlg.setSize(420, 340);
        dlg.setLocationRelativeTo(owner);

        JPanel body = new JPanel();
        body.setBackground(Theme.CANVAS_MID);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));

        List<Area> areas = ctx.rideService.listAreas();
        JComboBox<AreaItem> pickupBox = new JComboBox<>();
        JComboBox<AreaItem> destBox = new JComboBox<>();
        for (Area a : areas) {
            pickupBox.addItem(new AreaItem(a.getAreaId(), a.getAreaName()));
            destBox.addItem(new AreaItem(a.getAreaId(), a.getAreaName()));
        }
        if (destBox.getItemCount() > 1) destBox.setSelectedIndex(1);

        JComboBox<VehicleType> vehicleBox = new JComboBox<>(VehicleType.values());
        JComboBox<Integer> durationBox = new JComboBox<>(new Integer[]{15, 20, 30, 45, 60});
        durationBox.setSelectedItem(30);
        JSpinner seatsSpin = new JSpinner(new SpinnerNumberModel(3, 1, 12, 1));
        JSpinner fareSpin = new JSpinner(new SpinnerNumberModel(150, 0, 2000, 10));

        JPanel grid = new JPanel(new GridLayout(3, 2, 10, 10));
        grid.setOpaque(false);
        grid.add(labeled("Pickup", pickupBox));
        grid.add(labeled("Destination", destBox));
        grid.add(labeled("Vehicle", vehicleBox));
        grid.add(labeled("Active (Max 60m)", durationBox));
        grid.add(labeled("Seats", seatsSpin));
        grid.add(labeled("Fare (৳)", fareSpin));

        ModernComponents.ModernButton pub = new ModernComponents.ModernButton("Publish Live Ride", ModernComponents.ButtonStyle.PRIMARY);
        pub.setAlignmentX(CENTER_ALIGNMENT);
        pub.addActionListener(e -> {
            try {
                AreaItem p = (AreaItem) pickupBox.getSelectedItem();
                AreaItem d = (AreaItem) destBox.getSelectedItem();
                ctx.rideService.publishRide(
                        ctx.getCurrentUser().getUserId(),
                        p.id, d.id,
                        (VehicleType) vehicleBox.getSelectedItem(),
                        (Integer) durationBox.getSelectedItem(),
                        (Integer) seatsSpin.getValue(),
                        BigDecimal.valueOf(((Number) fareSpin.getValue()).doubleValue())
                );
                dlg.dispose();
                onToast.accept("Ride published live!");
                refresh();
            } catch (Exception ex) {
                onToast.accept(ex.getMessage());
            }
        });

        body.add(grid);
        body.add(Box.createVerticalStrut(18));
        body.add(pub);
        dlg.setContentPane(body);
        dlg.setVisible(true);
    }

    private JPanel labeled(String title, java.awt.Component comp) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        JLabel l = new JLabel(title);
        l.setFont(Theme.bold(11));
        l.setForeground(Theme.MUTED);
        p.add(l, BorderLayout.NORTH);
        p.add(comp, BorderLayout.CENTER);
        return p;
    }

    private void tickTimers() {
        boolean anyExpired = false;
        for (TimerEntry te : activeTimers) {
            long sec = secondsUntil(te.expiresAt);
            if (sec <= 0) anyExpired = true;
            else te.badge.updateColors(Theme.formatCountdown(sec), Theme.timerBg(sec), Theme.timerFg(sec));
        }
        if (anyExpired && isShowing()) refresh();
    }

    private long secondsUntil(LocalDateTime target) {
        if (target == null) return 0;
        return Math.max(0, Duration.between(LocalDateTime.now(), target).getSeconds());
    }

    private record TimerEntry(ModernComponents.PillBadge badge, LocalDateTime expiresAt) {
    }

    private record AreaItem(Integer id, String name) {
        @Override public String toString() { return name; }
    }
}
