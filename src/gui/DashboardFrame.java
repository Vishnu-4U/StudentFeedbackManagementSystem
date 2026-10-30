package gui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * Common window for Admin / Faculty / Student: a welcome bar with a Logout button
 * and a tabbed area. Closing the window (or pressing Logout) returns to the login screen.
 */
abstract class DashboardFrame extends JFrame {

    protected final JTabbedPane tabs = new JTabbedPane();

    DashboardFrame(String title, String welcome, Runnable onLogout) {
        super(title);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                onLogout.run();
            }
        });

        JLabel hello = new JLabel(welcome);
        hello.setFont(hello.getFont().deriveFont(Font.BOLD, 16f));
        JButton logout = new JButton("Logout");
        logout.addActionListener(e -> dispose());

        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
        header.add(hello, BorderLayout.WEST);
        header.add(logout, BorderLayout.EAST);

        // Reload a panel's data from the database whenever its tab is selected.
        tabs.addChangeListener(e -> {
            if (tabs.getSelectedComponent() instanceof Refreshable r) {
                r.refresh();
            }
        });

        add(header, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);

        setSize(1020, 680);
        setLocationRelativeTo(null);
    }
}
