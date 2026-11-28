package com.ridecircle.ui.theme;

import com.ridecircle.model.enums.BookingStatus;
import com.ridecircle.model.enums.RideStatus;
import com.ridecircle.model.enums.VehicleType;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/**
 * Campus Violet & Warm Gold light glassmorphism theme tokens and helpers.
 */
public final class Theme {

    public static final Color CANVAS_TOP = new Color(0xFE, 0xFC, 0xFA);
    public static final Color CANVAS_MID = new Color(0xF9, 0xF5, 0xFF);
    public static final Color CANVAS_BOT = new Color(0xFF, 0xFD, 0xF5);

    public static final Color GLASS = new Color(255, 255, 255, 145);
    public static final Color GLASS_STRONG = new Color(255, 255, 255, 190);
    public static final Color GLASS_BORDER = new Color(255, 255, 255, 235);
    public static final Color SUBTLE_BORDER = new Color(124, 58, 237, 45);

    public static final Color TEXT = new Color(0x1E, 0x1B, 0x2E);
    public static final Color TEXT_SECONDARY = new Color(0x4A, 0x46, 0x5E);
    public static final Color MUTED = new Color(0x6B, 0x68, 0x82);

    public static final Color VIOLET = new Color(0x7C, 0x3A, 0xED);
    public static final Color VIOLET_BRIGHT = new Color(0x8B, 0x5C, 0xF6);
    public static final Color VIOLET_DEEP = new Color(0x6D, 0x28, 0xD9);
    public static final Color VIOLET_SOFT = new Color(0xED, 0xE9, 0xFE);

    public static final Color GOLD = new Color(0xE5, 0xA9, 0x3B);
    public static final Color GOLD_BRIGHT = new Color(0xF5, 0x9E, 0x0B);
    public static final Color GOLD_SOFT = new Color(0xFE, 0xF3, 0xC7);
    public static final Color GOLD_TEXT = new Color(0x42, 0x20, 0x06);

    public static final Color EMERALD = new Color(0x15, 0x80, 0x3D);
    public static final Color EMERALD_BG = new Color(0xDC, 0xFC, 0xE7);
    public static final Color AMBER = new Color(0xB4, 0x53, 0x09);
    public static final Color AMBER_BG = new Color(0xFE, 0xF3, 0xC7);
    public static final Color ROSE = new Color(0xBE, 0x12, 0x3C);
    public static final Color ROSE_BG = new Color(0xFF, 0xE4, 0xE6);
    public static final Color BLUE = new Color(0x25, 0x63, 0xEB);
    public static final Color BLUE_BG = new Color(0xDB, 0xEA, 0xFE);

    private static final String SANS = pickFont();

    private Theme() {
    }

    private static String pickFont() {
        return Font.SANS_SERIF;
    }

    public static Font heading(int size) {
        return new Font(SANS, Font.BOLD, size);
    }

    public static Font body(int size) {
        return new Font(SANS, Font.PLAIN, size);
    }

    public static Font bold(int size) {
        return new Font(SANS, Font.BOLD, size);
    }

    public static void enableAA(Graphics2D g2) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
    }

    public static Color interpolate(Color a, Color b, float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        int r = (int) (a.getRed() + (b.getRed() - a.getRed()) * clamped);
        int g = (int) (a.getGreen() + (b.getGreen() - a.getGreen()) * clamped);
        int bl = (int) (a.getBlue() + (b.getBlue() - a.getBlue()) * clamped);
        int al = (int) (a.getAlpha() + (b.getAlpha() - a.getAlpha()) * clamped);
        return new Color(r, g, bl, al);
    }

    public static Color vehicleBg(VehicleType type) {
        return switch (type) {
            case SEDAN -> VIOLET_SOFT;
            case SCOOTER -> GOLD_SOFT;
            case MICROBUS -> BLUE_BG;
            case CNG -> EMERALD_BG;
            case RICKSHAW -> ROSE_BG;
        };
    }

    public static Color vehicleFg(VehicleType type) {
        return switch (type) {
            case SEDAN -> VIOLET;
            case SCOOTER -> new Color(0xD9, 0x77, 0x06);
            case MICROBUS -> BLUE;
            case CNG -> EMERALD;
            case RICKSHAW -> new Color(0xE1, 0x1D, 0x48);
        };
    }

    public static Color statusBg(RideStatus s) {
        return switch (s) {
            case AVAILABLE -> EMERALD_BG;
            case FULL, CANCELLED, EXPIRED -> ROSE_BG;
            case COMPLETED -> VIOLET_SOFT;
        };
    }

    public static Color statusFg(RideStatus s) {
        return switch (s) {
            case AVAILABLE -> EMERALD;
            case FULL, CANCELLED, EXPIRED -> ROSE;
            case COMPLETED -> VIOLET_DEEP;
        };
    }

    public static Color statusBg(BookingStatus s) {
        return switch (s) {
            case ACCEPTED -> EMERALD_BG;
            case PENDING -> AMBER_BG;
            case REJECTED, CANCELLED, EXPIRED -> ROSE_BG;
        };
    }

    public static Color statusFg(BookingStatus s) {
        return switch (s) {
            case ACCEPTED -> EMERALD;
            case PENDING -> AMBER;
            case REJECTED, CANCELLED, EXPIRED -> ROSE;
        };
    }

    /**
     * Progressive reddish urgency color ramp as remaining seconds approach 0.
     */
    public static Color timerBg(long secondsLeft) {
        if (secondsLeft <= 0) return ROSE_BG;
        if (secondsLeft < 60) {
            float intensity = 1f - (secondsLeft / 60f);
            int alpha = (int) (38 + intensity * 65);
            return new Color(225, 29, 72, Math.min(255, alpha));
        }
        long mins = (secondsLeft + 59) / 60;
        if (mins <= 4) return new Color(0xFF, 0xED, 0xD5);
        if (mins <= 12) return AMBER_BG;
        return VIOLET_SOFT;
    }

    public static Color timerFg(long secondsLeft) {
        if (secondsLeft <= 0) return new Color(0x9F, 0x12, 0x39);
        if (secondsLeft < 60) {
            return secondsLeft < 30 ? new Color(0x9F, 0x12, 0x39) : ROSE;
        }
        long mins = (secondsLeft + 59) / 60;
        if (mins <= 4) return new Color(0xC2, 0x41, 0x0C);
        if (mins <= 12) return AMBER;
        return VIOLET_DEEP;
    }

    public static String formatCountdown(long secondsLeft) {
        if (secondsLeft <= 0) return "Expired";
        if (secondsLeft < 60) return secondsLeft + "s";
        long mins = (secondsLeft + 59) / 60;
        return mins + "m left";
    }
}
