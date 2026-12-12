package models;

import java.util.List;

public record FeedbackAnalytics(
        int total,
        int minResponses,                
        Double[] categoryAverages,       
        List<Group> faculty,             
        List<Group> courses,
        int hiddenFaculty,               
        int hiddenCourses,
        int[] distribution,              
        List<CommentRow> comments) {

    public static final String[] CATEGORY_NAMES =
            {"Teaching", "Course material", "Communication", "Student support", "Overall"};

    public record Group(String key, String label, int count, Double average) {}

    public record CommentRow(String courseCode, String comment) {}

    public boolean hasData() { return total > 0; }

    public boolean enoughData() { return total >= minResponses; }
}
