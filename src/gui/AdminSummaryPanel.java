package gui;

import database.AnalyticsRepository;
import database.DatabaseManager;
import models.Admin;
import models.FeedbackAnalytics;
import models.FeedbackFilter;
import models.Student;
import services.FeedbackSystemEngine;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.geom.RoundRectangle2D;
import java.util.List;

/** Modern admin overview built entirely with Java Swing and Java2D. */
class AdminSummaryPanel extends JPanel implements Refreshable {
    private static final Color PURPLE = new Color(91, 55, 205);
    private static final Color BLUE = new Color(48, 117, 224);
    private static final Color GREEN = new Color(39, 174, 126);
    private static final Color ORANGE = new Color(238, 151, 55);
    private static final Color PINK = new Color(213, 76, 139);
    private static final Color INK = new Color(35, 42, 65);
    private static final Color MUTED = new Color(115, 123, 145);
    private static final Color BG = new Color(246, 247, 252);

    private final FeedbackSystemEngine engine;
    private final DatabaseManager db;
    private final Admin admin;
    private final JPanel content = new JPanel(new BorderLayout(14, 14));

    AdminSummaryPanel(FeedbackSystemEngine engine, DatabaseManager db, Admin admin) {
        this.engine = engine;
        this.db = db;
        this.admin = admin;
        setLayout(new BorderLayout());
        setBackground(BG);
        content.setOpaque(false);
        content.setBorder(new EmptyBorder(18, 18, 18, 18));
        add(new JScrollPane(content), BorderLayout.CENTER);
        refreshContent();
    }

    @Override public void refresh() {
        refreshContent();
    }

    private void refreshContent() {
        content.removeAll();
        int approved = engine.getStudentsByStatus(Student.Status.APPROVED).size();
        int pending = engine.getStudentsByStatus(Student.Status.PENDING).size();
        int faculty = engine.getAllFaculties().size();
        int courses = engine.getAllCourses().size();
        int responses = db.countFeedback();

        JPanel page = new JPanel();
        page.setOpaque(false);
        page.setLayout(new BoxLayout(page, BoxLayout.Y_AXIS));
        page.add(header());
        page.add(Box.createVerticalStrut(16));

        JPanel cards = new JPanel(new GridLayout(1, 5, 12, 0));
        cards.setOpaque(false);
        cards.add(new MetricCard("APPROVED STUDENTS", String.valueOf(approved), "Registered and approved", PURPLE, "♙"));
        cards.add(new MetricCard("TOTAL FACULTY", String.valueOf(faculty), "Faculty members", BLUE, "♧"));
        cards.add(new MetricCard("COURSES", String.valueOf(courses), "Available courses", GREEN, "▤"));
        cards.add(new MetricCard("FEEDBACK RESPONSES", String.valueOf(responses), "Anonymous submissions", ORANGE, "★"));
        cards.add(new MetricCard("PENDING APPROVALS", String.valueOf(pending), "Awaiting admin review", PINK, "◷"));
        page.add(cards);
        page.add(Box.createVerticalStrut(14));

        FeedbackAnalytics analytics = new AnalyticsRepository(db).query(admin,
                new FeedbackFilter(null, null, null, FeedbackFilter.Measure.ALL));
        JPanel charts = new JPanel(new GridLayout(1, 2, 14, 0));
        charts.setOpaque(false);
        charts.add(new CategoryChart(analytics));
        charts.add(new DistributionChart(analytics));
        charts.setPreferredSize(new Dimension(900, 300));
        charts.setMaximumSize(new Dimension(Integer.MAX_VALUE, 300));
        page.add(charts);
        page.add(Box.createVerticalStrut(14));

        JPanel bottom = new JPanel(new GridLayout(1, 2, 14, 0));
        bottom.setOpaque(false);
        bottom.add(topFaculty(analytics));
        bottom.add(quickInfo(pending, approved, responses));
        bottom.setPreferredSize(new Dimension(900, 245));
        bottom.setMaximumSize(new Dimension(Integer.MAX_VALUE, 245));
        page.add(bottom);

        content.add(page, BorderLayout.NORTH);
        content.revalidate();
        content.repaint();
    }

    private JComponent header() {
        JPanel p = new JPanel(new BorderLayout()); p.setOpaque(false);
        JLabel title = new JLabel("Dashboard"); title.setFont(new Font("SansSerif", Font.BOLD, 25)); title.setForeground(INK);
        JLabel sub = new JLabel("Student Feedback Overview"); sub.setFont(new Font("SansSerif", Font.PLAIN, 13)); sub.setForeground(MUTED);
        JPanel left = new JPanel(); left.setOpaque(false); left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS)); left.add(title); left.add(Box.createVerticalStrut(3)); left.add(sub);
        JLabel tag = new JLabel("ADMIN OVERVIEW"); tag.setOpaque(true); tag.setBackground(new Color(235, 231, 255)); tag.setForeground(PURPLE); tag.setBorder(new EmptyBorder(8, 12, 8, 12)); tag.setFont(new Font("SansSerif", Font.BOLD, 11));
        p.add(left, BorderLayout.WEST); p.add(tag, BorderLayout.EAST); return p;
    }

    private JComponent topFaculty(FeedbackAnalytics a) {
        JPanel p = cardPanel("Faculty rating overview"); p.setLayout(new BorderLayout(8, 8));
        JPanel rows = new JPanel(); rows.setOpaque(false); rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
        List<FeedbackAnalytics.Group> groups = a.faculty();
        if (groups.isEmpty()) rows.add(emptyLabel(a.total() < a.minResponses() ? "Ratings are hidden until the minimum response threshold is reached." : "No faculty ratings available yet."));
        else for (int i = 0; i < Math.min(5, groups.size()); i++) {
            FeedbackAnalytics.Group g = groups.get(i);
            JPanel line = new JPanel(new BorderLayout(8, 4)); line.setOpaque(false); line.setBorder(new EmptyBorder(5, 2, 5, 2));
            JLabel name = new JLabel(g.label()); name.setForeground(INK); name.setFont(new Font("SansSerif", Font.PLAIN, 12));
            JLabel score = new JLabel(String.format("%.2f / 5", g.average())); score.setForeground(GREEN); score.setFont(new Font("SansSerif", Font.BOLD, 12));
            line.add(name, BorderLayout.CENTER); line.add(score, BorderLayout.EAST); rows.add(line);
        }
        p.add(rows, BorderLayout.CENTER); return p;
    }

    private JComponent quickInfo(int pending, int approved, int responses) {
        JPanel p = cardPanel("System snapshot"); p.setLayout(new GridLayout(5, 1, 4, 4));
        addInfo(p, "College roster entries", String.valueOf(db.listRoster().size()));
        addInfo(p, "Open feedback periods", String.valueOf(db.listOpenPeriods().size()));
        addInfo(p, "Feedback responses", String.valueOf(responses));
        addInfo(p, "Approved / pending students", approved + " / " + pending);
        addInfo(p, "Minimum responses to reveal results", String.valueOf(db.getMinResponses()));
        return p;
    }

    private static void addInfo(JPanel p, String label, String value) {
        JPanel r = new JPanel(new BorderLayout()); r.setOpaque(false); r.setBorder(new EmptyBorder(5, 2, 5, 2));
        JLabel l = new JLabel(label); l.setForeground(MUTED); l.setFont(new Font("SansSerif", Font.PLAIN, 12));
        JLabel v = new JLabel(value); v.setForeground(INK); v.setFont(new Font("SansSerif", Font.BOLD, 13)); r.add(l, BorderLayout.WEST); r.add(v, BorderLayout.EAST); p.add(r);
    }

    private static JPanel cardPanel(String title) {
        JPanel p = new JPanel(new BorderLayout()); p.setBackground(Color.WHITE); p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(232, 234, 242)), new EmptyBorder(14, 15, 14, 15)));
        JLabel t = new JLabel(title); t.setForeground(INK); t.setFont(new Font("SansSerif", Font.BOLD, 14)); t.setBorder(new EmptyBorder(0, 0, 12, 0)); p.add(t, BorderLayout.NORTH); return p;
    }
    private static JLabel emptyLabel(String s) { JLabel l = new JLabel("<html><div style='width:300px'>" + s + "</div></html>"); l.setForeground(MUTED); return l; }

    private static class MetricCard extends JPanel {
        MetricCard(String title, String value, String note, Color accent, String symbol) {
            setOpaque(false); setLayout(new BorderLayout(8, 8)); setBorder(new EmptyBorder(13, 13, 13, 13));
            JPanel top = new JPanel(new BorderLayout()); top.setOpaque(false);
            JLabel icon = new JLabel(symbol, SwingConstants.CENTER); icon.setOpaque(true); icon.setBackground(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), 28)); icon.setForeground(accent); icon.setFont(new Font("SansSerif", Font.BOLD, 22)); icon.setPreferredSize(new Dimension(42, 42));
            JLabel label = new JLabel(title); label.setForeground(MUTED); label.setFont(new Font("SansSerif", Font.BOLD, 10)); top.add(label, BorderLayout.CENTER); top.add(icon, BorderLayout.EAST);
            JLabel number = new JLabel(value); number.setForeground(INK); number.setFont(new Font("SansSerif", Font.BOLD, 25));
            JLabel detail = new JLabel(note); detail.setForeground(MUTED); detail.setFont(new Font("SansSerif", Font.PLAIN, 10));
            add(top, BorderLayout.NORTH); add(number, BorderLayout.CENTER); add(detail, BorderLayout.SOUTH);
        }
        @Override protected void paintComponent(Graphics g) { Graphics2D g2=(Graphics2D)g.create(); g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON); g2.setColor(Color.WHITE); g2.fill(new RoundRectangle2D.Float(0,0,getWidth(),getHeight(),16,16)); g2.setColor(new Color(232,234,242)); g2.draw(new RoundRectangle2D.Float(0,0,getWidth()-1,getHeight()-1,16,16)); g2.dispose(); super.paintComponent(g); }
    }

    private static class CategoryChart extends JPanel {
        private final FeedbackAnalytics data;
        CategoryChart(FeedbackAnalytics data) { this.data=data; setBackground(Color.WHITE); setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(232,234,242)),new EmptyBorder(14,15,14,15))); }
        @Override protected void paintComponent(Graphics g) {
            super.paintComponent(g); Graphics2D g2=(Graphics2D)g.create(); g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(INK); g2.setFont(new Font("SansSerif",Font.BOLD,14)); g2.drawString("Average rating by category",15,22);
            String[] names={"Teaching","Material","Communication","Support","Overall"}; Double[] vals=data.categoryAverages(); int left=115, top=52, width=Math.max(100,getWidth()-155), gap=39;
            for(int i=0;i<5;i++){ int y=top+i*gap; g2.setColor(MUTED); g2.setFont(new Font("SansSerif",Font.PLAIN,11)); g2.drawString(names[i],15,y+12); g2.setColor(new Color(239,240,245)); g2.fillRoundRect(left,y,width,13,8,8); if(vals[i]!=null){int w=(int)(width*Math.max(0,Math.min(5,vals[i]))/5.0);g2.setColor(new Color[]{PURPLE,BLUE,GREEN,ORANGE,PINK}[i]);g2.fillRoundRect(left,y,w,13,8,8);g2.setColor(INK);g2.drawString(String.format("%.2f",vals[i]),left+width+8,y+12);}else{g2.setColor(MUTED);g2.drawString("—",left+width+8,y+12);} }
            if(data.total()<data.minResponses()){g2.setColor(MUTED);g2.drawString("Minimum responses not reached",15,getHeight()-15);} g2.dispose();
        }
    }

    private static class DistributionChart extends JPanel {
        private final FeedbackAnalytics data;
        DistributionChart(FeedbackAnalytics data){this.data=data;setBackground(Color.WHITE);setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(232,234,242)),new EmptyBorder(14,15,14,15)));}
        @Override protected void paintComponent(Graphics g){super.paintComponent(g);Graphics2D g2=(Graphics2D)g.create();g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g2.setColor(INK);g2.setFont(new Font("SansSerif",Font.BOLD,14));g2.drawString("Rating distribution",15,22);int[] d=data.distribution();int max=1;for(int v:d)max=Math.max(max,v);int x=20,y=53,w=Math.max(100,getWidth()-95);Color[] cs={new Color(213,76,90),ORANGE,new Color(239,190,48),BLUE,GREEN};for(int i=0;i<5;i++){int yy=y+i*39;g2.setColor(INK);g2.setFont(new Font("SansSerif",Font.BOLD,12));g2.drawString((5-i)+" ★",x,yy+12);g2.setColor(new Color(239,240,245));g2.fillRoundRect(x+45,yy,w,13,8,8);int bar=(int)(w*d[4-i]/(double)max);g2.setColor(cs[4-i]);g2.fillRoundRect(x+45,yy,bar,13,8,8);g2.setColor(MUTED);g2.drawString(String.valueOf(d[4-i]),x+55+w,yy+12);}g2.setColor(MUTED);g2.setFont(new Font("SansSerif",Font.PLAIN,10));g2.drawString("Based on rounded overall ratings",15,getHeight()-15);g2.dispose();}
    }
}
