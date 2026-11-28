package com.ridecircle;

import com.ridecircle.db.DatabaseManager;
import com.ridecircle.ui.AppContext;
import com.ridecircle.ui.MainFrame;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * RideCircle Desktop Application entry point (zero frameworks).
 */
public class RideCircleApplication {

    public static void main(String[] args) {
        if (System.getProperty("sun.java2d.uiScale") == null) {
            System.setProperty("sun.java2d.uiScale", "2");
        }
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {
        }

        DatabaseManager db = DatabaseManager.fromProperties();
        AppContext ctx = new AppContext(db);

        SwingUtilities.invokeLater(() -> new MainFrame(ctx).setVisible(true));
    }
}
