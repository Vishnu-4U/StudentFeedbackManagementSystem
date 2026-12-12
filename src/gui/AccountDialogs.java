package gui;

import database.DatabaseManager;
import models.*;
import security.PasswordUtil;
import security.Validator;
import services.FeedbackSystemEngine;

import javax.swing.*;
import java.awt.*;
import java.util.TreeSet;
import java.util.UUID;

/** Registration, first-run admin setup and forced password change dialogs. */
final class AccountDialogs {

    private AccountDialogs() {}

    /** Student self-registration. The new account is saved as PENDING and cannot log in yet. */
    static boolean registerStudent(Component parent, FeedbackSystemEngine engine, DatabaseManager db) {
        JTextField studentIdField = new JTextField(20);
        JTextField name = new JTextField(20);
        JTextField regNo = new JTextField(20);
        JComboBox<String> dept = new JComboBox<>(departments(engine, db));
        dept.setEditable(true);
        dept.setSelectedItem("");
        JSpinner year = new JSpinner(new SpinnerNumberModel(1, 1, 6, 1));
        JSpinner semester = new JSpinner(new SpinnerNumberModel(1, 1, 12, 1));
        JTextField username = new JTextField(20);
        JPasswordField password = new JPasswordField(20);
        JPasswordField confirm = new JPasswordField(20);
        JLabel note = new JLabel("<html><i>Your account must be approved by an admin who checks that you belong to the<br>"
                + "college. You cannot log in or give feedback until then.</i></html>");

        while (true) {
            if (!UiUtil.showForm(parent, "Student Registration",
                    new String[]{"Student ID:", "Full name:", "Register number:", "Department:", "Year:", "Semester:",
                            "Username:", "Password:", "Confirm password:", ""},
                    new JComponent[]{studentIdField, name, regNo, dept, year, semester, username, password, confirm, note})) {
                return false;
            }
            try {
                String sid = Validator.studentId(studentIdField.getText());
                String n = Validator.name(name.getText());
                String reg = Validator.regNo(regNo.getText());
                String d = Validator.department(String.valueOf(dept.getSelectedItem()));
                int y = Validator.year((Integer) year.getValue());
                int s = Validator.semester((Integer) semester.getValue());
                String u = Validator.username(username.getText());
                String pw = new String(password.getPassword());
                if (!pw.equals(new String(confirm.getPassword()))) {
                    throw new IllegalArgumentException("The two passwords are not the same.");
                }
                Validator.password(pw, u);

                Student student = new Student(sid, n, u, PasswordUtil.hash(pw));
                student.setProfile(reg, d, y, s);
                student.setStatus(Student.Status.PENDING);
                engine.addStudent(student);               // checks duplicate username / register number
                try {
                    db.registerStudent(student);
                } catch (RuntimeException e) {
                    try { engine.removeStudent(student.getStudentId()); } catch (Exception ignored) { }
                    throw e;
                }
                UiUtil.info(parent, "Registration submitted.\nYou can log in only after an administrator has "
                        + "verified and approved your account.");
                return true;
            } catch (IllegalArgumentException | DatabaseManager.DatabaseException e) {
                UiUtil.error(parent, e.getMessage());
            }
        }
    }

    /** First start with an empty admin table: the person installing the program creates the admin. */
    static boolean setupFirstAdmin(Component parent, FeedbackSystemEngine engine, DatabaseManager db) {
        JTextField name = new JTextField(20);
        JTextField username = new JTextField(20);
        JPasswordField password = new JPasswordField(20);
        JPasswordField confirm = new JPasswordField(20);
        JLabel note = new JLabel("<html><i>No administrator exists yet. Create one now.<br>"
                + "There is no built-in default password.</i></html>");
        while (true) {
            if (!UiUtil.showForm(parent, "First-time setup: create the administrator",
                    new String[]{"", "Admin name:", "Username:", "Password:", "Confirm password:"},
                    new JComponent[]{note, name, username, password, confirm})) {
                return false;
            }
            try {
                String n = Validator.name(name.getText());
                String u = Validator.username(username.getText());
                String pw = new String(password.getPassword());
                if (!pw.equals(new String(confirm.getPassword()))) {
                    throw new IllegalArgumentException("The two passwords are not the same.");
                }
                Validator.password(pw, u);
                if (engine.isUsernameTaken(u)) throw new IllegalArgumentException("Username already taken.");
                String id = "A" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
                String hash = PasswordUtil.hash(pw);
                db.insertAdmin(id, n, u, hash, false);
                engine.registerAdmin(new Admin(id, n, u, hash));
                return true;
            } catch (IllegalArgumentException | DatabaseManager.DatabaseException e) {
                UiUtil.error(parent, e.getMessage());
            }
        }
    }

    /** Shown at login when an upgraded admin account still has the old default/weak password. */
    static boolean forcePasswordChange(Component parent, DatabaseManager db, Admin admin) {
        JPasswordField password = new JPasswordField(20);
        JPasswordField confirm = new JPasswordField(20);
        JLabel note = new JLabel("<html><i>Your password is the old default or too weak.<br>"
                + "Choose a new one to continue.</i></html>");
        while (true) {
            if (!UiUtil.showForm(parent, "Choose a new password",
                    new String[]{"", "New password:", "Confirm password:"},
                    new JComponent[]{note, password, confirm})) {
                return false;
            }
            try {
                String pw = new String(password.getPassword());
                if (!pw.equals(new String(confirm.getPassword()))) {
                    throw new IllegalArgumentException("The two passwords are not the same.");
                }
                Validator.password(pw, admin.getUsername());
                if (PasswordUtil.verify(pw, admin.getPasswordHash()) || pw.equals("admin123")) {
                    throw new IllegalArgumentException("Choose a password different from the old one.");
                }
                String hash = PasswordUtil.hash(pw);
                db.changeAdminPassword(admin.getUserId(), hash);
                admin.setPasswordHash(hash);
                return true;
            } catch (IllegalArgumentException | DatabaseManager.DatabaseException e) {
                UiUtil.error(parent, e.getMessage());
            }
        }
    }

    private static String[] departments(FeedbackSystemEngine engine, DatabaseManager db) {
        TreeSet<String> set = new TreeSet<>();
        set.add("");
        for (RosterEntry e : db.listRoster()) set.add(e.department());
        for (Student s : engine.getAllStudents()) if (s.getDepartment() != null) set.add(s.getDepartment());
        return set.toArray(new String[0]);
    }
}
