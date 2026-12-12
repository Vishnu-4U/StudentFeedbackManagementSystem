package database;

import exceptions.*;
import models.*;
import security.Validator;
import services.FeedbackSystemEngine;
import services.RosterVerifier;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Stores users, courses, approvals, roster, periods and anonymous feedback in SQLite and loads
 * users/courses into FeedbackSystemEngine at startup. The GUI calls the engine first (validation)
 * and then the matching method here to save the change. Every statement is a PreparedStatement.
 */
public class DatabaseManager implements AutoCloseable {

    private static final String DEFAULT_FILE = "feedback.db";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static class DatabaseException extends RuntimeException {
        public DatabaseException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** Approval methods an admin can record. */
    public static final String M_ROSTER_MATCH = "ROSTER_MATCH";
    public static final String M_ROSTER_OVERRIDE = "ROSTER_OVERRIDE";
    public static final String M_ID_CARD = "MANUAL_ID_CARD";
    public static final String M_DEPT_CONFIRM = "MANUAL_DEPARTMENT_CONFIRMATION";
    public static final String M_ERP = "MANUAL_ERP_RECORD";
    public static final String M_OTHER = "MANUAL_OTHER";

    private final Connection conn;
    private final String migrationMessage;

    public DatabaseManager() {
        this(DEFAULT_FILE);
    }

    public DatabaseManager(String file) {
        loadDriver();
        try {
            conn = DriverManager.getConnection("jdbc:sqlite:" + file);
            try (Statement st = conn.createStatement()) {
                st.execute("PRAGMA foreign_keys = ON");
            }
            migrationMessage = SchemaMigrator.prepare(conn, file);
            try (Statement st = conn.createStatement()) {
                st.execute("PRAGMA foreign_keys = ON");
            }
        } catch (SQLException | IOException e) {
            throw new DatabaseException("Could not open or upgrade the database '" + file + "'.\n"
                    + e.getMessage() + "\nYour old data was not changed (a backup is in the 'backups' folder).", e);
        }
    }

    /** Loads the driver from the class path, or discovers a JDBC jar in nearby lib folders. */
    public static synchronized void loadDriver() {
        try {
            Class.forName("org.sqlite.JDBC");
            return;
        } catch (ClassNotFoundException ignored) {
            // A plain `javac GuiMain.java && java GuiMain` launch has no external class path.
        }
        Path cwd = Path.of("").toAbsolutePath().normalize();
        List<Path> candidates = List.of(cwd.resolve("lib"), cwd.resolve("../lib").normalize(),
                cwd.resolve("../../lib").normalize());
        for (Path folder : candidates) {
            if (!Files.isDirectory(folder)) continue;
            try (var files = Files.list(folder)) {
                Optional<Path> jar = files.filter(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).startsWith("sqlite-jdbc")
                        && f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")).findFirst();
                if (jar.isPresent()) {
                    URLClassLoader loader = new URLClassLoader(new URL[]{jar.get().toUri().toURL()},
                            ClassLoader.getPlatformClassLoader());
                    Class<?> driverClass = Class.forName("org.sqlite.JDBC", true, loader);
                    Driver delegate = (Driver) driverClass.getDeclaredConstructor().newInstance();
                    DriverManager.registerDriver(new DriverShim(delegate));
                    return;
                }
            } catch (Exception ex) {
                throw new DatabaseException("Found a SQLite JDBC jar but could not load it from " + folder
                        + ": " + ex.getMessage() + "\nCurrent folder: " + cwd, ex);
            }
        }
        throw new DatabaseException("""
                The SQLite JDBC driver was not found.
                Place the sqlite-jdbc jar in lib/ (or ../lib or ../../lib) and use run.bat/run.sh,
                or add lib/* to the class path.
                Current folder: %s
                """.formatted(cwd), null);
    }

    /** DriverManager filters drivers by class loader; this system-loader shim delegates to the jar loader. */
    private static final class DriverShim implements Driver {
        private final Driver delegate;
        DriverShim(Driver delegate) { this.delegate = delegate; }
        @Override
        public Connection connect(String url, Properties info) throws SQLException { return delegate.connect(url, info); }
        @Override
        public boolean acceptsURL(String url) throws SQLException { return delegate.acceptsURL(url); }
        @Override
        public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) throws SQLException { return delegate.getPropertyInfo(url, info); }
        @Override
        public int getMajorVersion() { return delegate.getMajorVersion(); }
        @Override
        public int getMinorVersion() { return delegate.getMinorVersion(); }
        @Override
        public boolean jdbcCompliant() { return delegate.jdbcCompliant(); }
        @Override
        public java.util.logging.Logger getParentLogger() throws SQLFeatureNotSupportedException { return delegate.getParentLogger(); }
    }

    /** Text about an automatic upgrade that just happened (null if none). */
    public String getMigrationMessage() {
        return migrationMessage;
    }

    Connection connection() {
        return conn;
    }

    // ---------------------------------------------------------------
    // WRITES: users and courses (same pattern as the original project)
    // ---------------------------------------------------------------

    /** Passwords passed to the insert methods must already be salted hashes. */
    public void insertAdmin(String id, String name, String username, String passwordHash, boolean mustChange) {
        update("INSERT INTO admins (admin_id, name, username, password, must_change_password) VALUES (?, ?, ?, ?, ?)",
                id, name, username, passwordHash, mustChange ? 1 : 0);
    }

    public void insertFaculty(String id, String name, String username, String passwordHash) {
        update("INSERT INTO faculties (faculty_id, name, username, password) VALUES (?, ?, ?, ?)",
                id, name, username, passwordHash);
    }

    public void insertCourse(String code, String name, String facultyId) {
        update("INSERT INTO courses (course_code, course_name, faculty_id) VALUES (?, ?, ?)",
                code, name, facultyId);
    }

    public void deleteFaculty(String id)    { update("DELETE FROM faculties WHERE faculty_id = ?", id); }
    public void deleteStudent(String id)    { update("DELETE FROM students WHERE student_id = ?", id); }
    public void deleteCourse(String code)   { update("DELETE FROM courses WHERE course_code = ?", code); }

    private int update(String sql, Object... params) {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DatabaseException("Database error: " + e.getMessage(), e);
        }
    }

    // ---------------------------------------------------------------
    // ADMIN ACCOUNTS
    // ---------------------------------------------------------------

    public boolean hasAdmin() {
        return queryInt("SELECT COUNT(*) FROM admins") > 0;
    }

    public boolean mustChangePassword(String adminId) {
        return queryInt("SELECT must_change_password FROM admins WHERE admin_id = ?", adminId) == 1;
    }

    public void changeAdminPassword(String adminId, String newHash) {
        update("UPDATE admins SET password = ?, must_change_password = 0 WHERE admin_id = ?", newHash, adminId);
        audit(adminId, "PASSWORD_CHANGED", adminId, null);
    }

    private void requireAdmin(String adminId) {
        if (adminId == null || queryInt("SELECT COUNT(*) FROM admins WHERE admin_id = ?", adminId) == 0) {
            throw new SecurityException("Only an administrator can do this.");
        }
    }

    // ---------------------------------------------------------------
    // STUDENT REGISTRATION AND APPROVAL
    // ---------------------------------------------------------------

    /** Saves a self-registered student as PENDING. */
    public void registerStudent(Student s) {
        String now = LocalDateTime.now().format(STAMP);
        s.setRegisteredAt(now);
        try {
            update("INSERT INTO students (student_id, name, username, password, reg_no, department, year,"
                            + " semester, status, registered_at) VALUES (?,?,?,?,?,?,?,?, 'PENDING', ?)",
                    s.getStudentId(), s.getName(), s.getUsername(), s.getPasswordHash(), s.getRegNo(),
                    s.getDepartment(), s.getYear(), s.getSemester(), now);
        } catch (DatabaseException e) {
            throw uniqueToFriendly(e);
        }
        audit("(registration)", "REGISTER", s.getStudentId(), "reg_no=" + s.getRegNo());
    }

    /** Saves a student that an admin created directly (already verified by that admin). */
    public void insertStudentByAdmin(String adminId, Student s) {
        requireAdmin(adminId);
        String now = LocalDateTime.now().format(STAMP);
        s.setRegisteredAt(now);
        s.setApproval(adminId, now, "ADMIN_CREATED", "Account created by an administrator");
        try {
            update("INSERT INTO students (student_id, name, username, password, reg_no, department, year,"
                            + " semester, status, registered_at, approved_by, approved_at, verification_method,"
                            + " verification_note) VALUES (?,?,?,?,?,?,?,?, 'APPROVED', ?,?,?,?,?)",
                    s.getStudentId(), s.getName(), s.getUsername(), s.getPasswordHash(), s.getRegNo(),
                    s.getDepartment(), s.getYear(), s.getSemester(), now, adminId, now,
                    "ADMIN_CREATED", s.getVerificationNote());
        } catch (DatabaseException e) {
            throw uniqueToFriendly(e);
        }
        audit(adminId, "STUDENT_CREATED", s.getStudentId(), null);
    }

    /**
     * Approves a PENDING student. The rules are enforced here (not only in the window):
     *  - roster record exists and matches   -> method is ROSTER_MATCH
     *  - roster record exists but differs   -> ROSTER_OVERRIDE with a written reason
     *  - no roster record                   -> a manual method with a written note of how it was checked
     * Typing a register number alone is never enough.
     */
    public Student approveStudent(String adminId, String studentId, String method, String note) {
        requireAdmin(adminId);
        Student s = loadStudent(studentId);
        if (s == null) throw new IllegalArgumentException("Student not found.");
        if (s.getStatus() != Student.Status.PENDING) {
            throw new IllegalStateException("Only PENDING requests can be approved (this one is "
                    + s.getStatus() + ").");
        }
        RosterVerifier.Report report = RosterVerifier.check(s, findRoster(s.getRegNo()));
        String cleanNote = note == null ? "" : note.trim();
        String finalMethod;
        switch (report.result()) {
            case MATCH -> {
                finalMethod = M_ROSTER_MATCH;
                if (cleanNote.isEmpty()) cleanNote = "Name and department match the college roster";
            }
            case MISMATCH -> {
                if (!M_ROSTER_OVERRIDE.equals(method) || cleanNote.length() < 10) {
                    throw new IllegalArgumentException("The registration differs from the roster. To approve it "
                            + "you must choose 'override' and explain (at least 10 characters) how you verified the student.");
                }
                finalMethod = M_ROSTER_OVERRIDE;
            }
            default -> {
                if (!Set.of(M_ID_CARD, M_DEPT_CONFIRM, M_ERP, M_OTHER).contains(method) || cleanNote.length() < 10) {
                    throw new IllegalArgumentException("This register number is not in the roster. Choose how you "
                            + "verified the student and describe it (at least 10 characters).");
                }
                finalMethod = method;
            }
        }
        String now = LocalDateTime.now().format(STAMP);
        int changed = update("UPDATE students SET status = 'APPROVED', approved_by = ?, approved_at = ?,"
                        + " verification_method = ?, verification_note = ? WHERE student_id = ? AND status = 'PENDING'",
                adminId, now, finalMethod, cleanNote, studentId);
        if (changed != 1) throw new IllegalStateException("The request was already processed.");
        audit(adminId, "APPROVE", studentId, finalMethod);
        s.setApproval(adminId, now, finalMethod, cleanNote);
        return s;
    }

    public Student rejectStudent(String adminId, String studentId, String reason) {
        requireAdmin(adminId);
        String r = reason == null ? "" : reason.trim();
        if (r.length() < 3) throw new IllegalArgumentException("Please give a short reason for the rejection.");
        Student s = loadStudent(studentId);
        if (s == null) throw new IllegalArgumentException("Student not found.");
        String now = LocalDateTime.now().format(STAMP);
        int changed = update("UPDATE students SET status = 'REJECTED', rejected_by = ?, rejected_at = ?, reject_reason = ?"
                + " WHERE student_id = ? AND status = 'PENDING'", adminId, now, r, studentId);
        if (changed != 1) throw new IllegalStateException("Only PENDING requests can be rejected.");
        audit(adminId, "REJECT", studentId, r);
        s.setRejection(adminId, now, r);
        return s;
    }

    /** Current status text of a student straight from the database (used by tests/diagnostics). */
    public String approveStudentStatus(String studentId) {
        Student s = loadStudent(studentId);
        return s == null ? null : s.getStatus().name();
    }

    private Student loadStudent(String studentId) {
        try (PreparedStatement ps = conn.prepareStatement(STUDENT_SELECT + " WHERE student_id = ?")) {
            ps.setString(1, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? readStudent(rs) : null;
            }
        } catch (SQLException e) {
            throw new DatabaseException("Database error: " + e.getMessage(), e);
        }
    }

    private static final String STUDENT_SELECT =
            "SELECT student_id, name, username, password, reg_no, department, year, semester, status,"
          + " registered_at, approved_by, approved_at, verification_method, verification_note,"
          + " rejected_by, rejected_at, reject_reason FROM students";

    private static Student readStudent(ResultSet rs) throws SQLException {
        Student s = new Student(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4));
        s.setProfile(rs.getString(5), rs.getString(6), rs.getInt(7), rs.getInt(8));
        s.setStatus(Student.Status.valueOf(rs.getString(9)));
        s.setRegisteredAt(rs.getString(10));
        if (s.getStatus() == Student.Status.APPROVED) {
            s.setApproval(rs.getString(11), rs.getString(12), rs.getString(13), rs.getString(14));
        } else if (s.getStatus() == Student.Status.REJECTED) {
            s.setRejection(rs.getString(15), rs.getString(16), rs.getString(17));
        }
        return s;
    }

    private DatabaseException uniqueToFriendly(DatabaseException e) {
        Throwable cause = e.getCause();
        String m = String.valueOf(cause == null ? e.getMessage() : cause.getMessage());
        if (m.contains("students.reg_no")) throw new IllegalArgumentException("This register number is already registered.");
        if (m.contains("students.username")) throw new IllegalArgumentException("Username already taken.");
        if (m.contains("students.student_id")) throw new IllegalArgumentException("Student ID already exists.");
        return e;
    }

    // ---------------------------------------------------------------
    // COLLEGE ROSTER (optional)
    // ---------------------------------------------------------------

    public RosterEntry findRoster(String regNo) {
        if (regNo == null) return null;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT reg_no, name, department FROM college_roster WHERE reg_no = ?")) {
            ps.setString(1, regNo.trim().toUpperCase());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? new RosterEntry(rs.getString(1), rs.getString(2), rs.getString(3)) : null;
            }
        } catch (SQLException e) {
            throw new DatabaseException("Database error: " + e.getMessage(), e);
        }
    }

    public List<RosterEntry> listRoster() {
        List<RosterEntry> list = new ArrayList<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT reg_no, name, department FROM college_roster ORDER BY reg_no")) {
            while (rs.next()) list.add(new RosterEntry(rs.getString(1), rs.getString(2), rs.getString(3)));
        } catch (SQLException e) {
            throw new DatabaseException("Database error: " + e.getMessage(), e);
        }
        return list;
    }

    public void addRoster(String adminId, RosterEntry e) {
        requireAdmin(adminId);
        RosterEntry clean = new RosterEntry(Validator.regNo(e.regNo()), Validator.name(e.name()),
                Validator.department(e.department()));
        try {
            update("INSERT INTO college_roster (reg_no, name, department) VALUES (?,?,?)",
                    clean.regNo(), clean.name(), clean.department());
        } catch (DatabaseException ex) {
            if (String.valueOf(ex.getMessage()).contains("UNIQUE") || String.valueOf(ex.getMessage()).contains("PRIMARYKEY")) {
                throw new IllegalArgumentException("This register number is already in the roster.");
            }
            throw ex;
        }
        audit(adminId, "ROSTER_ADD", clean.regNo(), null);
    }

    public void deleteRoster(String adminId, String regNo) {
        requireAdmin(adminId);
        update("DELETE FROM college_roster WHERE reg_no = ?", regNo);
        audit(adminId, "ROSTER_DELETE", regNo, null);
    }

    /** Imports lines "regNo,name,department". Returns {added, skipped}. */
    public int[] importRoster(String adminId, List<String> csvLines) {
        requireAdmin(adminId);
        int added = 0, skipped = 0;
        for (String line : csvLines) {
            if (line.isBlank()) continue;
            String[] p = line.split(",", -1);
            try {
                if (p.length < 3) throw new IllegalArgumentException("need 3 columns");
                if (p[0].trim().equalsIgnoreCase("regno") || p[0].trim().equalsIgnoreCase("register number")) continue; // header
                addRoster(adminId, new RosterEntry(p[0].trim(), p[1].trim(), p[2].trim()));
                added++;
            } catch (IllegalArgumentException | DatabaseException e) {
                skipped++;
            }
        }
        return new int[]{added, skipped};
    }

    // ---------------------------------------------------------------
    // FEEDBACK PERIODS AND SETTINGS
    // ---------------------------------------------------------------

    public List<FeedbackPeriod> listPeriods() {
        List<FeedbackPeriod> list = new ArrayList<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT period_id, name, start_date, end_date, is_open FROM feedback_periods ORDER BY period_id DESC")) {
            while (rs.next()) {
                list.add(new FeedbackPeriod(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getInt(5) == 1));
            }
        } catch (SQLException e) {
            throw new DatabaseException("Database error: " + e.getMessage(), e);
        }
        return list;
    }

    public List<FeedbackPeriod> listOpenPeriods() {
        List<FeedbackPeriod> open = new ArrayList<>();
        for (FeedbackPeriod p : listPeriods()) if (p.open()) open.add(p);
        return open;
    }

    public void createPeriod(String adminId, String name, String start, String end) {
        requireAdmin(adminId);
        String n = name == null ? "" : name.trim();
        if (n.length() < 3 || n.length() > 60) throw new IllegalArgumentException("Period name must be 3-60 characters.");
        try {
            update("INSERT INTO feedback_periods (name, start_date, end_date, is_open) VALUES (?,?,?,1)",
                    n, blankToNull(start), blankToNull(end));
        } catch (DatabaseException e) {
            if (String.valueOf(e.getMessage()).contains("UNIQUE")) {
                throw new IllegalArgumentException("A period with this name already exists.");
            }
            throw e;
        }
        audit(adminId, "PERIOD_CREATE", n, null);
    }

    public void setPeriodOpen(String adminId, int periodId, boolean open) {
        requireAdmin(adminId);
        update("UPDATE feedback_periods SET is_open = ? WHERE period_id = ?", open ? 1 : 0, periodId);
        audit(adminId, open ? "PERIOD_OPEN" : "PERIOD_CLOSE", String.valueOf(periodId), null);
    }

    public int getMinResponses() {
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT value FROM settings WHERE key = 'min_responses'")) {
            return rs.next() ? Math.max(2, Integer.parseInt(rs.getString(1))) : 3;
        } catch (SQLException | NumberFormatException e) {
            return 3;
        }
    }

    public void setMinResponses(String adminId, int value) {
        requireAdmin(adminId);
        if (value < 2 || value > 50) throw new IllegalArgumentException("Minimum must be between 2 and 50.");
        update("INSERT INTO settings(key, value) VALUES ('min_responses', ?) "
                + "ON CONFLICT(key) DO UPDATE SET value = excluded.value", String.valueOf(value));
        audit(adminId, "SETTING_MIN_RESPONSES", String.valueOf(value), null);
    }

    // ---------------------------------------------------------------
    // ANONYMOUS FEEDBACK
    // ---------------------------------------------------------------

    /**
     * Saves one response in a single transaction:
     *  1. a "receipt" row (student, course, period) - its primary key blocks a second submission,
     *     and triggers reject non-approved students and closed periods;
     *  2. the feedback row (ratings + comment) with a random id and NO student information.
     * No timestamp is stored in either row and nothing about the submission is written to the audit log.
     */
    public void submitFeedback(String studentId, String courseCode, int periodId,
                               int teaching, int material, int communication, int support, int overall,
                               String comment)
            throws InvalidRatingException, DuplicateFeedbackException {
        for (int r : new int[]{teaching, material, communication, support, overall}) {
            if (r < 1 || r > 5) throw new InvalidRatingException("Invalid rating. Rating must be between 1 and 5.");
        }
        String cleanComment = Validator.comment(comment);

        String status = null;
        try (PreparedStatement ps = conn.prepareStatement("SELECT status FROM students WHERE student_id = ?")) {
            ps.setString(1, studentId);
            try (ResultSet rs = ps.executeQuery()) { if (rs.next()) status = rs.getString(1); }
        } catch (SQLException e) {
            throw new DatabaseException("Database error: " + e.getMessage(), e);
        }
        if (!"APPROVED".equals(status)) {
            throw new SecurityException("Only approved students can give feedback.");
        }

        boolean receiptStep = true;
        try {
            conn.setAutoCommit(false);
            try (PreparedStatement receipt = conn.prepareStatement(
                    "INSERT INTO feedback_submissions (student_id, course_code, period_id) VALUES (?,?,?)")) {
                receipt.setString(1, studentId);
                receipt.setString(2, courseCode);
                receipt.setInt(3, periodId);
                receipt.executeUpdate();
            }
            receiptStep = false;
            try (PreparedStatement fb = conn.prepareStatement(
                    "INSERT INTO feedback (feedback_id, course_code, period_id, teaching_rating, material_rating,"
                  + " communication_rating, support_rating, overall_rating, comment) VALUES (?,?,?,?,?,?,?,?,?)")) {
                fb.setString(1, UUID.randomUUID().toString());
                fb.setString(2, courseCode);
                fb.setInt(3, periodId);
                fb.setInt(4, teaching);
                fb.setInt(5, material);
                fb.setInt(6, communication);
                fb.setInt(7, support);
                fb.setInt(8, overall);
                fb.setString(9, cleanComment);
                fb.executeUpdate();
            }
            conn.commit();
        } catch (SQLException e) {
            try { conn.rollback(); } catch (SQLException ignored) { }
            String m = String.valueOf(e.getMessage());
            if (receiptStep && m.contains("UNIQUE")) {
                throw new DuplicateFeedbackException(
                        "You have already submitted feedback for this course in this feedback period.");
            }
            if (m.contains("closed")) throw new IllegalStateException("This feedback period is closed.");
            if (m.contains("approved")) throw new SecurityException("Only approved students can give feedback.");
            throw new DatabaseException("Database error: " + e.getMessage(), e);
        } finally {
            try { conn.setAutoCommit(true); } catch (SQLException ignored) { }
        }
    }

    /** Course codes this student already answered in the period (used for "Feedback Status"). */
    public Set<String> submittedCourses(String studentId, int periodId) {
        Set<String> codes = new HashSet<>();
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT course_code FROM feedback_submissions WHERE student_id = ? AND period_id = ?")) {
            ps.setString(1, studentId);
            ps.setInt(2, periodId);
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) codes.add(rs.getString(1)); }
        } catch (SQLException e) {
            throw new DatabaseException("Database error: " + e.getMessage(), e);
        }
        return codes;
    }

    public int countFeedback() {
        return queryInt("SELECT COUNT(*) FROM feedback");
    }

    /** Number of responses for a course (just a count - used in the faculty course list). */
    public int countFeedbackForCourse(String courseCode) {
        return queryInt("SELECT COUNT(*) FROM feedback WHERE course_code = ?", courseCode);
    }

    // ---------------------------------------------------------------
    // AUDIT
    // ---------------------------------------------------------------

    private void audit(String actor, String action, String target, String details) {
        try {
            update("INSERT INTO audit_log (at, actor, action, target, details) VALUES (?,?,?,?,?)",
                    LocalDateTime.now().format(STAMP), actor, action, target, details);
        } catch (DatabaseException ignored) {
            // The audit log must never block the real action.
        }
    }

    // ---------------------------------------------------------------
    // STARTUP
    // ---------------------------------------------------------------

    /** Fills the engine from the database, using the engine's own methods. */
    public void loadInto(FeedbackSystemEngine engine) {
        try (Statement st = conn.createStatement()) {

            try (ResultSet rs = st.executeQuery("SELECT admin_id, name, username, password FROM admins")) {
                while (rs.next()) {
                    engine.registerAdmin(new Admin(rs.getString(1), rs.getString(2),
                            rs.getString(3), rs.getString(4)));
                }
            }

            try (ResultSet rs = st.executeQuery("SELECT faculty_id, name, username, password FROM faculties")) {
                while (rs.next()) {
                    engine.addFaculty(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4));
                }
            }

            try (ResultSet rs = st.executeQuery(STUDENT_SELECT)) {
                while (rs.next()) {
                    engine.addStudent(readStudent(rs));
                }
            }

            try (ResultSet rs = st.executeQuery("SELECT course_code, course_name, faculty_id FROM courses")) {
                while (rs.next()) {
                    try {
                        engine.addCourse(rs.getString(1), rs.getString(2), rs.getString(3));
                    } catch (UserNotFoundException | IllegalArgumentException e) {
                        System.err.println("Skipped course " + rs.getString(1) + ": " + e.getMessage());
                    }
                }
            }
            // Feedback is intentionally NOT loaded: it is anonymous and read with SQL aggregates.
        } catch (SQLException e) {
            throw new DatabaseException("Database error: " + e.getMessage(), e);
        }
    }

    // ---------------------------------------------------------------
    // SMALL HELPERS
    // ---------------------------------------------------------------

    private int queryInt(String sql, Object... params) {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException e) {
            throw new DatabaseException("Database error: " + e.getMessage(), e);
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    @Override
    public void close() {
        try {
            conn.close();
        } catch (SQLException ignored) {
            // Nothing useful to do on shutdown.
        }
    }
}
