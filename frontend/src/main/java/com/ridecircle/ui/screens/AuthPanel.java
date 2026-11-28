package com.ridecircle.ui.screens;

import com.ridecircle.model.User;
import com.ridecircle.model.enums.Role;
import com.ridecircle.ui.AppContext;
import com.ridecircle.ui.components.CompanionMascot;
import com.ridecircle.ui.components.ModernComponents;
import com.ridecircle.ui.theme.Theme;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;

/**
 * Split-screen Auth Hero with animated CompanionMascot, Login/Register toggle, and 1-click Demo login.
 */
public class AuthPanel extends JPanel {

    private final AppContext ctx;
    private final Consumer<User> onAuthenticated;
    private final Consumer<String> onToast;

    private boolean isRegister = false;

    private final CompanionMascot mascot = new CompanionMascot(false);
    private final JPanel registerFields = new JPanel();
    private final ModernComponents.ModernTextField nameField = new ModernComponents.ModernTextField("Full name");
    private final ModernComponents.ModernTextField studentIdField = new ModernComponents.ModernTextField("20255103...");
    private final ModernComponents.ModernTextField emailField = new ModernComponents.ModernTextField("Email");
    private final ModernComponents.ModernPasswordField passField = new ModernComponents.ModernPasswordField("Password");

    private final ModernComponents.ModernButton tabLogin = new ModernComponents.ModernButton("Sign In", ModernComponents.ButtonStyle.PRIMARY);
    private final ModernComponents.ModernButton tabRegister = new ModernComponents.ModernButton("Register", ModernComponents.ButtonStyle.GHOST);

    public AuthPanel(AppContext ctx, Consumer<User> onAuthenticated, Consumer<String> onToast) {
        this.ctx = ctx;
        this.onAuthenticated = onAuthenticated;
        this.onToast = onToast;

        setOpaque(false);
        setLayout(new GridLayout(1, 2));

        add(buildHeroLeft());
        add(buildFormRight());
        setMode(false);
    }

    private JPanel buildHeroLeft() {
        JPanel left = new JPanel(new BorderLayout());
        left.setOpaque(false);
        left.setBorder(BorderFactory.createEmptyBorder(34, 38, 34, 38));

        JPanel brand = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        brand.setOpaque(false);
        ModernComponents.LogoIcon logo = new ModernComponents.LogoIcon(38);
        JLabel title = new JLabel("RideCircle");
        title.setFont(Theme.heading(22));
        title.setForeground(Theme.TEXT);
        brand.add(logo);
        brand.add(title);

        JPanel center = new JPanel(new GridBagLayout());
        center.setOpaque(false);
        center.add(mascot);

        JLabel tagline = new JLabel("<html>Campus.<br><font color='#7C3AED'>Shared. Instant.</font></html>");
        tagline.setFont(Theme.heading(28));
        tagline.setForeground(Theme.TEXT);

        left.add(brand, BorderLayout.NORTH);
        left.add(center, BorderLayout.CENTER);
        left.add(tagline, BorderLayout.SOUTH);
        return left;
    }

    private JPanel buildFormRight() {
        JPanel right = new JPanel(new GridBagLayout());
        right.setOpaque(false);

        ModernComponents.GlassCard card = new ModernComponents.GlassCard(24, false);
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createEmptyBorder(26, 28, 24, 28));
        card.setPreferredSize(new Dimension(400, 490));

        JPanel tabs = new JPanel(new GridLayout(1, 2, 8, 0));
        tabs.setOpaque(false);
        tabs.setAlignmentX(LEFT_ALIGNMENT);
        tabs.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        tabLogin.addActionListener(e -> setMode(false));
        tabRegister.addActionListener(e -> setMode(true));
        tabs.add(tabLogin);
        tabs.add(tabRegister);

        registerFields.setOpaque(false);
        registerFields.setAlignmentX(LEFT_ALIGNMENT);
        registerFields.setLayout(new BoxLayout(registerFields, BoxLayout.Y_AXIS));
        JPanel row1 = new JPanel(new GridLayout(1, 2, 10, 0));
        row1.setOpaque(false);
        row1.add(labeled("NAME", nameField));
        row1.add(labeled("STUDENT ID", studentIdField));
        registerFields.add(row1);
        registerFields.add(Box.createVerticalStrut(10));

        emailField.setText("finder1@demo.bd");
        passField.setText("demo123");

        ModernComponents.ModernButton submitBtn = new ModernComponents.ModernButton("Continue", ModernComponents.ButtonStyle.PRIMARY);
        submitBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        submitBtn.setAlignmentX(LEFT_ALIGNMENT);
        submitBtn.addActionListener(e -> handleSubmit());

        JPanel demoRow = new JPanel(new BorderLayout());
        demoRow.setOpaque(false);
        demoRow.setAlignmentX(LEFT_ALIGNMENT);
        demoRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 34));
        JLabel demoLbl = new JLabel("Quick Demo");
        demoLbl.setFont(Theme.bold(11));
        demoLbl.setForeground(Theme.MUTED);

        JPanel demoBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        demoBtns.setOpaque(false);
        demoBtns.add(demoChip("Host 1", "host1@demo.bd"));
        demoBtns.add(demoChip("Finder 1", "finder1@demo.bd"));
        demoRow.add(demoLbl, BorderLayout.WEST);
        demoRow.add(demoBtns, BorderLayout.EAST);

        card.add(tabs);
        card.add(Box.createVerticalStrut(18));
        card.add(registerFields);
        card.add(labeled("EMAIL", emailField));
        card.add(Box.createVerticalStrut(10));
        card.add(labeled("PASSWORD", passField));
        card.add(Box.createVerticalStrut(16));
        card.add(submitBtn);
        card.add(Box.createVerticalStrut(16));
        card.add(demoRow);

        right.add(card);
        return right;
    }

    private JPanel labeled(String title, java.awt.Component comp) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        p.setAlignmentX(LEFT_ALIGNMENT);
        p.setMaximumSize(new Dimension(Integer.MAX_VALUE, 62));
        JLabel l = new JLabel(title);
        l.setFont(Theme.bold(10));
        l.setForeground(Theme.MUTED);
        p.add(l, BorderLayout.NORTH);
        p.add(comp, BorderLayout.CENTER);
        return p;
    }

    private ModernComponents.PillBadge demoChip(String label, String email) {
        ModernComponents.PillBadge chip = new ModernComponents.PillBadge(label, Theme.VIOLET_SOFT, Theme.VIOLET_DEEP);
        chip.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        chip.setHorizontalAlignment(SwingConstants.CENTER);
        chip.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                try {
                    User u = ctx.authService.login(email, "demo123");
                    onAuthenticated.accept(u);
                } catch (Exception ex) {
                    onToast.accept(ex.getMessage());
                }
            }
        });
        return chip;
    }

    private void setMode(boolean register) {
        this.isRegister = register;
        registerFields.setVisible(register);
        mascot.setSpeech(register ? "Join the circle!" : "Ready to ride?");
        tabLogin.setButtonStyle(register ? ModernComponents.ButtonStyle.GHOST : ModernComponents.ButtonStyle.PRIMARY);
        tabRegister.setButtonStyle(register ? ModernComponents.ButtonStyle.PRIMARY : ModernComponents.ButtonStyle.GHOST);
        revalidate();
        repaint();
    }

    private void handleSubmit() {
        try {
            String email = emailField.getText();
            String pass = new String(passField.getPassword());
            User user = isRegister
                    ? ctx.authService.register(nameField.getText(), studentIdField.getText(), email, pass, Role.FINDER)
                    : ctx.authService.login(email, pass);
            onAuthenticated.accept(user);
        } catch (Exception ex) {
            onToast.accept(ex.getMessage());
        }
    }
}
