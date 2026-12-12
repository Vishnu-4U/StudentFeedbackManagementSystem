package database;

import models.*;
import models.FeedbackAnalytics.CommentRow;
import models.FeedbackAnalytics.Group;

import java.sql.*;
import java.util.*;

/**
 * Read-only statistics for the charts. Everything is calculated by SQL from the real feedback table.
 * Role check: admins see everything, a faculty member only their own courses, students nothing.
 * Groups, summaries and comments are withheld when fewer than "min_responses" answers exist.
 */
public class AnalyticsRepository {

    private final DatabaseManager db;

    public AnalyticsRepository(DatabaseManager db) {
        this.db = db;
    }

    public FeedbackAnalytics query(User requester, FeedbackFilter filter) {
        String facultyId = filter.facultyId();
        if (requester instanceof Faculty f) {
            facultyId = f.getFacultyId();                  // a faculty member can never widen this
        } else if (!(requester instanceof Admin)) {
            throw new SecurityException("Only faculty and admins can view feedback results.");
        }
        int min = db.getMinResponses();

        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (facultyId != null)             { where.append(" AND c.faculty_id = ?"); params.add(facultyId); }
        if (filter.courseCode() != null)   { where.append(" AND f.course_code = ?"); params.add(filter.courseCode()); }
        if (filter.periodId() != null)     { where.append(" AND f.period_id = ?");   params.add(filter.periodId()); }
        String from = " FROM feedback f JOIN courses c ON c.course_code = f.course_code ";
        String measure = measureExpr(filter.measure());

        try {
            int total = one("SELECT COUNT(*)" + from + where, params);
            if (total < min) {
                return new FeedbackAnalytics(total, min, new Double[5], List.of(), List.of(), 0, 0,
                        new int[5], List.of());
            }

            Double[] avgs = new Double[5];
            try (PreparedStatement ps = prepare("SELECT AVG(f.teaching_rating), AVG(f.material_rating),"
                    + " AVG(f.communication_rating), AVG(f.support_rating), AVG(f.overall_rating)" + from + where, params);
                 ResultSet rs = ps.executeQuery()) {
                if (rs.next()) for (int i = 0; i < 5; i++) {
                    double v = rs.getDouble(i + 1);
                    avgs[i] = rs.wasNull() ? null : v;
                }
            }

            int[] hiddenF = new int[1], hiddenC = new int[1];
            List<Group> faculty = groups("SELECT c.faculty_id, fa.name, COUNT(*), AVG(" + measure + ")" + from
                    + "JOIN faculties fa ON fa.faculty_id = c.faculty_id" + where
                    + " GROUP BY c.faculty_id, fa.name", params, min, hiddenF, false);
            List<Group> courses = groups("SELECT c.course_code, c.course_name, COUNT(*), AVG(" + measure + ")" + from
                    + where + " GROUP BY c.course_code, c.course_name", params, min, hiddenC, true);

            int[] dist = new int[5];
            try (PreparedStatement ps = prepare("SELECT CAST(ROUND(" + measure + ") AS INTEGER) AS bucket, COUNT(*)"
                    + from + where + " AND " + measure + " IS NOT NULL GROUP BY bucket", params);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int b = rs.getInt(1);
                    if (b >= 1 && b <= 5) dist[b - 1] += rs.getInt(2);
                }
            }

            // Comments only from courses that themselves have enough responses.
            Set<String> okCourses = new HashSet<>();
            try (PreparedStatement ps = prepare("SELECT f.course_code, COUNT(*)" + from + where
                    + " GROUP BY f.course_code", params); ResultSet rs = ps.executeQuery()) {
                while (rs.next()) if (rs.getInt(2) >= min) okCourses.add(rs.getString(1));
            }
            List<CommentRow> comments = new ArrayList<>();
            try (PreparedStatement ps = prepare("SELECT f.course_code, f.comment" + from + where
                    + " AND f.comment <> '' ORDER BY f.course_code, f.feedback_id", params);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    if (okCourses.contains(rs.getString(1))) comments.add(new CommentRow(rs.getString(1), rs.getString(2)));
                }
            }
            return new FeedbackAnalytics(total, min, avgs, faculty, courses, hiddenF[0], hiddenC[0], dist, comments);
        } catch (SQLException e) {
            throw new DatabaseManager.DatabaseException("Database error: " + e.getMessage(), e);
        }
    }

    private List<Group> groups(String sql, List<Object> params, int min, int[] hidden, boolean codeInLabel)
            throws SQLException {
        List<Group> list = new ArrayList<>();
        try (PreparedStatement ps = prepare(sql, params); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int count = rs.getInt(3);
                if (count < min) { hidden[0]++; continue; }
                double avg = rs.getDouble(4);
                if (rs.wasNull()) continue;                    // nobody rated this measure
                String label = codeInLabel ? rs.getString(1) + " - " + rs.getString(2) : rs.getString(2);
                list.add(new Group(rs.getString(1), label, count, avg));
            }
        }
        list.sort(Comparator.comparingDouble(Group::average).reversed());
        return list;
    }

    /** Only values from the enum are inserted into SQL, never user text. */
    private static String measureExpr(FeedbackFilter.Measure m) {
        if (m == null) m = FeedbackFilter.Measure.ALL;
        if (m.column != null) return "f." + m.column;
        return "((IFNULL(f.teaching_rating,0) + IFNULL(f.material_rating,0) + IFNULL(f.communication_rating,0)"
             + " + IFNULL(f.support_rating,0) + IFNULL(f.overall_rating,0)) * 1.0 / ((f.teaching_rating IS NOT NULL)"
             + " + (f.material_rating IS NOT NULL) + (f.communication_rating IS NOT NULL)"
             + " + (f.support_rating IS NOT NULL) + (f.overall_rating IS NOT NULL)))";
    }

    private PreparedStatement prepare(String sql, List<Object> params) throws SQLException {
        PreparedStatement ps = db.connection().prepareStatement(sql);
        for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
        return ps;
    }

    private int one(String sql, List<Object> params) throws SQLException {
        try (PreparedStatement ps = prepare(sql, params); ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }
}
