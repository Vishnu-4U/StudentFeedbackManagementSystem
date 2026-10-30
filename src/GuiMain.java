import database.DatabaseManager;
import gui.LoginFrame;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import services.FeedbackSystemEngine;

public class GuiMain {
    private static final Logger LOGGER = Logger.getLogger(GuiMain.class.getName());

    public static void main(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (ClassNotFoundException | InstantiationException |
                 IllegalAccessException | UnsupportedLookAndFeelException ignored) {
            // Use Java's default Swing look and feel if this fails.
        }

        // Check the JDBC driver first so a missing jar gives a clear message, not a stack trace.
        try {
            DatabaseManager.loadDriver();
        } catch (DatabaseManager.DatabaseException e) {
            System.err.println(e.getMessage());
            JOptionPane.showMessageDialog(null, e.getMessage(), "SQLite driver missing", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }

        SwingUtilities.invokeLater(() -> {
            DatabaseManager db = null;
            try {
                db = new DatabaseManager();            // backs up and upgrades an old database automatically
                FeedbackSystemEngine engine = new FeedbackSystemEngine();
                db.loadInto(engine);

                DatabaseManager database = db;
                Runtime.getRuntime().addShutdownHook(new Thread(database::close));

                if (db.getMigrationMessage() != null) {
                    JOptionPane.showMessageDialog(null,
                            db.getMigrationMessage() + "\n\nAll existing records were kept. Passwords are now stored as "
                                    + "salted hashes.\nExisting students stay approved. Old feedback is now anonymous.",
                            "Database upgraded", JOptionPane.INFORMATION_MESSAGE);
                }

                LoginFrame login = new LoginFrame(engine, db);
                if (!db.hasAdmin() && !login.runFirstTimeSetup()) {
                    db.close();
                    System.exit(0);
                }
                login.setVisible(true);
            } catch (RuntimeException e) {
                if (db != null) {
                    try { db.close(); } catch (Exception ignored) {}
                }
                JOptionPane.showMessageDialog(
                    null,
                    "Could not start the GUI application:\n" + e.getMessage(),
                    "Startup Error",
                    JOptionPane.ERROR_MESSAGE
                );
                LOGGER.log(Level.SEVERE, "Could not start the GUI application.", e);
            }
        });
    }

    public static Logger getLOGGER() {
        return LOGGER;
    }
}
