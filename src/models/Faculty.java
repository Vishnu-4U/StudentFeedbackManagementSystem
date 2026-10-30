package models;


public class Faculty extends User {

    public Faculty(String facultyId, String name, String username, String password) {
        super(facultyId, name, username, password);
    }

    /** Alias kept for readability at call sites ("Faculty ID" in the spec). */
    public String getFacultyId() {
        return getUserId();
    }

    @Override
    public void displayDashboardHeader() {
        System.out.println("=================================");
        System.out.println("          FACULTY DASHBOARD");
        System.out.println("=================================");
    }

    @Override
    public String getRole() {
        return "Faculty";
    }
}
