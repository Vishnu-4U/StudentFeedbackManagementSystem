package gui;

import database.DatabaseManager;
import models.Student;
import services.FeedbackSystemEngine;

import javax.swing.*;
import java.awt.*;

/** Admin tab "Summary": counts for a quick overview. */
class AdminSummaryPanel extends JPanel implements Refreshable {

    private final FeedbackSystemEngine engine;
    private final DatabaseManager db;
    private final JLabel text = new JLabel();

    AdminSummaryPanel(FeedbackSystemEngine engine, DatabaseManager db) {
        this.engine = engine;
        this.db = db;
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        text.setVerticalAlignment(SwingConstants.TOP);
        add(text, BorderLayout.CENTER);
        refresh();
    }

    @Override
    public void refresh() {
        int pending = engine.getStudentsByStatus(Student.Status.PENDING).size();
        text.setText("<html><body style='font-size:13px'>"
                + "<h2>System summary</h2>"
                + "<table cellpadding='4'>"
                + row("Students waiting for approval", pending + (pending > 0 ? "  &larr; open 'Student Approval Requests'" : ""))
                + row("Approved students", engine.getStudentsByStatus(Student.Status.APPROVED).size())
                + row("Rejected students", engine.getStudentsByStatus(Student.Status.REJECTED).size())
                + row("Faculty members", engine.getAllFaculties().size())
                + row("Courses", engine.getAllCourses().size())
                + row("College roster entries", db.listRoster().size())
                + row("Open feedback periods", db.listOpenPeriods().size())
                + row("Anonymous feedback responses", db.countFeedback())
                + row("Minimum responses before results show", db.getMinResponses())
                + "</table></body></html>");
    }

    private static String row(String label, Object value) {
        return "<tr><td>" + label + ":</td><td><b>" + value + "</b></td></tr>";
    }
}
