package models;

import java.util.List;

/** Result of one analysis query. Contains only aggregated numbers and anonymous comments. */
public record FeedbackAnalytics(
        int total,                       // responses matching the filter
        int minResponses,                // threshold below which nothing is shown
        Double[] categoryAverages,       // teaching, material, communication, support, overall (null = no data)
        List<Group> faculty,             // groups with >= minResponses responses
        List<Group> courses,
        int hiddenFaculty,               // groups left out because they have too few responses
        int hiddenCourses,
        int[] distribution,              // counts of rating 1..5 for the chosen measure
        List<CommentRow> comments) {

    public static final String[] CATEGORY_NAMES =
            {"Teaching", "Course material", "Communication", "Student support", "Overall"};

    public record Group(String key, String label, int count, Double average) {}

    public record CommentRow(String courseCode, String comment) {}

    public boolean hasData() { return total > 0; }

    public boolean enoughData() { return total >= minResponses; }
}
