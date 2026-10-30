package gui;

import services.FeedbackSystemEngine;
import models.*;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/** Small helpers shared by all the screens. */
final class UiUtil {

    private UiUtil() {}

    static DefaultTableModel readOnlyModel(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    static JTable table(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setRowHeight(24);
        table.setFillsViewportHeight(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getTableHeader().setReorderingAllowed(false);
        return table;
    }

    /** Makes a combo box show label.apply(item) instead of the item's toString(). */
    @SuppressWarnings("unchecked")
    static <T> void setLabels(JComboBox<T> box, Function<T, String> label) {
        box.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean selected, boolean focus) {
                super.getListCellRendererComponent(list, value, index, selected, focus);
                if (value != null) {
                    setText(label.apply((T) value));
                }
                return this;
            }
        });
    }

    /** Returns the value in column 0 of the selected row, or null (and warns) if nothing is selected. */
    static String selectedId(Component parent, JTable table) {
        int row = table.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(parent, "Select a row first.", "Nothing selected",
                    JOptionPane.INFORMATION_MESSAGE);
            return null;
        }
        return String.valueOf(table.getValueAt(row, 0));
    }

    /** Like selectedId, but reads the hidden/model column 0 (works when the column is not shown). */
    static String selectedModelId(Component parent, JTable table) {
        int row = table.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(parent, "Select a row first.", "Nothing selected",
                    JOptionPane.INFORMATION_MESSAGE);
            return null;
        }
        return String.valueOf(table.getModel().getValueAt(table.convertRowIndexToModel(row), 0));
    }

    static void error(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "Error", JOptionPane.ERROR_MESSAGE);
    }

    static void info(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "Done", JOptionPane.INFORMATION_MESSAGE);
    }

    static boolean confirm(Component parent, String message) {
        return JOptionPane.showConfirmDialog(parent, message, "Please confirm",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    /** Shows a simple "label : field" form in an OK/Cancel dialog. Returns true if OK was pressed. */
    static boolean showForm(Component parent, String title, String[] labels, JComponent[] fields) {
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(4, 4, 4, 4);
        g.anchor = GridBagConstraints.WEST;
        for (int i = 0; i < labels.length; i++) {
            g.gridx = 0;
            g.gridy = i;
            g.weightx = 0;
            g.fill = GridBagConstraints.NONE;
            panel.add(new JLabel(labels[i]), g);

            g.gridx = 1;
            g.weightx = 1;
            g.fill = GridBagConstraints.HORIZONTAL;
            panel.add(fields[i], g);
        }
        return JOptionPane.showConfirmDialog(parent, panel, title,
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) == JOptionPane.OK_OPTION;
    }

    /** Fills a Code / Name / Faculty table with every course. */
    static void fillCourseTable(DefaultTableModel model, FeedbackSystemEngine engine) {
        Map<String, String> facultyOf = new HashMap<>();
        for (Faculty f : engine.getAllFaculties()) {
            for (Course c : engine.getCoursesByFaculty(f)) {
                facultyOf.put(c.getCourseCode(), f.getName());
            }
        }
        model.setRowCount(0);
        for (Course c : engine.getAllCourses()) {
            model.addRow(new Object[]{
                    c.getCourseCode(), c.getCourseName(), facultyOf.getOrDefault(c.getCourseCode(), "-")});
        }
    }
}
