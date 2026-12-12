package gui;

import database.AnalyticsRepository;
import database.DatabaseManager;
import models.*;
import models.FeedbackAnalytics.Group;
import services.FeedbackSystemEngine;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Anonymous feedback analysis: filters, summary and bar charts.
 * Pass a Faculty as requester to lock it to that person's courses (Faculty dashboard);
 * pass an Admin to get the faculty drop-down. All numbers come from SQL on the feedback table.
 */
class FeedbackPanel extends JPanel implements Refreshable {

    private record Choice(String id, String label) {
        @Override public String toString() { return label; }
    }

    private final FeedbackSystemEngine engine;
    private final DatabaseManager db;
    private final AnalyticsRepository analytics;
    private final User requester;

    private final JComboBox<Choice> facultyBox = new JComboBox<>();
    private final JComboBox<Choice> courseBox = new JComboBox<>();
    private final JComboBox<Choice> periodBox = new JComboBox<>();
    private final JComboBox<FeedbackFilter.Measure> measureBox = new JComboBox<>(FeedbackFilter.Measure.values());

    private final JLabel summary = new JLabel(" ");
    private final BarChartPanel categoryChart = new BarChartPanel("Average rating per category (0-5)", 5, false);
    private final BarChartPanel distributionChart = new BarChartPanel("Rating distribution (1-5)", 0, true);
    private final BarChartPanel facultyChart = new BarChartPanel("Faculty comparison (average, 0-5)", 5, false);
    private final BarChartPanel courseChart = new BarChartPanel("Course comparison (average, 0-5)", 5, false);
    private final JLabel facultyNote = new JLabel(" ");
    private final JLabel courseNote = new JLabel(" ");
    private final DefaultTableModel commentModel = UiUtil.readOnlyModel("Course", "Anonymous comment");
    private final JTabbedPane inner = new JTabbedPane();
    private boolean updating = false;

    private final Runnable feedbackListener = this::refresh;

    FeedbackPanel(FeedbackSystemEngine engine, DatabaseManager db, User requester) {
        this.engine = engine;
        this.db = db;
        this.analytics = new AnalyticsRepository(db);
        this.requester = requester;

        setLayout(new BorderLayout(12, 12));
        setBackground(new Color(246, 247, 252));
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JPanel page = new JPanel(new BorderLayout(12, 12));
        page.setOpaque(false);
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 9));
        top.setBackground(Color.WHITE);
        top.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(232, 234, 242)),
                BorderFactory.createEmptyBorder(5, 10, 5, 10)));
        if (requester instanceof Admin) {
            top.add(new JLabel("Faculty:"));
            top.add(facultyBox);
        }
        top.add(new JLabel("Course:"));
        top.add(courseBox);
        top.add(new JLabel("Period:"));
        top.add(periodBox);
        top.add(new JLabel("Compare by:"));
        top.add(measureBox);
        JButton refresh = new JButton("Refresh");
        refresh.addActionListener(e -> refresh());
        refresh.setBackground(new Color(91, 55, 205));
        refresh.setForeground(Color.WHITE);
        refresh.setFocusPainted(false);
        top.add(refresh);
        page.add(top, BorderLayout.NORTH);

        // Overview: compact KPI cards and the rating charts.
        JPanel overview = new JPanel();
        overview.setOpaque(false);
        overview.setLayout(new BoxLayout(overview, BoxLayout.Y_AXIS));
        JPanel metrics = new JPanel(new GridLayout(1, 3, 12, 0));
        metrics.setOpaque(false);
        metrics.add(new InsightCard("TOTAL RESPONSES", "—", "Anonymous submissions", new Color(91, 55, 205), "▤"));
        metrics.add(new InsightCard("AVERAGE RATING", "—", "Across rating categories", new Color(238, 151, 55), "★"));
        metrics.add(new InsightCard("PRIVACY THRESHOLD", "—", "Minimum responses required", new Color(39, 174, 126), "✓"));
        overview.add(metrics);
        overview.add(Box.createVerticalStrut(12));
        JPanel charts = new JPanel(new GridLayout(1, 2, 12, 0));
        charts.setOpaque(false);
        charts.add(chartCard(categoryChart));
        charts.add(chartCard(distributionChart));
        charts.setPreferredSize(new Dimension(850, 300));
        charts.setMaximumSize(new Dimension(Integer.MAX_VALUE, 300));
        overview.add(charts);
        summary.setForeground(new Color(80, 88, 110));
        summary.setFont(new Font("SansSerif", Font.PLAIN, 12));
        summary.setBorder(BorderFactory.createEmptyBorder(12, 4, 4, 4));
        overview.add(summary);
        inner.setBackground(Color.WHITE);
        inner.addTab("Summary & Ratings", overview);

        if (requester instanceof Admin) {
            inner.addTab("Faculty Comparison", wrap(facultyChart, facultyNote));
        }
        inner.addTab("Course Comparison", wrap(courseChart, courseNote));
        JPanel comments = new JPanel(new BorderLayout());
        comments.setBackground(Color.WHITE);
        comments.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        JLabel commentsTitle = new JLabel("Anonymous student comments");
        commentsTitle.setFont(new Font("SansSerif", Font.BOLD, 14));
        commentsTitle.setForeground(new Color(35, 42, 65));
        comments.add(commentsTitle, BorderLayout.NORTH);
        comments.add(new JScrollPane(UiUtil.table(commentModel)), BorderLayout.CENTER);
        inner.addTab("Anonymous Comments", comments);
        inner.setBorder(BorderFactory.createLineBorder(new Color(232, 234, 242)));
        page.add(inner, BorderLayout.CENTER);
        add(page, BorderLayout.CENTER);

        UiUtil.setLabels(measureBox, m -> m.label);
        facultyBox.addActionListener(e -> { if (!updating) { reloadCourses(); runQuery(); } });
        for (JComboBox<?> b : List.of(courseBox, periodBox, measureBox)) {
            b.addActionListener(e -> { if (!updating) runQuery(); });
        }
        refresh();
    }

    private static JComponent chartCard(JComponent chart) {
        JPanel card = new JPanel(new BorderLayout());
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(232, 234, 242)),
                BorderFactory.createEmptyBorder(8, 8, 8, 8)));
        chart.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        card.add(chart, BorderLayout.CENTER);
        return card;
    }

    private static class InsightCard extends JPanel {
        private final JLabel value = new JLabel("—");
        InsightCard(String title, String initial, String note, Color accent, String symbol) {
            setOpaque(true); setBackground(Color.WHITE);
            setLayout(new BorderLayout(8, 6));
            setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(232, 234, 242)),
                    BorderFactory.createEmptyBorder(12, 14, 12, 14)));
            JLabel heading = new JLabel(title);
            heading.setFont(new Font("SansSerif", Font.BOLD, 10));
            heading.setForeground(new Color(115, 123, 145));
            JLabel icon = new JLabel(symbol, SwingConstants.CENTER);
            icon.setOpaque(true); icon.setBackground(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 25));
            icon.setForeground(accent); icon.setFont(new Font("SansSerif", Font.BOLD, 20));
            icon.setPreferredSize(new Dimension(38, 38));
            value.setText(initial); value.setFont(new Font("SansSerif", Font.BOLD, 23)); value.setForeground(new Color(35, 42, 65));
            JLabel detail = new JLabel(note); detail.setFont(new Font("SansSerif", Font.PLAIN, 10)); detail.setForeground(new Color(115, 123, 145));
            JPanel left = new JPanel(); left.setOpaque(false); left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
            left.add(heading); left.add(Box.createVerticalStrut(7)); left.add(value); left.add(Box.createVerticalStrut(3)); left.add(detail);
            add(left, BorderLayout.CENTER); add(icon, BorderLayout.EAST);
        }
        void setValue(String text) { value.setText(text); }
    }

    private static JPanel wrap(BarChartPanel chart, JLabel note) {
        JPanel p = new JPanel(new BorderLayout(0, 8));
        p.setBackground(new Color(246, 247, 252));
        p.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));
        p.add(chartCard(chart), BorderLayout.CENTER);
        note.setForeground(new Color(115, 123, 145));
        note.setFont(new Font("SansSerif", Font.PLAIN, 11));
        p.add(note, BorderLayout.SOUTH);
        return p;
    }

    // Redraw automatically when a student saves new feedback.
    @Override public void addNotify()    { super.addNotify();    AppEvents.onFeedbackChanged(feedbackListener); }
    @Override public void removeNotify() { AppEvents.removeFeedbackListener(feedbackListener); super.removeNotify(); }

    /** Reloads the filter lists and then recalculates everything from the database. */
    @Override
    public void refresh() {
        updating = true;
        try {
            if (requester instanceof Admin) {
                String keep = selectedId(facultyBox);
                facultyBox.removeAllItems();
                facultyBox.addItem(new Choice(null, "All faculties"));
                for (Faculty f : engine.getAllFaculties()) facultyBox.addItem(new Choice(f.getFacultyId(), f.getName()));
                select(facultyBox, keep);
            }
            String keepPeriod = selectedId(periodBox);
            periodBox.removeAllItems();
            periodBox.addItem(new Choice(null, "All periods"));
            for (FeedbackPeriod p : db.listPeriods()) periodBox.addItem(new Choice(String.valueOf(p.id()), p.name()));
            select(periodBox, keepPeriod);
            reloadCourses();
        } finally {
            updating = false;
        }
        runQuery();
    }

    private void reloadCourses() {
        boolean was = updating;
        updating = true;
        String keep = selectedId(courseBox);
        courseBox.removeAllItems();
        courseBox.addItem(new Choice(null, "All courses"));
        String facultyId = requester instanceof Faculty f ? f.getFacultyId() : selectedId(facultyBox);
        for (Course c : engine.getAllCourses()) {
            if (facultyId == null || c.getAssignedFaculty().getFacultyId().equals(facultyId)) {
                courseBox.addItem(new Choice(c.getCourseCode(), c.getCourseCode() + " - " + c.getCourseName()));
            }
        }
        select(courseBox, keep);
        updating = was;
    }

    private static String selectedId(JComboBox<Choice> box) {
        return box.getSelectedItem() instanceof Choice c ? c.id() : null;
    }

    private static void select(JComboBox<Choice> box, String id) {
        for (int i = 0; i < box.getItemCount(); i++) {
            if (java.util.Objects.equals(box.getItemAt(i).id(), id)) { box.setSelectedIndex(i); return; }
        }
        if (box.getItemCount() > 0) box.setSelectedIndex(0);
    }

    private void runQuery() {
        if (updating) return;
        String period = selectedId(periodBox);
        FeedbackFilter filter = new FeedbackFilter(
                requester instanceof Faculty f ? f.getFacultyId() : selectedId(facultyBox),
                selectedId(courseBox),
                period == null ? null : Integer.valueOf(period),
                (FeedbackFilter.Measure) measureBox.getSelectedItem());

        commentModel.setRowCount(0);
        FeedbackAnalytics a;
        try {
            a = analytics.query(requester, filter);
        } catch (RuntimeException e) {
            showMessage("Could not load the results: " + e.getMessage());
            return;
        }

        if (!a.hasData()) {
            resetMetricCards();
            showMessage("No feedback has been submitted yet for the selected filters.");
            return;
        }
        if (!a.enoughData()) {
            resetMetricCards();
            showMessage("Only " + a.total() + " response" + (a.total() == 1 ? "" : "s") + " match these filters. "
                    + "Results appear once at least " + a.minResponses()
                    + " responses exist, so that individual students cannot be recognised.");
            return;
        }

        StringBuilder sb = new StringBuilder("<html><b>Total responses: " + a.total() + "</b> &nbsp;|&nbsp; ");
        for (int i = 0; i < 5; i++) {
            sb.append(FeedbackAnalytics.CATEGORY_NAMES[i]).append(": ")
              .append(a.categoryAverages()[i] == null ? "n/a" : String.format("%.2f", a.categoryAverages()[i]));
            if (i < 4) sb.append(" &nbsp;|&nbsp; ");
        }
        sb.append("</html>");
        summary.setText(sb.toString());
        Double average = null;
        double sum = 0; int valid = 0;
        for (Double value : a.categoryAverages()) if (value != null) { sum += value; valid++; }
        if (valid > 0) average = sum / valid;
        JPanel metrics = (JPanel) ((JPanel) inner.getComponentAt(0)).getComponent(0);
        ((InsightCard) metrics.getComponent(0)).setValue(String.valueOf(a.total()));
        ((InsightCard) metrics.getComponent(1)).setValue(average == null ? "—" : String.format("%.2f / 5", average));
        ((InsightCard) metrics.getComponent(2)).setValue(String.valueOf(a.minResponses()));

        List<String> names = List.of(FeedbackAnalytics.CATEGORY_NAMES);
        categoryChart.setData(names, java.util.Arrays.asList(a.categoryAverages()));

        List<Double> counts = new ArrayList<>();
        for (int c : a.distribution()) counts.add((double) c);
        distributionChart.setData(List.of("1", "2", "3", "4", "5"), counts);

        fillGroups(facultyChart, facultyNote, a.faculty(), a.hiddenFaculty(), a.minResponses(), "faculty");
        fillGroups(courseChart, courseNote, a.courses(), a.hiddenCourses(), a.minResponses(), "course");

        for (FeedbackAnalytics.CommentRow c : a.comments()) {
            commentModel.addRow(new Object[]{c.courseCode(), c.comment()});
        }
    }

    private static void fillGroups(BarChartPanel chart, JLabel note, List<Group> groups, int hidden, int min, String what) {
        if (groups.isEmpty()) {
            chart.setMessage("No " + what + " has at least " + min + " responses for these filters yet.");
        } else {
            List<String> labels = new ArrayList<>();
            List<Double> values = new ArrayList<>();
            for (Group g : groups) { labels.add(g.label() + " (" + g.count() + ")"); values.add(g.average()); }
            chart.setData(labels, values);
        }
        note.setText(hidden == 0 ? " " : hidden + " " + what + (hidden == 1 ? " is" : "s are")
                + " not shown because of fewer than " + min + " responses (anonymity protection).");
    }

    private void resetMetricCards() {
        JPanel metrics = (JPanel) ((JPanel) inner.getComponentAt(0)).getComponent(0);
        for (int i = 0; i < metrics.getComponentCount(); i++) ((InsightCard) metrics.getComponent(i)).setValue("—");
    }

    private void showMessage(String msg) {
        summary.setText("<html>" + msg + "</html>");
        for (BarChartPanel c : List.of(categoryChart, distributionChart, facultyChart, courseChart)) c.setMessage(msg);
        facultyNote.setText(" ");
        courseNote.setText(" ");
    }
}
