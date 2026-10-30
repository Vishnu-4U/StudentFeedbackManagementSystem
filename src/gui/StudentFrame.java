package gui;

import database.DatabaseManager;
import exceptions.*;
import models.*;
import services.FeedbackSystemEngine;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.Set;

class StudentFrame extends DashboardFrame {

    private final FeedbackSystemEngine engine;
    private final DatabaseManager db;
    private final Student student;

    private final JComboBox<Course> courseBox = new JComboBox<>();
    private final JComboBox<FeedbackPeriod> periodBox = new JComboBox<>();
    private final JSpinner teachingSpinner = new JSpinner(new SpinnerNumberModel(5, 1, 5, 1));
    private final JSpinner materialSpinner = new JSpinner(new SpinnerNumberModel(5, 1, 5, 1));
    private final JSpinner communicationSpinner = new JSpinner(new SpinnerNumberModel(5, 1, 5, 1));
    private final JSpinner supportSpinner = new JSpinner(new SpinnerNumberModel(5, 1, 5, 1));
    private final JSpinner overallSpinner = new JSpinner(new SpinnerNumberModel(5, 1, 5, 1));
    private final JTextArea commentArea = new JTextArea(5, 30);
    private final JButton submitButton = new JButton("Submit Feedback");
    private final JLabel periodInfo = new JLabel(" ");

    private final JComboBox<FeedbackPeriod> statusPeriodBox = new JComboBox<>();
    private final DefaultTableModel statusModel = UiUtil.readOnlyModel("Course Code", "Course Name", "Faculty", "Status");

    StudentFrame(FeedbackSystemEngine engine, DatabaseManager db, Student student, Runnable onLogout) {
        super("Student Dashboard", "Welcome, " + student.getName() + "!", onLogout);
        this.engine = engine;
        this.db = db;
        this.student = student;

        tabs.addTab("Profile", buildProfileTab());
        tabs.addTab("Courses", buildCoursesTab());
        tabs.addTab("Submit Feedback", buildFeedbackTab());
        tabs.addTab("Feedback Status", buildStatusTab());
        tabs.addTab("Help", buildHelpTab());
    }

    private JPanel buildProfileTab() {
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(6, 8, 6, 8);
        g.anchor = GridBagConstraints.WEST;
        String[][] rows = {
                {"Name", student.getName()},
                {"Register number", nz(student.getRegNo())},
                {"Department", nz(student.getDepartment())},
                {"Year", student.getYear() > 0 ? String.valueOf(student.getYear()) : "-"},
                {"Semester", student.getSemester() > 0 ? String.valueOf(student.getSemester()) : "-"},
                {"Username", student.getUsername()},
                {"Account status", student.getStatus().name()},
                {"Approved on", nz(student.getApprovedAt())}};
        for (int i = 0; i < rows.length; i++) {
            g.gridx = 0; g.gridy = i; form.add(new JLabel(rows[i][0] + ":"), g);
            g.gridx = 1; JLabel v = new JLabel(rows[i][1]); v.setFont(v.getFont().deriveFont(Font.BOLD)); form.add(v, g);
        }
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        panel.add(form, BorderLayout.NORTH);
        return panel;
    }

    private static String nz(String s) { return s == null || s.isBlank() ? "-" : s; }

    private JPanel buildCoursesTab() {
        DefaultTableModel model = UiUtil.readOnlyModel("Course Code", "Course Name", "Faculty");
        UiUtil.fillCourseTable(model, engine);

        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        panel.add(new JScrollPane(UiUtil.table(model)), BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildFeedbackTab() {
        for (Course c : engine.getAllCourses()) {
            courseBox.addItem(c);
        }
        UiUtil.setLabels(courseBox, c -> c.getCourseCode() + " - " + c.getCourseName());
        UiUtil.setLabels(periodBox, p -> p.name());
        loadOpenPeriods();

        commentArea.setLineWrap(true);
        commentArea.setWrapStyleWord(true);
        submitButton.addActionListener(e -> submitFeedback());

        JLabel privacy = new JLabel("<html><b>Anonymous:</b> faculty and admins never see your name, register number "
                + "or username next to your answers.<br>The system only records <i>that</i> you answered a course "
                + "(to stop double submissions).<br>Do not write your name or anything that identifies you in the comment."
                + "</html>");
        privacy.setForeground(new Color(30, 90, 30));

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(5, 6, 5, 6);
        g.anchor = GridBagConstraints.NORTHWEST;

        int y = 0;
        g.gridx = 0; g.gridy = y; g.gridwidth = 2; form.add(privacy, g); g.gridwidth = 1; y++;
        y = row(form, g, y, "Course:", courseBox);
        y = row(form, g, y, "Feedback period:", periodBox);
        y = row(form, g, y, "Teaching (1-5):", teachingSpinner);
        y = row(form, g, y, "Course material (1-5):", materialSpinner);
        y = row(form, g, y, "Communication (1-5):", communicationSpinner);
        y = row(form, g, y, "Student support (1-5):", supportSpinner);
        y = row(form, g, y, "Overall (1-5):", overallSpinner);

        g.gridx = 0; g.gridy = y; g.fill = GridBagConstraints.NONE; g.weightx = 0;
        form.add(new JLabel("Comments (optional):"), g);
        g.gridx = 1; g.fill = GridBagConstraints.BOTH; g.weightx = 1; g.weighty = 1;
        form.add(new JScrollPane(commentArea), g);
        y++;
        g.gridx = 1; g.gridy = y; g.fill = GridBagConstraints.NONE; g.weighty = 0;
        form.add(submitButton, g);
        y++;
        g.gridy = y; form.add(periodInfo, g);

        JPanel panel = new JPanel(new BorderLayout());
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        panel.add(form, BorderLayout.CENTER);
        return panel;
    }

    private static int row(JPanel form, GridBagConstraints g, int y, String label, JComponent field) {
        g.gridx = 0; g.gridy = y; g.fill = GridBagConstraints.NONE; g.weightx = 0;
        form.add(new JLabel(label), g);
        g.gridx = 1; g.fill = field instanceof JComboBox ? GridBagConstraints.HORIZONTAL : GridBagConstraints.NONE;
        g.weightx = 1;
        form.add(field, g);
        return y + 1;
    }

    private void loadOpenPeriods() {
        periodBox.removeAllItems();
        for (FeedbackPeriod p : db.listOpenPeriods()) periodBox.addItem(p);
        boolean any = periodBox.getItemCount() > 0;
        submitButton.setEnabled(any);
        periodInfo.setText(any ? " " : "No feedback period is open right now. Please come back later.");
    }

    private void submitFeedback() {
        Course course = (Course) courseBox.getSelectedItem();
        FeedbackPeriod period = (FeedbackPeriod) periodBox.getSelectedItem();
        if (course == null) {
            UiUtil.error(this, "No courses available.");
            return;
        }
        if (period == null) {
            UiUtil.error(this, "No feedback period is open.");
            return;
        }
        try {
            db.submitFeedback(student.getStudentId(), course.getCourseCode(), period.id(),
                    (Integer) teachingSpinner.getValue(), (Integer) materialSpinner.getValue(),
                    (Integer) communicationSpinner.getValue(), (Integer) supportSpinner.getValue(),
                    (Integer) overallSpinner.getValue(), commentArea.getText());
            UiUtil.info(this, "Feedback submitted successfully. Thank you!");
            commentArea.setText("");
            AppEvents.fireFeedbackChanged();         // open charts redraw from the database
            fillStatus();
        } catch (InvalidRatingException | DuplicateFeedbackException | IllegalArgumentException
                 | IllegalStateException | SecurityException | DatabaseManager.DatabaseException e) {
            UiUtil.error(this, e.getMessage());
        }
    }

    private JPanel buildStatusTab() {
        for (FeedbackPeriod p : db.listPeriods()) statusPeriodBox.addItem(p);
        statusPeriodBox.addActionListener(e -> fillStatus());
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Period:"));
        top.add(statusPeriodBox);

        JPanel panel = new JPanel(new BorderLayout(6, 6)) {
            @Override public void addNotify() { super.addNotify(); fillStatus(); }
        };
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        panel.add(top, BorderLayout.NORTH);
        panel.add(new JScrollPane(UiUtil.table(statusModel)), BorderLayout.CENTER);
        fillStatus();
        return panel;
    }

    private void fillStatus() {
        statusModel.setRowCount(0);
        FeedbackPeriod p = (FeedbackPeriod) statusPeriodBox.getSelectedItem();
        if (p == null) return;
        Set<String> done = db.submittedCourses(student.getStudentId(), p.id());
        for (Course c : engine.getAllCourses()) {
            statusModel.addRow(new Object[]{c.getCourseCode(), c.getCourseName(),
                    c.getAssignedFaculty().getName(), done.contains(c.getCourseCode()) ? "Submitted" : "Not submitted"});
        }
    }

    private JPanel buildHelpTab() {
        JTextArea help = new JTextArea("""
                HOW THIS WORKS

                1. Submit Feedback: pick a course and an open feedback period, give 1-5 for teaching,
                   course material, communication, student support and overall, add an optional comment.
                2. You can answer each course once per feedback period. A second attempt is refused.
                3. Feedback Status shows which courses you have already answered (it never shows what you wrote).

                PRIVACY
                - Your answers are stored without your name, register number or username.
                - Faculty and admins only see summaries, charts and comments. Results are shown only when
                  enough students have answered, so that nobody can be picked out from a tiny group.
                - Comments are free text: do not write anything that identifies you.
                - The database does keep a separate note that you answered a course (no ratings, no time) to
                  prevent double submissions. Someone with direct access to the database file and special
                  tools could study that file, so the system is anonymous in the application but not
                  protected against a person with full control of the database.

                PROBLEMS
                Contact the college office or the administrator.""");
        help.setEditable(false);
        help.setLineWrap(true);
        help.setWrapStyleWord(true);
        help.setMargin(new Insets(12, 12, 12, 12));
        JPanel panel = new JPanel(new BorderLayout());
        panel.add(new JScrollPane(help), BorderLayout.CENTER);
        return panel;
    }
}
