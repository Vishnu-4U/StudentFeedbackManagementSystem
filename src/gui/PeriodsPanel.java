package gui;

import database.DatabaseManager;
import models.Admin;
import models.FeedbackPeriod;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

/** Admin tab "Feedback Periods": students can submit only into an open period. */
class PeriodsPanel extends JPanel implements Refreshable {

    private final DatabaseManager db;
    private final Admin admin;
    private final DefaultTableModel model = UiUtil.readOnlyModel("ID", "Name", "Start", "End", "Status");
    private final JTable table = UiUtil.table(model);
    private final JSpinner minSpinner = new JSpinner(new SpinnerNumberModel(3, 2, 50, 1));

    PeriodsPanel(DatabaseManager db, Admin admin) {
        this.db = db;
        this.admin = admin;

        JButton create = new JButton("New Period");
        create.addActionListener(e -> create());
        JButton toggle = new JButton("Open / Close Selected");
        toggle.addActionListener(e -> toggle());
        JButton refresh = new JButton("Refresh");
        refresh.addActionListener(e -> refresh());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(create); buttons.add(toggle); buttons.add(refresh);

        JButton save = new JButton("Save");
        save.addActionListener(e -> saveMin());
        JPanel threshold = new JPanel(new FlowLayout(FlowLayout.LEFT));
        threshold.add(new JLabel("Minimum responses before results/comments are shown (anonymity protection):"));
        threshold.add(minSpinner);
        threshold.add(save);

        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        add(buttons, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(threshold, BorderLayout.SOUTH);
        refresh();
    }

    @Override
    public void refresh() {
        model.setRowCount(0);
        List<FeedbackPeriod> periods = db.listPeriods();
        for (FeedbackPeriod p : periods) {
            model.addRow(new Object[]{p.id(), p.name(), p.startDate() == null ? "-" : p.startDate(),
                    p.endDate() == null ? "-" : p.endDate(), p.open() ? "OPEN" : "CLOSED"});
        }
        minSpinner.setValue(db.getMinResponses());
    }

    private void create() {
        JTextField name = new JTextField(20), start = new JTextField(20), end = new JTextField(20);
        if (!UiUtil.showForm(this, "New feedback period",
                new String[]{"Name (e.g. Sem 5 - 2026):", "Start date (optional):", "End date (optional):"},
                new JComponent[]{name, start, end})) return;
        try {
            db.createPeriod(admin.getUserId(), name.getText(), start.getText(), end.getText());
            refresh();
        } catch (IllegalArgumentException | DatabaseManager.DatabaseException e) {
            UiUtil.error(this, e.getMessage());
        }
    }

    private void toggle() {
        String id = UiUtil.selectedId(this, table);
        if (id == null) return;
        boolean open = "OPEN".equals(String.valueOf(table.getValueAt(table.getSelectedRow(), 4)));
        try {
            db.setPeriodOpen(admin.getUserId(), Integer.parseInt(id), !open);
            refresh();
        } catch (DatabaseManager.DatabaseException e) {
            UiUtil.error(this, e.getMessage());
        }
    }

    private void saveMin() {
        try {
            db.setMinResponses(admin.getUserId(), (Integer) minSpinner.getValue());
            UiUtil.info(this, "Saved. Charts use the new limit when they are refreshed.");
            AppEvents.fireFeedbackChanged();
        } catch (IllegalArgumentException | DatabaseManager.DatabaseException e) {
            UiUtil.error(this, e.getMessage());
        }
    }
}
