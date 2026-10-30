package models;


public class Course {

    private final String courseCode;
    private String courseName;
    private Faculty assignedFaculty;

    public Course(String courseCode, String courseName, Faculty assignedFaculty) {
        this.courseCode = courseCode;
        this.courseName = courseName;
        this.assignedFaculty = assignedFaculty;
    }

    public String getCourseCode() {
        return courseCode;
    }

    public String getCourseName() {
        return courseName;
    }

    public void setCourseName(String courseName) {
        this.courseName = courseName;
    }

    public Faculty getAssignedFaculty() {
        return assignedFaculty;
    }

    public void setAssignedFaculty(Faculty assignedFaculty) {
        this.assignedFaculty = assignedFaculty;
    }

    @Override
    public String toString() {
        return "Course Code : " + courseCode +
                "\nCourse Name : " + courseName +
                "\nFaculty     : " + assignedFaculty.getName();
    }
}
