package gui;

import database.DatabaseManager;
import exceptions.*;
import models.*;
import security.PasswordUtil;
import security.Validator;
import services.FeedbackSystemEngine;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

class AdminFrame extends DashboardFrame {

    private final FeedbackSystemEngine engine;
    private final DatabaseManager db;

    private final DefaultTableModel courseModel = UiUtil.readOnlyModel("Course Code", "Course Name", "Faculty");
    private final DefaultTableModel facultyModel = UiUtil.readOnlyModel("Faculty ID", "Name", "Username");
    private final DefaultTableModel studentModel = UiUtil.readOnlyModel("Student ID", "Name", "Register No",
            "Department", "Year", "Semester", "Username", "Status", "Approved By", "Approved At", "How Verified");
    private final JTable courseTable = UiUtil.table(courseModel);
    private final JTable facultyTable = UiUtil.table(facultyModel);
    private final JTable studentTable = UiUtil.table(studentModel);
    private final FeedbackPanel feedbackPanel;
    private final Admin admin;
    private final AdminSummaryPanel summaryPanel;
    private final JComboBox<String> studentFilter = new JComboBox<>(new String[]{"All (approved + rejected)", "Approved", "Rejected"});

    AdminFrame(FeedbackSystemEngine engine, DatabaseManager db, Admin admin, Runnable onLogout) {
        super("Admin Dashboard", "Welcome, " + admin.getName() + "!", onLogout);
        this.engine = engine;
        this.db = db;
        this.admin = admin;
        this.feedbackPanel = new FeedbackPanel(engine, db, admin);
        this.summaryPanel = new AdminSummaryPanel(engine, db, admin);

        tabs.addTab("Summary", summaryPanel);
        tabs.addTab("Student Approval Requests", new ApprovalPanel(engine, db, admin, this::refreshAll));
        tabs.addTab("Students", studentsTab());
        tabs.addTab("College Roster", new RosterPanel(db, admin));
        tabs.addTab("Feedback Analytics", feedbackPanel);
        tabs.addTab("Courses", crudTab(courseTable, this::addCourse, this::removeCourse));
        tabs.addTab("Faculty", crudTab(facultyTable, this::addFaculty, this::removeFaculty));
        tabs.addTab("Feedback Periods", new PeriodsPanel(db, admin));

        refreshAll();
    }

    // ---------------------------------------------------------------
    // LAYOUT / REFRESH
    // ---------------------------------------------------------------

    private JPanel crudTab(JTable table, Runnable onAdd, Runnable onRemove) {
        JButton add = new JButton("Add");
        add.addActionListener(e -> onAdd.run());
        JButton remove = new JButton("Remove Selected");
        remove.addActionListener(e -> onRemove.run());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(add);
        buttons.add(remove);

        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        panel.add(buttons, BorderLayout.NORTH);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);
        return panel;
    }

    private JPanel studentsTab() {
        JButton add = new JButton("Add Student");
        add.addActionListener(e -> addStudent());
        JButton remove = new JButton("Remove Selected");
        remove.addActionListener(e -> removeStudent());
        studentFilter.addActionListener(e -> fillStudents());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(add);
        buttons.add(remove);
        buttons.add(new JLabel("   Show:"));
        buttons.add(studentFilter);

        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        panel.add(buttons, BorderLayout.NORTH);
        panel.add(new JScrollPane(studentTable), BorderLayout.CENTER);
        return panel;
    }

    private void fillStudents() {
        studentModel.setRowCount(0);
        int f = studentFilter.getSelectedIndex();
        for (Student s : engine.getAllStudents()) {
            if (s.getStatus() == Student.Status.PENDING) continue;       // pending ones live in the approval tab
            if (f == 1 && s.getStatus() != Student.Status.APPROVED) continue;
            if (f == 2 && s.getStatus() != Student.Status.REJECTED) continue;
            studentModel.addRow(new Object[]{s.getStudentId(), s.getName(), nz(s.getRegNo()), nz(s.getDepartment()),
                    s.getYear() > 0 ? s.getYear() : "-", s.getSemester() > 0 ? s.getSemester() : "-",
                    s.getUsername(), s.getStatus(), nz(s.getApprovedBy()), nz(s.getApprovedAt()),
                    nz(s.getVerificationMethod())});
        }
    }

    private static String nz(String v) { return v == null || v.isBlank() ? "-" : v; }

    private void refreshAll() {
        UiUtil.fillCourseTable(courseModel, engine);

        facultyModel.setRowCount(0);
        for (Faculty f : engine.getAllFaculties()) {
            facultyModel.addRow(new Object[]{f.getFacultyId(), f.getName(), f.getUsername()});
        }

        fillStudents();
        summaryPanel.refresh();
        feedbackPanel.refresh();
    }

    // ---------------------------------------------------------------
    // COURSES
    // ---------------------------------------------------------------

    private void addCourse() {
        List<Faculty> faculties = engine.getAllFaculties();
        if (faculties.isEmpty()) {
            UiUtil.error(this, "No faculties available. Add a faculty first.");
            return;
        }

        JTextField code = new JTextField(18);
        JTextField name = new JTextField(18);
        JComboBox<Faculty> facultyBox = new JComboBox<>(faculties.toArray(new Faculty[0]));
        UiUtil.setLabels(facultyBox, f -> f.getFacultyId() + " - " + f.getName());

        if (!UiUtil.showForm(this, "Add Course",
                new String[]{"Course Code:", "Course Name:", "Faculty:"},
                new JComponent[]{code, name, facultyBox})) {
            return;
        }

        String courseCode = code.getText().trim();
        String courseName = name.getText().trim();
        Faculty faculty = (Faculty) facultyBox.getSelectedItem();
        if (courseCode.isEmpty() || courseName.isEmpty()) {
            UiUtil.error(this, "Course code and name cannot be empty.");
            return;
        }

        try {
            engine.addCourse(courseCode, courseName, faculty.getFacultyId());
            db.insertCourse(courseCode, courseName, faculty.getFacultyId());
            refreshAll();
        } catch (UserNotFoundException | IllegalArgumentException | DatabaseManager.DatabaseException e) {
            UiUtil.error(this, e.getMessage());
        }
    }

    private void removeCourse() {
        String code = UiUtil.selectedId(this, courseTable);
        if (code == null || !UiUtil.confirm(this, "Remove course " + code + " and its feedback?")) {
            return;
        }
        try {
            engine.removeCourse(code);
            db.deleteCourse(code);
            refreshAll();
        } catch (CourseNotFoundException | DatabaseManager.DatabaseException e) {
            UiUtil.error(this, e.getMessage());
        }
    }

    // ---------------------------------------------------------------
    // FACULTY
    // ---------------------------------------------------------------

    private void addFaculty() {
        JTextField id = new JTextField(18);
        JTextField name = new JTextField(18);
        JTextField username = new JTextField(18);
        JPasswordField password = new JPasswordField(18);

        if (!UiUtil.showForm(this, "Add Faculty",
                new String[]{"Faculty ID:", "Faculty Name:", "Username:", "Password:"},
                new JComponent[]{id, name, username, password})) {
            return;
        }

        String fId = id.getText().trim();
        String fName = name.getText().trim();
        String fUser = username.getText().trim();
        String fPass = new String(password.getPassword()).trim();
        if (fId.isEmpty() || fName.isEmpty() || fUser.isEmpty() || fPass.isEmpty()) {
            UiUtil.error(this, "All fields are required.");
            return;
        }

        try {
            fName = Validator.name(fName);
            fUser = Validator.username(fUser);
            Validator.password(fPass, fUser);
            String hash = PasswordUtil.hash(fPass);            // only the salted hash is stored
            engine.addFaculty(fId, fName, fUser, hash);
            db.insertFaculty(fId, fName, fUser, hash);
            refreshAll();
        } catch (IllegalArgumentException | DatabaseManager.DatabaseException e) {
            UiUtil.error(this, e.getMessage());
        }
    }

    private void removeFaculty() {
        String id = UiUtil.selectedId(this, facultyTable);
        if (id == null || !UiUtil.confirm(this,
                "Remove faculty " + id + " and all of their courses and feedback?")) {
            return;
        }
        try {
            // Remove their courses from the engine first so it matches the database,
            // which deletes them automatically (ON DELETE CASCADE).
            Faculty faculty = engine.findFacultyById(id);
            if (faculty != null) {
                for (Course c : new ArrayList<>(engine.getCoursesByFaculty(faculty))) {
                    engine.removeCourse(c.getCourseCode());
                }
            }
            engine.removeFaculty(id);
            db.deleteFaculty(id);
            refreshAll();
        } catch (UserNotFoundException | CourseNotFoundException | DatabaseManager.DatabaseException e) {
            UiUtil.error(this, e.getMessage());
        }
    }

    // ---------------------------------------------------------------
    // STUDENTS
    // ---------------------------------------------------------------

    private void addStudent() {
        JTextField id = new JTextField(18);
        JTextField name = new JTextField(18);
        JTextField regNo = new JTextField(18);
        JTextField dept = new JTextField(18);
        JSpinner year = new JSpinner(new SpinnerNumberModel(1, 1, 6, 1));
        JSpinner semester = new JSpinner(new SpinnerNumberModel(1, 1, 12, 1));
        JTextField username = new JTextField(18);
        JPasswordField password = new JPasswordField(18);

        if (!UiUtil.showForm(this, "Add Student (you vouch that this person belongs to the college)",
                new String[]{"Student ID:", "Student Name:", "Register number:", "Department:", "Year:", "Semester:",
                        "Username:", "Password:"},
                new JComponent[]{id, name, regNo, dept, year, semester, username, password})) {
            return;
        }

        String sId = id.getText().trim();
        String sPass = new String(password.getPassword()).trim();
        if (sId.isEmpty()) {
            UiUtil.error(this, "Student ID is required.");
            return;
        }

        Student student = null;
        try {
            String sName = Validator.name(name.getText());
            String sUser = Validator.username(username.getText());
            Validator.password(sPass, sUser);
            student = new Student(sId, sName, sUser, PasswordUtil.hash(sPass));
            student.setProfile(Validator.regNo(regNo.getText()), Validator.department(dept.getText()),
                    Validator.year((Integer) year.getValue()), Validator.semester((Integer) semester.getValue()));
            engine.addStudent(student);
            db.insertStudentByAdmin(admin.getUserId(), student);   // also records who created/approved it
            refreshAll();
        } catch (IllegalArgumentException | DatabaseManager.DatabaseException e) {
            if (student != null) {
                try { engine.removeStudent(student.getStudentId()); } catch (UserNotFoundException ignored) { }
            }
            UiUtil.error(this, e.getMessage());
        }
    }

    private void removeStudent() {
        String id = UiUtil.selectedId(this, studentTable);
        if (id == null || !UiUtil.confirm(this, "Remove student " + id + " and their feedback?")) {
            return;
        }
        try {
            engine.removeStudent(id);
            db.deleteStudent(id);
            refreshAll();
        } catch (UserNotFoundException | DatabaseManager.DatabaseException e) {
            UiUtil.error(this, e.getMessage());
        }
    }
}
