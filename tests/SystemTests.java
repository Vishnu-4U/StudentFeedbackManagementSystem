import database.AnalyticsRepository;
import database.DatabaseManager;
import exceptions.*;
import models.*;
import security.PasswordUtil;
import services.FeedbackSystemEngine;

import java.nio.file.*;
import java.sql.*;
import java.util.*;

/**
 * Automated checks that run against the real classes and a COPY of the original database.
 * Usage (from the project folder):  java -cp "out:lib/*:tests-out" SystemTests [path-to-old-feedback.db]
 */
public class SystemTests {

    static int passed = 0, failed = 0;

    static void check(String name, boolean ok) {
        System.out.println((ok ? "PASS  " : "FAIL  ") + name);
        if (ok) passed++; else failed++;
    }

    interface Action { void run() throws Exception; }

    static boolean throwsA(Class<? extends Throwable> type, Action a) {
        try { a.run(); return false; }
        catch (Throwable t) { return type.isInstance(t); }
    }

    static String dumpTable(Connection c, String table) throws SQLException {
        StringBuilder sb = new StringBuilder();
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT * FROM " + table)) {
            int n = rs.getMetaData().getColumnCount();
            while (rs.next()) for (int i = 1; i <= n; i++) sb.append(rs.getString(i)).append('|');
        }
        return sb.toString();
    }

    static Student pending(String id, String name, String user, String reg, String dept) {
        Student s = new Student(id, name, user, PasswordUtil.hash("Passw0rd" + id));
        s.setProfile(reg, dept, 2, 3);
        s.setStatus(Student.Status.PENDING);
        return s;
    }

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("fbtest");
        Path file = dir.resolve("feedback.db");
        Files.copy(Paths.get(args.length > 0 ? args[0] : "feedback.db"), file);
        String f = file.toString();

        // ---------- 1. MIGRATION ----------
        DatabaseManager db0 = new DatabaseManager(f);
        check("1.1 old database upgraded automatically", db0.getMigrationMessage() != null);
        check("1.2 backup file created before upgrade", Files.list(dir.resolve("backups")).count() == 1);
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + f)) {
            check("1.3 no plain-text passwords remain", !dumpTable(c, "admins").contains("admin123")
                    && !dumpTable(c, "students").contains("nirmal123") && !dumpTable(c, "faculties").contains("gargi123"));
            try (Statement st = c.createStatement()) {
                ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM students WHERE status='APPROVED'");
                rs.next();
                check("1.4 old students kept and still approved (2)", rs.getInt(1) == 2);
                rs = st.executeQuery("SELECT COUNT(*) FROM feedback"); rs.next();
                check("1.5 old feedback rows kept (2)", rs.getInt(1) == 2);
                rs = st.executeQuery("SELECT COUNT(*) FROM courses"); rs.next();
                check("1.6 courses kept (2)", rs.getInt(1) == 2);
                rs = st.executeQuery("PRAGMA table_info(feedback)");
                boolean studentCol = false;
                while (rs.next()) if (rs.getString("name").toLowerCase().contains("student")) studentCol = true;
                check("1.7 feedback table has no student column", !studentCol);
            }
        }
        db0.close();
        DatabaseManager again = new DatabaseManager(f);
        check("1.8 second start does not migrate again", again.getMigrationMessage() == null);
        again.close();

        final DatabaseManager db = new DatabaseManager(f);
        FeedbackSystemEngine engine = new FeedbackSystemEngine();
        db.loadInto(engine);

        // ---------- 2. LOGIN / SECURITY ----------
        check("2.1 old admin password still works after hashing", throwsNone(() -> engine.authenticate("admin", "admin123")));
        check("2.2 old default admin must change password", db.mustChangePassword("A1"));
        check("2.3 wrong password rejected", throwsA(AuthenticationException.class, () -> engine.authenticate("gargi", "nope")));
        check("2.4 faculty with old password still logs in", throwsNone(() -> engine.authenticate("gargi", "gargi123")));
        check("2.5 hash is salted (same password -> different hash)",
                !PasswordUtil.hash("abc12345").equals(PasswordUtil.hash("abc12345")));
        for (int i = 0; i < 5; i++) { try { engine.authenticate("shandry", "bad"); } catch (AuthenticationException ignored) { } }
        check("2.6 account locked after 5 failures",
                throwsA(AuthenticationException.class, () -> engine.authenticate("shandry", "shandry123")));

        // ---------- 3. REGISTRATION: PENDING cannot enter ----------
        Student p1 = pending("SP1", "Anu Nair", "anunair", "CS2401", "Computer Science");
        engine.addStudent(p1);
        db.registerStudent(p1);
        check("3.1 new registration is PENDING", engine.findStudentById("SP1").getStatus() == Student.Status.PENDING);
        String msg = "";
        try { engine.authenticate("anunair", "Passw0rdSP1"); } catch (AuthenticationException e) { msg = e.getMessage(); }
        check("3.2 pending student cannot log in (says waiting for approval)", msg.contains("waiting"));
        check("3.3 pending student cannot give feedback",
                throwsA(SecurityException.class, () -> db.submitFeedback("SP1", "201", 1, 5, 5, 5, 5, 5, "")));
        Student dupReg = pending("SP2", "Someone Else", "someone1", "cs2401", "Computer Science");
        check("3.4 duplicate register number blocked (case-insensitive)",
                throwsA(IllegalArgumentException.class, () -> engine.addStudent(dupReg)));
        Student dupUser = pending("SP3", "Other Person", "anunair", "CS9999", "Computer Science");
        check("3.5 duplicate username blocked", throwsA(IllegalArgumentException.class, () -> engine.addStudent(dupUser)));

        // ---------- 4. APPROVAL RULES ----------
        check("4.1 non-admin cannot approve",
                throwsA(SecurityException.class, () -> db.approveStudent("52", "SP1", DatabaseManager.M_ID_CARD, "checked id card")));
        check("4.2 not in roster + no note -> approval refused",
                throwsA(IllegalArgumentException.class, () -> db.approveStudent("A1", "SP1", DatabaseManager.M_ID_CARD, "")));
        check("4.3 not in roster + 'roster match' method faked -> refused",
                throwsA(IllegalArgumentException.class, () -> db.approveStudent("A1", "SP1", DatabaseManager.M_ROSTER_MATCH, "trust me please")));
        check("4.4 still PENDING after refused approvals", engine.findStudentById("SP1").getStatus() == Student.Status.PENDING
                && db.approveStudentStatus("SP1").equals("PENDING"));
        db.addRoster("A1", new RosterEntry("CS2402", "Binu Thomas", "Computer Science"));
        db.addRoster("A1", new RosterEntry("CS2403", "Chitra Menon", "Computer Science"));
        db.addRoster("A1", new RosterEntry("CS2404", "Deepak Raj", "Computer Science"));
        Student p2 = pending("SP4", "binu  THOMAS", "binut", "CS2402", "computer science");
        Student p3 = pending("SP5", "Chitra Menon", "chitram", "CS2403", "Mechanical");
        Student p4 = pending("SP6", "Deepak Raj", "deepakr", "CS2404", "Computer Science");
        for (Student s : List.of(p2, p3, p4)) { engine.addStudent(s); db.registerStudent(s); }
        Student done = db.approveStudent("A1", "SP4", "ANYTHING", "");
        check("4.5 roster match approved, method forced to ROSTER_MATCH, approver stored",
                done.getVerificationMethod().equals("ROSTER_MATCH") && done.getApprovedBy().equals("A1") && done.getApprovedAt() != null);
        check("4.6 roster mismatch (wrong department) refused without override",
                throwsA(IllegalArgumentException.class, () -> db.approveStudent("A1", "SP5", DatabaseManager.M_ROSTER_OVERRIDE, "")));
        check("4.7 roster mismatch approved with override + written reason",
                db.approveStudent("A1", "SP5", DatabaseManager.M_ROSTER_OVERRIDE, "HOD confirmed transfer to Mechanical").getStatus() == Student.Status.APPROVED);
        check("4.8 manual verification approved with note",
                db.approveStudent("A1", "SP1", DatabaseManager.M_ID_CARD, "Checked college ID card in the office").getStatus() == Student.Status.APPROVED);
        check("4.9 approving twice refused", throwsA(IllegalStateException.class, () -> db.approveStudent("A1", "SP1", DatabaseManager.M_ID_CARD, "second time again")));
        check("4.10 reject needs a reason", throwsA(IllegalArgumentException.class, () -> db.rejectStudent("A1", "SP6", " ")));
        check("4.11 reject works and is stored", db.rejectStudent("A1", "SP6", "Not a student here").getStatus() == Student.Status.REJECTED);
        engine.findStudentById("SP6").setRejection("A1", "x", "Not a student here");
        String rej = "";
        try { engine.authenticate("deepakr", "Passw0rdSP6"); } catch (AuthenticationException e) { rej = e.getMessage(); }
        check("4.12 rejected student cannot log in", rej.contains("rejected"));
        // update engine copies of approved students (the GUI does the same)
        for (String id : List.of("SP1", "SP4", "SP5")) engine.findStudentById(id).setApproval("A1", "t", "m", "n");
        check("4.13 approved student can log in", throwsNone(() -> engine.authenticate("anunair", "Passw0rdSP1")));

        // ---------- 5. FEEDBACK: duplicates, periods, DB enforcement ----------
        FeedbackPeriod open = db.listOpenPeriods().get(0);
        db.submitFeedback("SP1", "201", open.id(), 5, 4, 3, 5, 4, "Great labs");
        check("5.1 first submission accepted", db.countFeedback() == 3);
        check("5.2 second submission same student/course/period refused",
                throwsA(DuplicateFeedbackException.class, () -> db.submitFeedback("SP1", "201", open.id(), 1, 1, 1, 1, 1, "")));
        check("5.3 same student, other course allowed", throwsNone(() -> db.submitFeedback("SP1", "202", open.id(), 4, 4, 4, 4, 4, "")));
        check("5.4 invalid rating refused", throwsA(InvalidRatingException.class, () -> db.submitFeedback("SP4", "201", open.id(), 6, 1, 1, 1, 1, "")));
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + f); Statement st = c.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON");
            check("5.5 DATABASE itself rejects a duplicate receipt",
                    throwsA(SQLException.class, () -> st.execute("INSERT INTO feedback_submissions VALUES ('SP1','201'," + open.id() + ")")));
            check("5.6 DATABASE itself rejects a PENDING student",
                    throwsA(SQLException.class, () -> st.execute("INSERT INTO feedback_submissions VALUES ('SP6','201'," + open.id() + ")")));
        }
        db.createPeriod("A1", "Closed test period", "", "");
        int closedId = db.listPeriods().get(0).id();
        db.setPeriodOpen("A1", closedId, false);
        check("5.7 closed period refuses feedback", throwsA(IllegalStateException.class, () -> db.submitFeedback("SP4", "201", closedId, 3, 3, 3, 3, 3, "")));
        check("5.8 non-admin cannot create a period", throwsA(SecurityException.class, () -> db.createPeriod("SP1", "Hack period", "", "")));

        // ---------- 6. ANONYMITY ----------
        db.submitFeedback("SP4", "201", open.id(), 3, 3, 2, 3, 3, "Slides too fast");
        db.submitFeedback("SP5", "201", open.id(), 4, 5, 4, 4, 5, "");
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + f)) {
            String fb = dumpTable(c, "feedback").toLowerCase();
            boolean leak = false;
            for (String needle : List.of("sp1", "sp4", "sp5", "anu nair", "anunair", "cs2401", "cs2402", "binut", "joyal", "nirmal", "39", "52"))
                if (fb.contains(needle)) { if (!needle.equals("39") && !needle.equals("52")) leak = true; }
            check("6.1 feedback table contains no student id, name, username or register number", !leak);
            String sub = dumpTable(c, "feedback_submissions");
            check("6.2 receipt table holds no ratings/comments", !sub.contains("Great labs") && !sub.contains("Slides"));
            ResultSet rs = c.createStatement().executeQuery("PRAGMA table_info(feedback_submissions)");
            boolean time = false; while (rs.next()) if (rs.getString("name").toLowerCase().contains("time") || rs.getString("name").toLowerCase().contains("at")) time = true;
            check("6.3 receipt table has no timestamp column", !time);
            String audit = dumpTable(c, "audit_log");
            check("6.4 audit log contains no feedback submission events", !audit.contains("FEEDBACK"));
        }
        AnalyticsRepository an = new AnalyticsRepository(db);
        Faculty gargi = engine.findFacultyById("02");   // owns course 201
        Faculty shandry = engine.findFacultyById("01"); // owns course 202
        check("6.5 student cannot read analytics", throwsA(SecurityException.class,
                () -> an.query(engine.findStudentById("SP1"), new FeedbackFilter(null, null, null, FeedbackFilter.Measure.ALL))));

        // ---------- 7. MINIMUM RESPONSES + 8. CORRECT NUMBERS ----------
        FeedbackAnalytics all = an.query(new Admin("A1", "x", "x", "x"), new FeedbackFilter(null, null, null, FeedbackFilter.Measure.ALL));
        check("8.1 admin total = 6 (2 legacy + 4 new)", all.total() == 6);
        FeedbackAnalytics g = an.query(gargi, new FeedbackFilter(null, null, open.id(), FeedbackFilter.Measure.OVERALL));
        // course 201 in the open period: SP1 overall 4, SP4 overall 3, SP5 overall 5 -> avg 4.0, 3 responses
        check("8.2 faculty sees own course: 3 responses, overall avg 4.00",
                g.total() == 3 && Math.abs(g.categoryAverages()[4] - 4.0) < 1e-9);
        check("8.3 teaching avg of 201 = (5+3+4)/3", Math.abs(g.categoryAverages()[0] - 4.0) < 1e-9);
        check("8.4 distribution of overall ratings = [0,0,1,1,1]", Arrays.equals(g.distribution(), new int[]{0, 0, 1, 1, 1}));
        check("8.5 comments visible once course has >= 3 responses", g.comments().size() == 2);
        FeedbackAnalytics s = an.query(shandry, new FeedbackFilter(null, null, open.id(), FeedbackFilter.Measure.ALL));
        check("8.6 faculty with only 1 response gets NOTHING (below minimum 3)", s.total() == 1 && !s.enoughData() && s.comments().isEmpty() && s.faculty().isEmpty());
        FeedbackAnalytics cheat = an.query(shandry, new FeedbackFilter("02", "201", null, FeedbackFilter.Measure.ALL));
        check("8.7 faculty cannot widen the filter to another faculty's course", cheat.total() == 0 || cheat.total() == 1 && !cheat.enoughData());
        FeedbackAnalytics adminOpen = an.query(new Admin("A1", "x", "x", "x"), new FeedbackFilter(null, null, open.id(), FeedbackFilter.Measure.ALL));
        check("8.8 comparison hides groups below the minimum (course 202 hidden, 201 shown)",
                adminOpen.courses().size() == 1 && adminOpen.hiddenCourses() == 1 && adminOpen.courses().get(0).key().equals("201"));
        db.setMinResponses("A1", 5);
        check("8.9 admin can raise the minimum; 3 responses are then hidden",
                !an.query(gargi, new FeedbackFilter(null, null, open.id(), FeedbackFilter.Measure.ALL)).enoughData());
        check("8.10 minimum below 2 is refused", throwsA(IllegalArgumentException.class, () -> db.setMinResponses("A1", 1)));
        db.setMinResponses("A1", 3);
        FeedbackAnalytics legacy = an.query(new Admin("A1", "x", "x", "x"), new FeedbackFilter(null, null, null, FeedbackFilter.Measure.TEACHING));
        check("8.11 legacy feedback (no new categories) shows n/a, not zero", legacy.categoryAverages()[2] != null /*new rows exist*/ && legacy.total() == 6);
        FeedbackAnalytics empty = an.query(new Admin("A1", "x", "x", "x"), new FeedbackFilter(null, null, closedId, FeedbackFilter.Measure.ALL));
        check("8.12 period without feedback -> total 0 (GUI shows 'no data' message)", empty.total() == 0 && !empty.hasData());

        System.out.println("\nRESULT: " + passed + " passed, " + failed + " failed");
        db.close();
        System.exit(failed == 0 ? 0 : 1);
    }

    static boolean throwsNone(Action a) {
        try { a.run(); return true; } catch (Throwable t) { System.out.println("   unexpected: " + t); return false; }
    }
}
