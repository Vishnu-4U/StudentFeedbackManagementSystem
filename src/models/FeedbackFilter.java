package models;


public record FeedbackFilter(String facultyId, String courseCode, Integer periodId, Measure measure) {

   
    public enum Measure {
        ALL("All categories (mean)", null),
        OVERALL("Overall", "overall_rating"),
        TEACHING("Teaching", "teaching_rating"),
        MATERIAL("Course material", "material_rating"),
        COMMUNICATION("Communication", "communication_rating"),
        SUPPORT("Student support", "support_rating");

        public final String label;
        public final String column;

        Measure(String label, String column) {
            this.label = label;
            this.column = column;
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
