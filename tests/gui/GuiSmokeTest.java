package gui;

import database.DatabaseManager;
import models.*;
import security.PasswordUtil;
import services.FeedbackSystemEngine;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.*;

/** Builds every dashboard against real data and saves screenshots. Needs a display (or xvfb-run). */
public class GuiSmokeTest {

    static void shot(JFrame f, String name) throws Exception {
        SwingUtilities.invokeAndWait(() -> { f.validate(); f.doLayout(); });
        Thread.sleep(150);
        SwingUtilities.invokeAndWait(() -> {
            try {
                BufferedImage img = new BufferedImage(f.getWidth(), f.getHeight(), BufferedImage.TYPE_INT_RGB);
                Graphics2D g = img.createGraphics();
                g.setColor(Color.WHITE);
                g.fillRect(0, 0, img.getWidth(), img.getHeight());
                f.getContentPane().paint(g);
                g.dispose();
                ImageIO.write(img, "png", new File(name));
            } catch (Exception e) { throw new RuntimeException(e); }
        });
    }

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("guitest");
        Path out = Paths.get(args[1]);
        Files.createDirectories(out);
        Path file = dir.resolve("feedback.db");
        Files.copy(Paths.get(args[0]), file);

        DatabaseManager db = new DatabaseManager(file.toString());
        FeedbackSystemEngine engine = new FeedbackSystemEngine();
        db.loadInto(engine);
        Admin admin = engine.getAllAdmins().get(0);
        db.changeAdminPassword("A1", PasswordUtil.hash("NewSecret99"));

        // 5 approved students + 2 pending, a roster, and varied feedback
        String[] names = {"Anu Nair", "Binu Thomas", "Chitra Menon", "Deepak Raj", "Esha Paul"};
        for (int i = 0; i < names.length; i++) {
            Student s = new Student("T" + i, names[i], "student" + i, PasswordUtil.hash("Passw0rd" + i));
            s.setProfile("CS240" + i, "Computer Science", 2, 3);
            engine.addStudent(s);
            db.insertStudentByAdmin("A1", s);
        }
        for (int i = 0; i < 2; i++) {
            Student s = new Student("P" + i, "Pending Person" + i, "pending" + i, PasswordUtil.hash("Passw0rd" + i));
            s.setProfile("EC990" + i, "Electronics", 1, 1);
            engine.addStudent(s);
            db.registerStudent(s);
        }
        db.addRoster("A1", new RosterEntry("CS2400", "Anu Nair", "Computer Science"));
        db.addRoster("A1", new RosterEntry("CS2401", "Binu Thomas", "Computer Science"));
        int period = db.listOpenPeriods().get(0).id();
        int[][] ratings = {{5,4,4,5,5},{4,4,3,4,4},{3,2,3,3,3},{5,5,4,4,5},{2,3,3,2,2}};
        for (int i = 0; i < 5; i++) {
            int[] r = ratings[i];
            db.submitFeedback("T" + i, "201", period, r[0], r[1], r[2], r[3], r[4], i % 2 == 0 ? "Comment " + i : "");
        }
        for (int i = 0; i < 4; i++) {
            int[] r = ratings[(i + 2) % 5];
            db.submitFeedback("T" + i, "202", period, r[0], r[1], r[2], r[3], r[4], "");
        }

        SwingUtilities.invokeAndWait(() -> {
            AdminFrame af = new AdminFrame(engine, db, admin, () -> {});
            af.setVisible(true);
            try {
                for (int i = 0; i < af.tabs.getTabCount(); i++) {
                    final int idx = i;
                    SwingUtilities.invokeLater(() -> af.tabs.setSelectedIndex(idx));
                    Thread.sleep(0);
                }
            } catch (InterruptedException ignored) { }
        });
        // go tab by tab and take screenshots
        AdminFrame[] holder = new AdminFrame[1];
        SwingUtilities.invokeAndWait(() -> {
            for (Window w : Window.getWindows()) if (w instanceof AdminFrame a) holder[0] = a;
        });
        AdminFrame af = holder[0];
        int n = af.tabs.getTabCount();
        for (int i = 0; i < n; i++) {
            final int idx = i;
            SwingUtilities.invokeAndWait(() -> af.tabs.setSelectedIndex(idx));
            shot(af, out.resolve("admin_" + i + "_" + af.tabs.getTitleAt(i).replace(' ', '_').replace('&', 'n') + ".png").toString());
        }
        System.out.println("Admin tabs rendered: " + n);

        // Faculty (course 201 has 5 responses, 202 has 4)
        Faculty gargi = engine.findFacultyById("02");
        FacultyFrame[] ff = new FacultyFrame[1];
        SwingUtilities.invokeAndWait(() -> { ff[0] = new FacultyFrame(engine, db, gargi, () -> {}); ff[0].setVisible(true); });
        SwingUtilities.invokeAndWait(() -> ff[0].tabs.setSelectedIndex(1));
        shot(ff[0], out.resolve("faculty_reports.png").toString());

        Student st = engine.findStudentById("T0");
        StudentFrame[] sf = new StudentFrame[1];
        SwingUtilities.invokeAndWait(() -> { sf[0] = new StudentFrame(engine, db, st, () -> {}); sf[0].setVisible(true); });
        for (int i = 0; i < sf[0].tabs.getTabCount(); i++) {
            final int idx = i;
            SwingUtilities.invokeAndWait(() -> sf[0].tabs.setSelectedIndex(idx));
            shot(sf[0], out.resolve("student_" + i + ".png").toString());
        }

        LoginFrame[] lf = new LoginFrame[1];
        SwingUtilities.invokeAndWait(() -> { lf[0] = new LoginFrame(engine, db); lf[0].setVisible(true); });
        shot(lf[0], out.resolve("login.png").toString());
        System.out.println("GUI SMOKE TEST OK");
        System.exit(0);
    }
}
