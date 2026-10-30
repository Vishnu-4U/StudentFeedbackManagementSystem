package models;

/**
 * One anonymous feedback response. It deliberately has NO reference to the student.
 * (Console demo mode keeps these in memory; the GUI stores them in the database.)
 */
public class Feedback {

    private final Course course;
    private final Faculty faculty;
    private final int teachingRating;
    private final int materialRating;
    private final String comment;

    public Feedback(Course course, Faculty faculty,
                    int teachingRating, int materialRating, String comment) {
        this.course = course;
        this.faculty = faculty;
        this.teachingRating = teachingRating;
        this.materialRating = materialRating;
        this.comment = comment;
    }

    public Course getCourse() { return course; }
    public Faculty getFaculty() { return faculty; }
    public int getTeachingRating() { return teachingRating; }
    public int getMaterialRating() { return materialRating; }
    public String getComment() { return comment; }
}
