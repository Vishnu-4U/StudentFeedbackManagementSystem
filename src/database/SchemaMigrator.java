package database;

import security.PasswordUtil;
import security.Validator;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Creates the current schema (version 2) and upgrades an old database in place.
 *
 *  Version 0 = original project (plain-text passwords, feedback linked to student_id)
 *  Version 2 = hashed passwords, student registration/approval, anonymous feedback, periods, roster
 *
 * Before an old database is touched it is copied to backups/. The whole upgrade runs in one
 * transaction: if anything fails nothing is changed.
 */
final class SchemaMigrator {

    static final int VERSION = 2;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private SchemaMigrator() {}

    /** Result text shown to the user / logged, or null when nothing had to be migrated. */
    static String prepare(Connection conn, String dbFile) throws SQLException, IOException {
        int version = scalarInt(conn, "PRAGMA user_version");
        boolean legacy = tableExists(conn, "students");

        if (version >= VERSION) {
            createTables(conn);            // harmless: IF NOT EXISTS
            createTriggers(conn);
            return null;
        }
        if (!legacy) {                     // brand-new, empty database
            conn.setAutoCommit(false);
            try {
                createTables(conn);
                createTriggers(conn);
                ensureDefaultPeriodAndSettings(conn);
                setVersion(conn);
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
            return null;
        }

        Path backup = backup(dbFile);
        migrateLegacy(conn);
        return "Database upgraded to version " + VERSION + ". Backup of the old file: " + backup;
    }

    // ---------------------------------------------------------------
    // BACKUP
    // ---------------------------------------------------------------

    private static Path backup(String dbFile) throws IOException {
        Path source = Paths.get(dbFile).toAbsolutePath();
        Path dir = source.getParent() == null ? Paths.get("backups") : source.getParent().resolve("backups");
        Files.createDirectories(dir);
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        Path target = dir.resolve("feedback_backup_" + stamp + "_before_v" + VERSION + ".db");
        Files.copy(source, target, StandardCopyOption.COPY_ATTRIBUTES);
        if (Files.size(source) != Files.size(target)) {
            throw new IOException("Backup file size differs from the database - upgrade cancelled.");
        }
        return target;
    }

    // ---------------------------------------------------------------
    // CURRENT SCHEMA
    // ---------------------------------------------------------------

    static String studentsDdl(String table) {
        return "CREATE TABLE IF NOT EXISTS " + table + " ("
             + " student_id TEXT PRIMARY KEY,"
             + " name TEXT NOT NULL,"
             + " username TEXT NOT NULL UNIQUE,"
             + " password TEXT NOT NULL,"
             + " reg_no TEXT, department TEXT, year INTEGER, semester INTEGER,"
             + " status TEXT NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED')),"
             + " registered_at TEXT NOT NULL,"
             + " approved_by TEXT, approved_at TEXT, verification_method TEXT, verification_note TEXT,"
             + " rejected_by TEXT, rejected_at TEXT, reject_reason TEXT,"
             + " CHECK (status <> 'APPROVED' OR (approved_by IS NOT NULL AND approved_at IS NOT NULL"
             + "        AND verification_method IS NOT NULL)))";
    }

    static void createTables(Connection c) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute("""
                CREATE TABLE IF NOT EXISTS admins (
                    admin_id TEXT PRIMARY KEY,
                    name     TEXT NOT NULL,
                    username TEXT NOT NULL UNIQUE,
                    password TEXT NOT NULL,
                    must_change_password INTEGER NOT NULL DEFAULT 0)""");
            st.execute("""
                CREATE TABLE IF NOT EXISTS faculties (
                    faculty_id TEXT PRIMARY KEY,
                    name       TEXT NOT NULL,
                    username   TEXT NOT NULL UNIQUE,
                    password   TEXT NOT NULL)""");
            st.execute(studentsDdl("students"));
            st.execute("CREATE UNIQUE INDEX IF NOT EXISTS ux_students_regno ON students(reg_no) WHERE reg_no IS NOT NULL");
            st.execute("""
                CREATE TABLE IF NOT EXISTS courses (
                    course_code TEXT PRIMARY KEY,
                    course_name TEXT NOT NULL,
                    faculty_id  TEXT NOT NULL,
                    FOREIGN KEY (faculty_id) REFERENCES faculties(faculty_id) ON DELETE CASCADE)""");
            st.execute("""
                CREATE TABLE IF NOT EXISTS college_roster (
                    reg_no     TEXT PRIMARY KEY,
                    name       TEXT NOT NULL,
                    department TEXT NOT NULL)""");
            st.execute("""
                CREATE TABLE IF NOT EXISTS feedback_periods (
                    period_id  INTEGER PRIMARY KEY AUTOINCREMENT,
                    name       TEXT NOT NULL UNIQUE,
                    start_date TEXT,
                    end_date   TEXT,
                    is_open    INTEGER NOT NULL DEFAULT 1 CHECK (is_open IN (0,1)))""");
            // The feedback content. NO student column. Random text key + WITHOUT ROWID means the
            // file does not even keep the order in which responses were added.
            st.execute("""
                CREATE TABLE IF NOT EXISTS feedback (
                    feedback_id          TEXT PRIMARY KEY,
                    course_code          TEXT NOT NULL,
                    period_id            INTEGER NOT NULL,
                    teaching_rating      INTEGER NOT NULL CHECK (teaching_rating BETWEEN 1 AND 5),
                    material_rating      INTEGER NOT NULL CHECK (material_rating BETWEEN 1 AND 5),
                    communication_rating INTEGER CHECK (communication_rating BETWEEN 1 AND 5),
                    support_rating       INTEGER CHECK (support_rating BETWEEN 1 AND 5),
                    overall_rating       INTEGER CHECK (overall_rating BETWEEN 1 AND 5),
                    comment              TEXT NOT NULL DEFAULT '',
                    is_legacy            INTEGER NOT NULL DEFAULT 0,
                    CHECK (is_legacy = 1 OR (communication_rating IS NOT NULL
                           AND support_rating IS NOT NULL AND overall_rating IS NOT NULL)),
                    FOREIGN KEY (course_code) REFERENCES courses(course_code) ON DELETE CASCADE,
                    FOREIGN KEY (period_id)   REFERENCES feedback_periods(period_id)) WITHOUT ROWID""");
            // Only "this student already answered this course in this period" - no ratings, no
            // timestamp, and no link to the feedback row. The primary key is the duplicate guard.
            st.execute("""
                CREATE TABLE IF NOT EXISTS feedback_submissions (
                    student_id  TEXT NOT NULL,
                    course_code TEXT NOT NULL,
                    period_id   INTEGER NOT NULL,
                    PRIMARY KEY (student_id, course_code, period_id),
                    FOREIGN KEY (student_id)  REFERENCES students(student_id) ON DELETE CASCADE,
                    FOREIGN KEY (course_code) REFERENCES courses(course_code) ON DELETE CASCADE,
                    FOREIGN KEY (period_id)   REFERENCES feedback_periods(period_id)) WITHOUT ROWID""");
            st.execute("""
                CREATE TABLE IF NOT EXISTS settings (
                    key   TEXT PRIMARY KEY,
                    value TEXT NOT NULL)""");
            st.execute("""
                CREATE TABLE IF NOT EXISTS audit_log (
                    log_id  INTEGER PRIMARY KEY AUTOINCREMENT,
                    at      TEXT NOT NULL,
                    actor   TEXT NOT NULL,
                    action  TEXT NOT NULL,
                    target  TEXT,
                    details TEXT)""");
        }
    }

    static void createTriggers(Connection c) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute("""
                CREATE TRIGGER IF NOT EXISTS trg_submission_student_approved
                BEFORE INSERT ON feedback_submissions
                WHEN (SELECT status FROM students WHERE student_id = NEW.student_id) IS NOT 'APPROVED'
                BEGIN SELECT RAISE(ABORT, 'Only approved students can give feedback'); END""");
            st.execute("""
                CREATE TRIGGER IF NOT EXISTS trg_submission_period_open
                BEFORE INSERT ON feedback_submissions
                WHEN (SELECT is_open FROM feedback_periods WHERE period_id = NEW.period_id) IS NOT 1
                BEGIN SELECT RAISE(ABORT, 'This feedback period is closed'); END""");
        }
    }

    private static void ensureDefaultPeriodAndSettings(Connection c) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute("INSERT OR IGNORE INTO settings(key, value) VALUES ('min_responses', '3')");
        }
        if (scalarInt(c, "SELECT COUNT(*) FROM feedback_periods WHERE is_open = 1") == 0
                && scalarInt(c, "SELECT COUNT(*) FROM feedback_periods WHERE name LIKE 'Feedback %'") == 0) {
            LocalDate today = LocalDate.now();
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO feedback_periods(name, start_date, is_open) VALUES (?, ?, 1)")) {
                ps.setString(1, "Feedback " + today.getYear() + "-" + String.format("%02d", today.getMonthValue()));
                ps.setString(2, today.toString());
                ps.executeUpdate();
            }
        }
    }

    private static void setVersion(Connection c) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute("PRAGMA user_version = " + VERSION);
        }
    }

    // ---------------------------------------------------------------
    // UPGRADE FROM THE ORIGINAL DATABASE
    // ---------------------------------------------------------------

    private record OldFeedback(String studentId, String course, int teaching, int material, String comment) {}

    private static void migrateLegacy(Connection c) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute("PRAGMA foreign_keys = OFF");     // needed to rebuild a table; checked again below
        }
        c.setAutoCommit(false);
        try {
            // 1. Read the old feedback (it is linked to student ids) and drop that table.
            List<OldFeedback> old = new ArrayList<>();
            if (tableExists(c, "feedback")) {
                try (Statement st = c.createStatement();
                     ResultSet rs = st.executeQuery(
                             "SELECT student_id, course_code, teaching_rating, material_rating, comment FROM feedback")) {
                    while (rs.next()) {
                        old.add(new OldFeedback(rs.getString(1), rs.getString(2), rs.getInt(3),
                                rs.getInt(4), rs.getString(5) == null ? "" : rs.getString(5)));
                    }
                }
                try (Statement st = c.createStatement()) {
                    st.execute("DROP TABLE feedback");
                }
            }

            // 2. Rebuild students with the new columns. Existing students were created by an
            //    admin, so they stay APPROVED (nobody loses access).
            String now = LocalDateTime.now().format(STAMP);
            try (Statement st = c.createStatement()) {
                st.execute(studentsDdl("students_new"));
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO students_new (student_id, name, username, password, status, registered_at,"
                      + " approved_by, approved_at, verification_method, verification_note)"
                      + " SELECT student_id, name, username, password, 'APPROVED', ?, 'MIGRATION', ?,"
                      + " 'LEGACY_ADMIN_CREATED', 'Account existed before the approval workflow was added'"
                      + " FROM students")) {
                    ps.setString(1, now);
                    ps.setString(2, now);
                    ps.executeUpdate();
                }
                st.execute("DROP TABLE students");
                st.execute("ALTER TABLE students_new RENAME TO students");
            }

            // 3. admins: add the "must change password" flag, then create every missing new table.
            if (!columnExists(c, "admins", "must_change_password")) {
                try (Statement st = c.createStatement()) {
                    st.execute("ALTER TABLE admins ADD COLUMN must_change_password INTEGER NOT NULL DEFAULT 0");
                }
            }
            createTables(c);
            ensureDefaultPeriodAndSettings(c);

            // 4. Hash every plain-text password. An admin still using the old shipped default
            //    (or any password that fails the new rules) must choose a new one at next login.
            hashPasswords(c, "admins", "admin_id", true);
            hashPasswords(c, "faculties", "faculty_id", false);
            hashPasswords(c, "students", "student_id", false);

            // 5. Move old feedback into the anonymous tables (in random order, no student link).
            if (!old.isEmpty()) {
                int legacyPeriod;
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO feedback_periods(name, is_open) VALUES ('Legacy (before feedback periods)', 0)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        keys.next();
                        legacyPeriod = keys.getInt(1);
                    }
                }
                Collections.shuffle(old);
                try (PreparedStatement receipt = c.prepareStatement(
                             "INSERT INTO feedback_submissions(student_id, course_code, period_id) VALUES (?,?,?)");
                     PreparedStatement fb = c.prepareStatement(
                             "INSERT INTO feedback(feedback_id, course_code, period_id, teaching_rating,"
                           + " material_rating, comment, is_legacy) VALUES (?,?,?,?,?,?,1)")) {
                    for (OldFeedback o : old) {
                        receipt.setString(1, o.studentId());
                        receipt.setString(2, o.course());
                        receipt.setInt(3, legacyPeriod);
                        receipt.executeUpdate();
                        fb.setString(1, UUID.randomUUID().toString());
                        fb.setString(2, o.course());
                        fb.setInt(3, legacyPeriod);
                        fb.setInt(4, o.teaching());
                        fb.setInt(5, o.material());
                        fb.setString(6, o.comment());
                        fb.executeUpdate();
                    }
                }
            }

            createTriggers(c);
            setVersion(c);

            try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("PRAGMA foreign_key_check")) {
                if (rs.next()) {
                    throw new SQLException("Foreign key check failed after upgrade (table " + rs.getString(1) + ").");
                }
            }
            c.commit();
        } catch (SQLException | RuntimeException e) {
            c.rollback();
            throw e instanceof SQLException se ? se : new SQLException(e);
        } finally {
            c.setAutoCommit(true);
            try (Statement st = c.createStatement()) {
                st.execute("PRAGMA foreign_keys = ON");
            }
        }
    }

    private static void hashPasswords(Connection c, String table, String idColumn, boolean admin) throws SQLException {
        List<String[]> rows = new ArrayList<>();
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT " + idColumn + ", password FROM " + table)) {
            while (rs.next()) rows.add(new String[]{rs.getString(1), rs.getString(2)});
        }
        for (String[] row : rows) {
            if (PasswordUtil.isHashed(row[1])) continue;
            boolean mustChange = admin && (row[1].equals("admin123") || !meetsPolicy(row[1]));
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE " + table + " SET password = ?" + (admin ? ", must_change_password = ?" : "")
                  + " WHERE " + idColumn + " = ?")) {
                ps.setString(1, PasswordUtil.hash(row[1]));
                int i = 2;
                if (admin) ps.setInt(i++, mustChange ? 1 : 0);
                ps.setString(i, row[0]);
                ps.executeUpdate();
            }
        }
    }

    private static boolean meetsPolicy(String password) {
        try {
            Validator.password(password, null);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    // ---------------------------------------------------------------
    // SMALL HELPERS
    // ---------------------------------------------------------------

    static boolean tableExists(Connection c, String table) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?")) {
            ps.setString(1, table);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static boolean columnExists(Connection c, String table, String column) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) return true;
            }
        }
        return false;
    }

    private static int scalarInt(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }
}
