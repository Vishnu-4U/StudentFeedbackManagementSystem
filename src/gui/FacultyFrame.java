package gui;

import database.DatabaseManager;
import models.*;
import services.FeedbackSystemEngine;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;

class FacultyFrame extends DashboardFrame {

    private final FeedbackSystemEngine engine;
    private final DatabaseManager db;
    private final Faculty faculty;
    private final DefaultTableModel courseModel = UiUtil.readOnlyModel("Course Code", "Course Name", "Responses received");

    FacultyFrame(FeedbackSystemEngine engine, DatabaseManager db, Faculty faculty, Runnable onLogout) {
        super("Faculty Dashboard", "Welcome, " + faculty.getName() + "!", onLogout);
        this.engine = engine;
        this.db = db;
        this.faculty = faculty;

        JPanel coursesTab = new JPanel(new BorderLayout(6, 6)) {
            @Override public void addNotify() { super.addNotify(); fillCourses(); }
        };
        coursesTab.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        coursesTab.add(new JLabel("Your assigned courses. You see only anonymous, summarised results - never who wrote what."),
                BorderLayout.NORTH);
        coursesTab.add(new JScrollPane(UiUtil.table(courseModel)), BorderLayout.CENTER);
        fillCourses();

        tabs.addTab("My Courses", coursesTab);
        tabs.addTab("Anonymous Reports & Charts", new FeedbackPanel(engine, db, faculty));
    }

    private void fillCourses() {
        courseModel.setRowCount(0);
        for (Course c : engine.getCoursesByFaculty(faculty)) {
            courseModel.addRow(new Object[]{c.getCourseCode(), c.getCourseName(),
                    db.countFeedbackForCourse(c.getCourseCode())});
        }
    }
}
