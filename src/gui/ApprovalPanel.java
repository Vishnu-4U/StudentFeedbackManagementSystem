package gui;

import database.DatabaseManager;
import models.*;
import services.FeedbackSystemEngine;
import services.RosterVerifier;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;

/** Admin tab "Student Approval Requests". */
class ApprovalPanel extends JPanel implements Refreshable {

    private final FeedbackSystemEngine engine;
    private final DatabaseManager db;
    private final Admin admin;
    private final Runnable onChanged;

    // Column 0 (student id) is kept in the model but hidden from the table.
    private final DefaultTableModel model = UiUtil.readOnlyModel("ID", "Name", "Register Number", "Department",
            "Year", "Semester", "Registration Date", "Status");
    private final JTable table = UiUtil.table(model);
    private final JComboBox<String> show = new JComboBox<>(new String[]{"Pending only", "All requests"});

    ApprovalPanel(FeedbackSystemEngine engine, DatabaseManager db, Admin admin, Runnable onChanged) {
        this.engine = engine;
        this.db = db;
        this.admin = admin;
        this.onChanged = onChanged;
        table.removeColumn(table.getColumnModel().getColumn(0));

        JButton view = new JButton("View Details");
        view.addActionListener(e -> viewDetails());
        JButton approve = new JButton("Approve");
        approve.addActionListener(e -> approve());
        JButton reject = new JButton("Reject");
        reject.addActionListener(e -> reject());
        JButton refresh = new JButton("Refresh");
        refresh.addActionListener(e -> refresh());
        show.addActionListener(e -> refresh());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(view); buttons.add(approve); buttons.add(reject); buttons.add(refresh);
        buttons.add(new JLabel("   Show:")); buttons.add(show);

        JLabel hint = new JLabel("<html><body style='width:880px;font-weight:normal'>Approve only people who really study here. A register number typed by the "
                + "applicant proves nothing: it is compared with the college roster, and if it is not there you "
                + "must verify the person another way and record how.</body></html>");
        hint.setBorder(BorderFactory.createEmptyBorder(0, 4, 4, 4));

        JPanel north = new JPanel(new BorderLayout());
        north.add(buttons, BorderLayout.NORTH);
        north.add(hint, BorderLayout.SOUTH);

        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        add(north, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        refresh();
    }

    @Override
    public void refresh() {
        model.setRowCount(0);
        boolean pendingOnly = show.getSelectedIndex() == 0;
        for (Student s : engine.getAllStudents()) {
            if (s.getRegNo() == null && s.getStatus() == Student.Status.APPROVED) continue;   // legacy accounts
            if (pendingOnly && s.getStatus() != Student.Status.PENDING) continue;
            model.addRow(new Object[]{s.getStudentId(), s.getName(), s.getRegNo(), s.getDepartment(),
                    s.getYear(), s.getSemester(), s.getRegisteredAt(), s.getStatus()});
        }
    }

    private Student selected() {
        String id = UiUtil.selectedModelId(this, table);
        return id == null ? null : engine.findStudentById(id);
    }

    private String adminName(String id) {
        if (id == null) return "-";
        for (Admin a : engine.getAllAdmins()) if (a.getUserId().equals(id)) return a.getName() + " (" + id + ")";
        return id;
    }

    private String details(Student s) {
        RosterVerifier.Report report = RosterVerifier.check(s, db.findRoster(s.getRegNo()));
        StringBuilder sb = new StringBuilder();
        sb.append("Name:             ").append(s.getName()).append('\n')
          .append("Register number:  ").append(s.getRegNo()).append('\n')
          .append("Department:       ").append(s.getDepartment()).append('\n')
          .append("Year / Semester:  ").append(s.getYear()).append(" / ").append(s.getSemester()).append('\n')
          .append("Username:         ").append(s.getUsername()).append('\n')
          .append("Registered on:    ").append(s.getRegisteredAt()).append('\n')
          .append("Status:           ").append(s.getStatus()).append("\n\n")
          .append("ROSTER CHECK\n").append(report.describe(s)).append('\n');
        if (s.getStatus() == Student.Status.APPROVED) {
            sb.append("\nAPPROVAL\nApproved by: ").append(adminName(s.getApprovedBy()))
              .append("\nApproved at: ").append(s.getApprovedAt())
              .append("\nHow verified: ").append(s.getVerificationMethod())
              .append("\nNote: ").append(s.getVerificationNote()).append('\n');
        } else if (s.getStatus() == Student.Status.REJECTED) {
            sb.append("\nREJECTION\nRejected by: ").append(adminName(s.getRejectedBy()))
              .append("\nRejected at: ").append(s.getRejectedAt())
              .append("\nReason: ").append(s.getRejectReason()).append('\n');
        }
        return sb.toString();
    }

    private void viewDetails() {
        Student s = selected();
        if (s == null) return;
        JTextArea area = new JTextArea(details(s), 18, 55);
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JOptionPane.showMessageDialog(this, new JScrollPane(area), "Request details", JOptionPane.PLAIN_MESSAGE);
    }

    private void approve() {
        Student s = selected();
        if (s == null) return;
        if (s.getStatus() != Student.Status.PENDING) {
            UiUtil.error(this, "Only PENDING requests can be approved.");
            return;
        }
        RosterVerifier.Report report = RosterVerifier.check(s, db.findRoster(s.getRegNo()));

        JTextArea info = new JTextArea(details(s), 12, 55);
        info.setEditable(false);
        info.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));

        JComboBox<String> method = new JComboBox<>();
        String[] codes;
        switch (report.result()) {
            case MATCH -> {
                method.addItem("Roster match (name + department)");
                codes = new String[]{DatabaseManager.M_ROSTER_MATCH};
            }
            case MISMATCH -> {
                method.addItem("Override the roster difference (explain below)");
                codes = new String[]{DatabaseManager.M_ROSTER_OVERRIDE};
            }
            default -> {
                method.addItem("Checked college ID card in person");
                method.addItem("Confirmed by the department / HOD / class teacher");
                method.addItem("Checked the college ERP / admission record");
                method.addItem("Other (explain below)");
                codes = new String[]{DatabaseManager.M_ID_CARD, DatabaseManager.M_DEPT_CONFIRM,
                        DatabaseManager.M_ERP, DatabaseManager.M_OTHER};
            }
        }
        JTextArea note = new JTextArea(3, 40);
        note.setLineWrap(true);
        String noteLabel = report.result() == RosterVerifier.Result.MATCH
                ? "Note (optional):" : "How did you verify? (required, min 10 characters):";

        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.add(new JScrollPane(info), BorderLayout.NORTH);
        JPanel lower = new JPanel(new BorderLayout(4, 4));
        lower.add(method, BorderLayout.NORTH);
        lower.add(new JLabel(noteLabel), BorderLayout.CENTER);
        JPanel lower2 = new JPanel(new BorderLayout());
        lower2.add(lower, BorderLayout.NORTH);
        lower2.add(new JScrollPane(note), BorderLayout.CENTER);
        panel.add(lower2, BorderLayout.CENTER);

        while (true) {
            int ok = JOptionPane.showConfirmDialog(this, panel, "Approve " + s.getName(),
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (ok != JOptionPane.OK_OPTION) return;
            try {
                Student done = db.approveStudent(admin.getUserId(), s.getStudentId(),
                        codes[method.getSelectedIndex()], note.getText());
                s.setApproval(done.getApprovedBy(), done.getApprovedAt(), done.getVerificationMethod(),
                        done.getVerificationNote());                  // keep the in-memory copy in step
                UiUtil.info(this, s.getName() + " is now approved and can log in.");
                refresh();
                onChanged.run();
                return;
            } catch (IllegalArgumentException | IllegalStateException | SecurityException
                     | DatabaseManager.DatabaseException e) {
                UiUtil.error(this, e.getMessage());
                if (e instanceof IllegalStateException) { refresh(); return; }
            }
        }
    }

    private void reject() {
        Student s = selected();
        if (s == null) return;
        if (s.getStatus() != Student.Status.PENDING) {
            UiUtil.error(this, "Only PENDING requests can be rejected.");
            return;
        }
        String reason = JOptionPane.showInputDialog(this, "Reason for rejecting " + s.getName() + ":",
                "Reject request", JOptionPane.QUESTION_MESSAGE);
        if (reason == null) return;
        try {
            Student done = db.rejectStudent(admin.getUserId(), s.getStudentId(), reason);
            s.setRejection(done.getRejectedBy(), done.getRejectedAt(), done.getRejectReason());
            refresh();
            onChanged.run();
        } catch (IllegalArgumentException | IllegalStateException | SecurityException
                 | DatabaseManager.DatabaseException e) {
            UiUtil.error(this, e.getMessage());
        }
    }
}
