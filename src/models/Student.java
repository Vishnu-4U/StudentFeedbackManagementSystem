package models;

public class Student extends User {

    public enum Status { PENDING, APPROVED, REJECTED }

    private String regNo;
    private String department;
    private int year;
    private int semester;
    private Status status = Status.PENDING;       // secure default: nobody is approved automatically
    private String registeredAt;
    private String approvedBy;
    private String approvedAt;
    private String verificationMethod;
    private String verificationNote;
    private String rejectedBy;
    private String rejectedAt;
    private String rejectReason;

    public Student(String studentId, String name, String username, String passwordHash) {
        super(studentId, name, username, passwordHash);
    }

    public String getStudentId() { return getUserId(); }

    public String getRegNo() { return regNo; }
    public String getDepartment() { return department; }
    public int getYear() { return year; }
    public int getSemester() { return semester; }
    public Status getStatus() { return status; }
    public String getRegisteredAt() { return registeredAt; }
    public String getApprovedBy() { return approvedBy; }
    public String getApprovedAt() { return approvedAt; }
    public String getVerificationMethod() { return verificationMethod; }
    public String getVerificationNote() { return verificationNote; }
    public String getRejectedBy() { return rejectedBy; }
    public String getRejectedAt() { return rejectedAt; }
    public String getRejectReason() { return rejectReason; }

    public boolean isApproved() { return status == Status.APPROVED; }

    public void setProfile(String regNo, String department, int year, int semester) {
        this.regNo = regNo;
        this.department = department;
        this.year = year;
        this.semester = semester;
    }

    public void setRegisteredAt(String registeredAt) { this.registeredAt = registeredAt; }

    public void setStatus(Status status) { this.status = status; }

    public void setApproval(String by, String at, String method, String note) {
        this.status = Status.APPROVED;
        this.approvedBy = by;
        this.approvedAt = at;
        this.verificationMethod = method;
        this.verificationNote = note;
    }

    public void setRejection(String by, String at, String reason) {
        this.status = Status.REJECTED;
        this.rejectedBy = by;
        this.rejectedAt = at;
        this.rejectReason = reason;
    }

    @Override
    public void displayDashboardHeader() {
        System.out.println("=================================");
        System.out.println("          STUDENT DASHBOARD");
        System.out.println("=================================");
    }

    @Override
    public String getRole() {
        return "Student";
    }
}
