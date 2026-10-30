package gui;

import javax.swing.*;
import java.awt.*;
import java.util.List;

/** A small vertical bar chart drawn with Java2D (no external chart library needed). */
class BarChartPanel extends JPanel {

    private static final Color[] COLORS = {
            new Color(66, 133, 244), new Color(52, 168, 83), new Color(251, 188, 5),
            new Color(234, 67, 53), new Color(142, 68, 173), new Color(0, 172, 193)};

    private final String title;
    private final double fixedMax;          // 0 = choose automatically
    private final boolean wholeNumbers;
    private List<String> labels = List.of();
    private List<Double> values = List.of();
    private String message = "No data";

    BarChartPanel(String title, double fixedMax, boolean wholeNumbers) {
        this.title = title;
        this.fixedMax = fixedMax;
        this.wholeNumbers = wholeNumbers;
        setBackground(Color.WHITE);
        setPreferredSize(new Dimension(380, 260));
        setBorder(BorderFactory.createLineBorder(new Color(210, 210, 210)));
    }

    /** A null value draws no bar and the text "n/a". */
    void setData(List<String> labels, List<Double> values) {
        this.labels = labels;
        this.values = values;
        this.message = null;
        repaint();
    }

    void setMessage(String message) {
        this.message = message;
        this.labels = List.of();
        this.values = List.of();
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int w = getWidth(), h = getHeight();

        g.setColor(new Color(40, 40, 40));
        g.setFont(getFont().deriveFont(Font.BOLD, 13f));
        FontMetrics tm = g.getFontMetrics();
        g.drawString(title, Math.max(8, (w - tm.stringWidth(title)) / 2), 20);

        if (message != null) {
            g.setFont(getFont().deriveFont(Font.PLAIN, 12f));
            g.setColor(new Color(110, 110, 110));
            drawWrapped(g, message, 20, h / 2 - 10, w - 40);
            g.dispose();
            return;
        }

        int left = 42, right = 14, top = 36, bottom = 46;
        int plotW = w - left - right, plotH = h - top - bottom;
        if (plotW <= 20 || plotH <= 20) { g.dispose(); return; }

        double max = fixedMax;
        if (max <= 0) {
            for (Double v : values) if (v != null) max = Math.max(max, v);
            max = Math.max(max, 1);
        }
        int steps;
        double stepValue;
        if (wholeNumbers) {
            stepValue = Math.max(1, Math.ceil(max / 5));
            steps = (int) Math.ceil(max / stepValue);
            max = stepValue * steps;
        } else {
            steps = (int) Math.max(1, Math.round(max));
            stepValue = max / steps;
        }

        g.setFont(getFont().deriveFont(Font.PLAIN, 11f));
        FontMetrics fm = g.getFontMetrics();
        for (int i = 0; i <= steps; i++) {
            double v = stepValue * i;
            int y = top + plotH - (int) Math.round(v / max * plotH);
            g.setColor(new Color(228, 228, 228));
            g.drawLine(left, y, left + plotW, y);
            g.setColor(new Color(90, 90, 90));
            String t = wholeNumbers || v == Math.rint(v) ? String.valueOf((int) v) : String.format("%.1f", v);
            g.drawString(t, left - 8 - fm.stringWidth(t), y + fm.getAscent() / 2 - 1);
        }
        g.setColor(new Color(120, 120, 120));
        g.drawLine(left, top, left, top + plotH);
        g.drawLine(left, top + plotH, left + plotW, top + plotH);

        int n = Math.max(values.size(), 1);
        double slot = (double) plotW / n;
        int barW = (int) Math.max(8, Math.min(70, slot * 0.6));
        for (int i = 0; i < values.size(); i++) {
            Double v = values.get(i);
            int cx = left + (int) (slot * i + slot / 2);
            if (v != null) {
                int bh = (int) Math.round(Math.min(v, max) / max * plotH);
                g.setColor(COLORS[i % COLORS.length]);
                g.fillRect(cx - barW / 2, top + plotH - bh, barW, bh);
            }
            String val = v == null ? "n/a" : (wholeNumbers ? String.valueOf(v.intValue()) : String.format("%.2f", v));
            g.setColor(new Color(40, 40, 40));
            int vy = v == null ? top + plotH - 4 : top + plotH - (int) Math.round(Math.min(v, max) / max * plotH) - 4;
            g.drawString(val, cx - fm.stringWidth(val) / 2, Math.max(vy, top + 10));
            String lab = fit(labels.get(i), fm, (int) slot - 4);
            g.drawString(lab, cx - fm.stringWidth(lab) / 2, top + plotH + 16);
        }
        g.dispose();
    }

    private static String fit(String text, FontMetrics fm, int maxWidth) {
        if (fm.stringWidth(text) <= maxWidth) return text;
        String t = text;
        while (t.length() > 1 && fm.stringWidth(t + "…") > maxWidth) t = t.substring(0, t.length() - 1);
        return t + "…";
    }

    private static void drawWrapped(Graphics2D g, String text, int x, int y, int width) {
        FontMetrics fm = g.getFontMetrics();
        StringBuilder line = new StringBuilder();
        int yy = y;
        for (String word : text.split(" ")) {
            if (fm.stringWidth(line + word) > width && line.length() > 0) {
                g.drawString(line.toString(), x, yy);
                yy += fm.getHeight();
                line.setLength(0);
            }
            line.append(word).append(' ');
        }
        g.drawString(line.toString(), x, yy);
    }
}
