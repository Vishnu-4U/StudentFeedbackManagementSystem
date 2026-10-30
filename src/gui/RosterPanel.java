package gui;

import database.DatabaseManager;
import models.Admin;
import models.RosterEntry;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** Admin tab "College Roster": the optional list of real students used to verify registrations. */
class RosterPanel extends JPanel implements Refreshable {

    private final DatabaseManager db;
    private final Admin admin;
    private final DefaultTableModel model = UiUtil.readOnlyModel("Register Number", "Name", "Department");
    private final JTable table = UiUtil.table(model);

    RosterPanel(DatabaseManager db, Admin admin) {
        this.db = db;
        this.admin = admin;

        JButton add = new JButton("Add");
        add.addActionListener(e -> add());
        JButton importCsv = new JButton("Import CSV...");
        importCsv.addActionListener(e -> importCsv());
        JButton remove = new JButton("Remove Selected");
        remove.addActionListener(e -> remove());
        JButton refresh = new JButton("Refresh");
        refresh.addActionListener(e -> refresh());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT));
        buttons.add(add); buttons.add(importCsv); buttons.add(remove); buttons.add(refresh);
        JLabel hint = new JLabel("<html><body style='width:880px;font-weight:normal'>The roster is optional. CSV format, one student per line: "
                + "<b>registerNumber,name,department</b>. Students not listed here can still be approved after manual verification.</body></html>");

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
        for (RosterEntry e : db.listRoster()) model.addRow(new Object[]{e.regNo(), e.name(), e.department()});
    }

    private void add() {
        JTextField reg = new JTextField(18), name = new JTextField(18), dept = new JTextField(18);
        if (!UiUtil.showForm(this, "Add roster entry",
                new String[]{"Register number:", "Name:", "Department:"}, new JComponent[]{reg, name, dept})) return;
        try {
            db.addRoster(admin.getUserId(), new RosterEntry(reg.getText(), name.getText(), dept.getText()));
            refresh();
        } catch (IllegalArgumentException | DatabaseManager.DatabaseException e) {
            UiUtil.error(this, e.getMessage());
        }
    }

    private void importCsv() {
        JFileChooser chooser = new JFileChooser();
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            var lines = Files.readAllLines(chooser.getSelectedFile().toPath(), StandardCharsets.UTF_8);
            int[] r = db.importRoster(admin.getUserId(), lines);
            UiUtil.info(this, "Imported " + r[0] + " entries, skipped " + r[1]
                    + " (duplicates or invalid lines).");
            refresh();
        } catch (IOException | DatabaseManager.DatabaseException e) {
            UiUtil.error(this, "Could not import: " + e.getMessage());
        }
    }

    private void remove() {
        String reg = UiUtil.selectedId(this, table);
        if (reg == null || !UiUtil.confirm(this, "Remove " + reg + " from the roster?")) return;
        try {
            db.deleteRoster(admin.getUserId(), reg);
            refresh();
        } catch (DatabaseManager.DatabaseException e) {
            UiUtil.error(this, e.getMessage());
        }
    }
}
