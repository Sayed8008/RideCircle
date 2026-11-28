package com.ridecircle.ui;

import com.ridecircle.model.User;
import com.ridecircle.model.enums.Role;
import com.ridecircle.ui.components.AmbientPanel;
import com.ridecircle.ui.components.CompanionMascot;
import com.ridecircle.ui.components.ModernComponents;
import com.ridecircle.ui.screens.AuthPanel;
import com.ridecircle.ui.screens.FinderPanel;
import com.ridecircle.ui.screens.HostPanel;
import com.ridecircle.ui.screens.ProfilePanel;
import com.ridecircle.ui.theme.Theme;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/**
 * Main desktop window with AmbientPanel, CardLayout, 3 short sidebar menus (Finder, Host, Profile), and ToastBanner.
 */
public class MainFrame extends JFrame {

    private final AppContext ctx;
    private final CardLayout rootCards = new CardLayout();
    private final JPanel rootContainer = new JPanel(rootCards);

    private final CardLayout shellCards = new CardLayout();
    private final JPanel shellContent = new JPanel(shellCards);

    private final AuthPanel authPanel;
    private final FinderPanel finderPanel;
    private final HostPanel hostPanel;
    private final ProfilePanel profilePanel;

    private final JLabel userNameLbl = new JLabel("Student");
    private final JLabel userRoleLbl = new JLabel("FINDER");
    private final ModernComponents.PillBadge navFinder = new ModernComponents.PillBadge("Finder", Theme.GLASS_STRONG, Theme.VIOLET_DEEP);
    private final ModernComponents.PillBadge navHost = new ModernComponents.PillBadge("Host", Color.WHITE, Theme.MUTED);
    private final ModernComponents.PillBadge navProfile = new ModernComponents.PillBadge("Profile", Color.WHITE, Theme.MUTED);

    private final ModernComponents.PillBadge toastBanner = new ModernComponents.PillBadge("", Color.WHITE, Theme.TEXT);
    private Timer toastTimer;

    public MainFrame(AppContext ctx) {
        super("RideCircle Desktop");
        this.ctx = ctx;

        var icons = ModernComponents.getAppIcons();
        if (!icons.isEmpty()) {
            setIconImages(icons);
        }

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1220, 750);
        setMinimumSize(new Dimension(980, 640));
        setLocationRelativeTo(null);

        AmbientPanel bg = new AmbientPanel();
        bg.setLayout(new BorderLayout());

        rootContainer.setOpaque(false);
        this.authPanel = new AuthPanel(ctx, this::onLoginSuccess, this::showToast);
        this.finderPanel = new FinderPanel(ctx, this::showToast);
        this.hostPanel = new HostPanel(ctx, this::showToast);
        this.profilePanel = new ProfilePanel(ctx, this::showToast);

        rootContainer.add(authPanel, "AUTH");
        rootContainer.add(buildAppShell(), "APP");
        rootContainer.add(buildDbErrorPanel(), "DB_ERROR");

        JLayeredPane layered = getLayeredPane();
        toastBanner.setVisible(false);
        layered.add(toastBanner, JLayeredPane.POPUP_LAYER);

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                positionToast();
            }
        });

        bg.add(rootContainer, BorderLayout.CENTER);
        setContentPane(bg);

        tryInitDatabase();
    }

    private void tryInitDatabase() {
        try {
            ctx.db.testConnection();
            ctx.db.initializeSchemaAndSeed();
            rootCards.show(rootContainer, "AUTH");
        } catch (Exception ex) {
            rootCards.show(rootContainer, "DB_ERROR");
            showToast("MySQL not reachable on port 3307");
        }
    }

    private JPanel buildDbErrorPanel() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setOpaque(false);
        ModernComponents.GlassCard card = new ModernComponents.GlassCard(20, false);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createEmptyBorder(28, 34, 28, 34));

        CompanionMascot m = new CompanionMascot(false);
        m.setSpeech("Start MySQL Docker!");
        m.setAlignmentX(CENTER_ALIGNMENT);

        ModernComponents.ModernButton retry = new ModernComponents.ModernButton("Retry Connection", ModernComponents.ButtonStyle.PRIMARY);
        retry.setAlignmentX(CENTER_ALIGNMENT);
        retry.addActionListener(e -> tryInitDatabase());

        card.add(m);
        card.add(Box.createVerticalStrut(14));
        card.add(retry);
        p.add(card);
        return p;
    }

    private JPanel buildAppShell() {
        JPanel shell = new JPanel(new BorderLayout());
        shell.setOpaque(false);

        // Slim Glass Sidebar
        ModernComponents.GlassCard sidebar = new ModernComponents.GlassCard(0, false);
        sidebar.setPreferredSize(new Dimension(216, 0));
        sidebar.setLayout(new BorderLayout());
        sidebar.setBorder(BorderFactory.createEmptyBorder(20, 14, 18, 14));

        JPanel top = new JPanel();
        top.setOpaque(false);
        top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));

        JPanel brand = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        brand.setOpaque(false);
        ModernComponents.LogoIcon logo = new ModernComponents.LogoIcon(30);
        JLabel appTitle = new JLabel("RideCircle");
        appTitle.setFont(Theme.heading(17));
        appTitle.setForeground(Theme.TEXT);
        brand.add(logo);
        brand.add(appTitle);

        ModernComponents.GlassCard userPill = new ModernComponents.GlassCard(14, true);
        userPill.setLayout(new FlowLayout(FlowLayout.LEFT, 10, 8));
        userPill.setMaximumSize(new Dimension(Integer.MAX_VALUE, 56));
        userPill.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        userPill.add(new CompanionMascot(true));
        JPanel userMeta = new JPanel(new GridLayout(2, 1));
        userMeta.setOpaque(false);
        userNameLbl.setFont(Theme.bold(12));
        userNameLbl.setForeground(Theme.TEXT);
        userRoleLbl.setFont(Theme.bold(10));
        userRoleLbl.setForeground(Theme.VIOLET);
        userMeta.add(userNameLbl);
        userMeta.add(userRoleLbl);
        userPill.add(userMeta);
        userPill.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { switchShell("PROFILE"); }
        });

        JPanel navList = new JPanel(new GridLayout(3, 1, 0, 8));
        navList.setOpaque(false);
        navList.setMaximumSize(new Dimension(Integer.MAX_VALUE, 120));
        styleNav(navFinder, "FINDER");
        styleNav(navHost, "HOST");
        styleNav(navProfile, "PROFILE");
        navList.add(navFinder);
        navList.add(navHost);
        navList.add(navProfile);

        top.add(brand);
        top.add(Box.createVerticalStrut(16));
        top.add(userPill);
        top.add(Box.createVerticalStrut(16));
        top.add(navList);

        ModernComponents.ModernButton logoutBtn = new ModernComponents.ModernButton("Logout", ModernComponents.ButtonStyle.GHOST);
        logoutBtn.addActionListener(e -> {
            ctx.setCurrentUser(null);
            rootCards.show(rootContainer, "AUTH");
        });

        sidebar.add(top, BorderLayout.NORTH);
        sidebar.add(logoutBtn, BorderLayout.SOUTH);

        shellContent.setOpaque(false);
        shellContent.add(finderPanel, "FINDER");
        shellContent.add(hostPanel, "HOST");
        shellContent.add(profilePanel, "PROFILE");

        shell.add(sidebar, BorderLayout.WEST);
        shell.add(shellContent, BorderLayout.CENTER);
        return shell;
    }

    private void styleNav(ModernComponents.PillBadge badge, String target) {
        badge.setFont(Theme.bold(13));
        badge.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        badge.addMouseListener(new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { switchShell(target); }
        });
    }

    private void onLoginSuccess(User user) {
        ctx.setCurrentUser(user);
        userNameLbl.setText(user.getName());
        userRoleLbl.setText("MEMBER");
        rootCards.show(rootContainer, "APP");
        switchShell("FINDER");
        showToast("Welcome, " + user.getName() + "!");
    }

    private void switchShell(String screen) {
        navFinder.updateColors("Finder", "FINDER".equals(screen) ? Theme.VIOLET_SOFT : Color.WHITE, "FINDER".equals(screen) ? Theme.VIOLET_DEEP : Theme.MUTED);
        navHost.updateColors("Host", "HOST".equals(screen) ? Theme.VIOLET_SOFT : Color.WHITE, "HOST".equals(screen) ? Theme.VIOLET_DEEP : Theme.MUTED);
        navProfile.updateColors("Profile", "PROFILE".equals(screen) ? Theme.VIOLET_SOFT : Color.WHITE, "PROFILE".equals(screen) ? Theme.VIOLET_DEEP : Theme.MUTED);

        switch (screen) {
            case "FINDER" -> finderPanel.refresh();
            case "HOST" -> hostPanel.refresh();
            case "PROFILE" -> profilePanel.refresh();
        }
        shellCards.show(shellContent, screen);
    }

    public void showToast(String message) {
        toastBanner.updateColors(message, Theme.GLASS_STRONG, Theme.VIOLET_DEEP);
        toastBanner.setVisible(true);
        positionToast();
        if (toastTimer != null) toastTimer.stop();
        toastTimer = new Timer(2600, e -> toastBanner.setVisible(false));
        toastTimer.setRepeats(false);
        toastTimer.start();
    }

    private void positionToast() {
        Dimension size = toastBanner.getPreferredSize();
        int x = Math.max(20, getWidth() - size.width - 36);
        int y = Math.max(20, getHeight() - size.height - 56);
        toastBanner.setBounds(x, y, size.width, size.height);
    }
}
