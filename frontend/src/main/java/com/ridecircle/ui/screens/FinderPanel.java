package com.ridecircle.ui.screens;

import com.ridecircle.model.Area;
import com.ridecircle.model.BookingRequest;
import com.ridecircle.model.Ride;
import com.ridecircle.model.User;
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
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Finder workspace: Rides | Bookings toggle, 5-vehicle filter chips, live timers, and LiveMapPanel.
 */
public class FinderPanel extends JPanel {

    private final AppContext ctx;
    private final Consumer<String> onToast;

    private boolean showBookings = false;
    private VehicleType selectedVehicle = null;
    private Integer selectedAreaId = null;

    private final ModernComponents.ModernButton ridesTab = new ModernComponents.ModernButton("Rides", ModernComponents.ButtonStyle.PRIMARY);
    private final ModernComponents.ModernButton bookingsTab = new ModernComponents.ModernButton("Bookings", ModernComponents.ButtonStyle.GHOST);

    private final ModernComponents.ModernTextField searchField = new ModernComponents.ModernTextField("Search route or host...");
    private final JComboBox<AreaOption> areaCombo = new JComboBox<>();
    private final JPanel vehicleChipRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 7, 0));
    private final JPanel feedPanel = new JPanel();
    private final LiveMapPanel mapPanel = new LiveMapPanel();

    private final List<TimerEntry> activeTimers = new ArrayList<>();
    private Timer countdownTimer;

    public FinderPanel(AppContext ctx, Consumer<String> onToast) {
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

        JLabel title = new JLabel("Finder");
        title.setFont(Theme.heading(20));
        title.setForeground(Theme.TEXT);

        JPanel seg = new JPanel(new GridLayout(1, 2, 6, 0));
        seg.setOpaque(false);
        ridesTab.addActionListener(e -> { showBookings = false; refresh(); });
        bookingsTab.addActionListener(e -> { showBookings = true; refresh(); });
        seg.add(ridesTab);
        seg.add(bookingsTab);

        top.add(title, BorderLayout.WEST);
        top.add(seg, BorderLayout.EAST);
        return top;
    }

    private JPanel buildBody() {
        JPanel split = new JPanel(new BorderLayout(16, 0));
        split.setOpaque(false);
        split.setBorder(BorderFactory.createEmptyBorder(4, 20, 18, 20));
        mapPanel.setPreferredSize(new Dimension(360, 0));

        JPanel leftCol = new JPanel(new BorderLayout(0, 10));
        leftCol.setOpaque(false);

        // Filter bar + vehicle chips
        JPanel filters = new JPanel();
        filters.setOpaque(false);
        filters.setLayout(new BoxLayout(filters, BoxLayout.Y_AXIS));

        ModernComponents.GlassCard areaBar = new ModernComponents.GlassCard(14, false);
        areaBar.setLayout(new FlowLayout(FlowLayout.LEFT, 8, 8));
        searchField.setPreferredSize(new Dimension(190, 34));
        searchField.addActionListener(e -> refresh());
        areaCombo.setFont(Theme.body(12));
        areaCombo.setPreferredSize(new Dimension(130, 32));
        ModernComponents.ModernButton searchBtn = new ModernComponents.ModernButton("Search", ModernComponents.ButtonStyle.PRIMARY);
        searchBtn.addActionListener(e -> {
            AreaOption opt = (AreaOption) areaCombo.getSelectedItem();
            selectedAreaId = opt != null ? opt.id : null;
            refresh();
        });
        ModernComponents.ModernButton resetBtn = new ModernComponents.ModernButton("Reset", ModernComponents.ButtonStyle.GHOST);
        resetBtn.addActionListener(e -> {
            searchField.setText("");
            selectedAreaId = null;
            selectedVehicle = null;
            if (areaCombo.getItemCount() > 0) areaCombo.setSelectedIndex(0);
            refresh();
        });
        areaBar.add(searchField);
        areaBar.add(areaCombo);
        areaBar.add(searchBtn);
        areaBar.add(resetBtn);

        vehicleChipRow.setOpaque(false);
        rebuildVehicleChips();

        filters.add(areaBar);
        filters.add(Box.createVerticalStrut(8));
        filters.add(vehicleChipRow);

        feedPanel.setOpaque(false);
        feedPanel.setLayout(new BoxLayout(feedPanel, BoxLayout.Y_AXIS));

        JScrollPane scroll = new JScrollPane(feedPanel);
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.setBorder(null);
        scroll.getVerticalScrollBar().setUI(new ModernComponents.ModernScrollBarUI());
        scroll.getVerticalScrollBar().setUnitIncrement(16);

        leftCol.add(filters, BorderLayout.NORTH);
        leftCol.add(scroll, BorderLayout.CENTER);

        split.add(leftCol, BorderLayout.CENTER);
        split.add(mapPanel, BorderLayout.EAST);
        return split;
    }

    private void rebuildVehicleChips() {
        vehicleChipRow.removeAll();
        vehicleChipRow.add(makeVehicleChip("All", null));
        for (VehicleType vt : VehicleType.values()) {
            vehicleChipRow.add(makeVehicleChip(vt.getLabel(), vt));
        }
        vehicleChipRow.revalidate();
        vehicleChipRow.repaint();
    }

    private ModernComponents.PillBadge makeVehicleChip(String label, VehicleType type) {
        boolean active = (type == null && selectedVehicle == null) || (type != null && type == selectedVehicle);
        Color bg = active ? (type == null ? Theme.VIOLET : Theme.vehicleFg(type)) : Color.WHITE;
        Color fg = active ? Color.WHITE : Theme.MUTED;
        ModernComponents.PillBadge chip = new ModernComponents.PillBadge(label, bg, fg);
        chip.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        chip.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                selectedVehicle = type;
                rebuildVehicleChips();
                refresh();
            }
        });
        return chip;
    }

    public void loadAreas() {
        areaCombo.removeAllItems();
        areaCombo.addItem(new AreaOption(null, "All Areas"));
        for (Area a : ctx.rideService.listAreas()) {
            areaCombo.addItem(new AreaOption(a.getAreaId(), a.getAreaName()));
        }
    }

    public void refresh() {
        if (areaCombo.getItemCount() == 0) loadAreas();
        activeTimers.clear();
        feedPanel.removeAll();

        ridesTab.setButtonStyle(showBookings ? ModernComponents.ButtonStyle.GHOST : ModernComponents.ButtonStyle.PRIMARY);
        bookingsTab.setButtonStyle(showBookings ? ModernComponents.ButtonStyle.PRIMARY : ModernComponents.ButtonStyle.GHOST);

        User user = ctx.getCurrentUser();
        if (user == null) return;

        if (!showBookings) {
            String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
            List<Ride> rides = ctx.rideService.searchLiveRides(selectedAreaId, selectedVehicle).stream()
                    .filter(r -> query.isEmpty()
                            || r.getPickupAreaName().toLowerCase().contains(query)
                            || r.getDestinationAreaName().toLowerCase().contains(query)
                            || r.getHostName().toLowerCase().contains(query))
                    .toList();
            List<BookingRequest> myLiveBookings = ctx.bookingService.getLiveFinderBookings(user.getUserId());
            if (rides.isEmpty()) {
                feedPanel.add(emptyState(selectedVehicle != null ? "No " + selectedVehicle.getLabel() + " rides live" : "No live rides right now"));
            } else {
                mapPanel.showRide(rides.get(0));
                for (Ride r : rides) {
                    feedPanel.add(buildRideCard(r, user, myLiveBookings));
                    feedPanel.add(Box.createVerticalStrut(10));
                }
            }
        } else {
            List<BookingRequest> bookings = ctx.bookingService.getLiveFinderBookings(user.getUserId());
            if (bookings.isEmpty()) {
                feedPanel.add(emptyState("No active bookings"));
            } else {
                for (BookingRequest b : bookings) {
                    feedPanel.add(buildBookingCard(b, user));
                    feedPanel.add(Box.createVerticalStrut(10));
                }
            }
        }

        feedPanel.revalidate();
        feedPanel.repaint();
    }

    private JPanel buildRideCard(Ride r, User user, List<BookingRequest> myLiveBookings) {
        ModernComponents.GlassCard card = new ModernComponents.GlassCard(16, true);
        card.setLayout(new BorderLayout(12, 0));
        card.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 84));
        card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        card.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                mapPanel.showRide(r);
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
        JLabel host = new JLabel(r.getHostName() + "  ★ " + String.format("%.1f", r.getHostRating()));
        host.setFont(Theme.bold(11));
        host.setForeground(Theme.AMBER);

        long sec = secondsUntil(r.getExpiresAt());
        ModernComponents.PillBadge timer = new ModernComponents.PillBadge(
                Theme.formatCountdown(sec), Theme.timerBg(sec), Theme.timerFg(sec));
        activeTimers.add(new TimerEntry(timer, r.getExpiresAt(), card));

        ModernComponents.SeatDots dots = new ModernComponents.SeatDots(r.getAvailableSeats(), r.getTotalSeats());
        JLabel seats = new JLabel(r.getAvailableSeats() + " left");
        seats.setFont(Theme.bold(11));
        seats.setForeground(Theme.MUTED);

        meta.add(host);
        meta.add(timer);
        meta.add(dots);
        meta.add(seats);
        info.add(route);
        info.add(meta);
        left.add(info);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        right.setOpaque(false);
        JLabel fare = new JLabel("৳" + r.getFare().intValue());
        fare.setFont(Theme.heading(15));
        fare.setForeground(Theme.TEXT);
        right.add(fare);

        BookingRequest existing = myLiveBookings.stream()
                .filter(b -> b.getRideId().equals(r.getRideId()))
                .findFirst()
                .orElse(null);

        if (r.getHostId().equals(user.getUserId())) {
            right.add(new ModernComponents.PillBadge("Your Ride", Theme.VIOLET_SOFT, Theme.VIOLET_DEEP));
        } else if (existing != null) {
            boolean isAccepted = existing.getStatus().name().equals("ACCEPTED");
            right.add(new ModernComponents.PillBadge(
                    isAccepted ? "Accepted" : "Requested",
                    isAccepted ? Theme.EMERALD_BG : Theme.AMBER_BG,
                    isAccepted ? Theme.EMERALD : Theme.AMBER));
        } else {
            int maxSeats = Math.max(1, r.getAvailableSeats());
            JSpinner seatSpin = new JSpinner(new SpinnerNumberModel(1, 1, maxSeats, 1));
            seatSpin.setPreferredSize(new Dimension(48, 30));

            ModernComponents.ModernButton reqBtn = new ModernComponents.ModernButton("Request", ModernComponents.ButtonStyle.PRIMARY);
            reqBtn.addActionListener(e -> {
                try {
                    int count = (Integer) seatSpin.getValue();
                    ctx.bookingService.requestSeats(r.getRideId(), user.getUserId(), count);
                    onToast.accept("Request sent! Host has 60s to respond");
                    refresh();
                } catch (Exception ex) {
                    onToast.accept(ex.getMessage());
                }
            });
            right.add(seatSpin);
            right.add(reqBtn);
        }

        card.add(left, BorderLayout.WEST);
        card.add(right, BorderLayout.EAST);
        return card;
    }

    private JPanel buildBookingCard(BookingRequest b, User user) {
        ModernComponents.GlassCard card = new ModernComponents.GlassCard(16, true);
        card.setLayout(new BorderLayout(12, 0));
        card.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, 80));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        left.setOpaque(false);
        left.add(new VehicleIcon(b.getVehicleType()));

        JPanel info = new JPanel(new GridLayout(2, 1, 0, 4));
        info.setOpaque(false);
        JLabel route = new JLabel(b.getPickupAreaName() + "  ->  " + b.getDestinationAreaName());
        route.setFont(Theme.bold(14));
        route.setForeground(Theme.TEXT);

        JPanel meta = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        meta.setOpaque(false);
        JLabel seats = new JLabel(b.getRequestedSeats() + " seat(s)");
        seats.setFont(Theme.bold(11));
        seats.setForeground(Theme.MUTED);
        meta.add(seats);

        LocalDateTime exp = b.getStatus().name().equals("PENDING") ? b.getExpiresAt() : b.getRideExpiresAt();
        if (exp != null) {
            long sec = secondsUntil(exp);
            ModernComponents.PillBadge timer = new ModernComponents.PillBadge(
                    Theme.formatCountdown(sec), Theme.timerBg(sec), Theme.timerFg(sec));
            activeTimers.add(new TimerEntry(timer, exp, card));
            meta.add(timer);
        }

        info.add(route);
        info.add(meta);
        left.add(info);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 6));
        right.setOpaque(false);
        right.add(new ModernComponents.PillBadge(b.getStatus().name(), Theme.statusBg(b.getStatus()), Theme.statusFg(b.getStatus())));

        ModernComponents.ModernButton cancelBtn = new ModernComponents.ModernButton("Cancel", ModernComponents.ButtonStyle.ROSE);
        cancelBtn.addActionListener(e -> {
            try {
                ctx.bookingService.cancelBooking(b.getRequestId(), user.getUserId());
                onToast.accept("Booking cancelled");
                refresh();
            } catch (Exception ex) {
                onToast.accept(ex.getMessage());
            }
        });
        right.add(cancelBtn);

        card.add(left, BorderLayout.WEST);
        card.add(right, BorderLayout.EAST);
        return card;
    }

    private JPanel emptyState(String message) {
        ModernComponents.GlassCard box = new ModernComponents.GlassCard(18, false);
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setBorder(BorderFactory.createEmptyBorder(26, 20, 26, 20));
        box.setMaximumSize(new Dimension(Integer.MAX_VALUE, 240));

        CompanionMascot m = new CompanionMascot(false);
        m.setSpeech(message);
        m.setAlignmentX(CENTER_ALIGNMENT);
        box.add(m);
        return box;
    }

    private void tickTimers() {
        boolean anyExpired = false;
        for (TimerEntry te : activeTimers) {
            long sec = secondsUntil(te.expiresAt);
            if (sec <= 0) {
                anyExpired = true;
            } else {
                te.badge.updateColors(Theme.formatCountdown(sec), Theme.timerBg(sec), Theme.timerFg(sec));
            }
        }
        if (anyExpired && isShowing()) {
            refresh();
        }
    }

    private long secondsUntil(LocalDateTime target) {
        if (target == null) return 0;
        return Math.max(0, Duration.between(LocalDateTime.now(), target).getSeconds());
    }

    private record TimerEntry(ModernComponents.PillBadge badge, LocalDateTime expiresAt, JPanel card) {
    }

    private record AreaOption(Integer id, String name) {
        @Override public String toString() { return name; }
    }
}
