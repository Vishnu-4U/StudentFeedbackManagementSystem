package services;

import exceptions.*;
import interfaces.FeedbackManageable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import models.*;

/**
 * In-memory copy of users and courses (loaded from the database at startup).
 * Passwords are only ever held as salted hashes.
 *
 * Feedback: in GUI mode feedback is stored anonymously in the database and never loaded here.
 * The in-memory feedback list below is only used by the console demo (Main).
 */
public class FeedbackSystemEngine implements FeedbackManageable {

    private static final int MAX_FAILED_LOGINS = 5;
    private static final long LOCK_MILLIS = 30_000;

    private final List<Admin> admins = new ArrayList<>();
    private final List<Faculty> faculties = new ArrayList<>();
    private final List<Student> students = new ArrayList<>();
    private final List<Course> courses = new ArrayList<>();
    private final List<Feedback> feedbacks = new ArrayList<>();
    /** Console demo only: who already answered which course (kept apart from the feedback itself). */
    private final Set<String> demoSubmissions = new HashSet<>();

    private final Map<String, int[]> failedLogins = new HashMap<>();     // username -> {count}
    private final Map<String, Long> lockedUntil = new HashMap<>();

    // ---------------------------------------------------------------
    // LOGIN
    // ---------------------------------------------------------------

    public User authenticate(String username, String password) throws AuthenticationException {
        long wait = remainingLockSeconds(username);
        if (wait > 0) {
            throw new AuthenticationException("Too many failed attempts. Try again in " + wait + " seconds.");
        }

        User found = null;
        for (Admin a : admins) if (a.checkCredentials(username, password)) found = a;
        if (found == null) for (Faculty f : faculties) if (f.checkCredentials(username, password)) found = f;
        if (found == null) for (Student s : students) if (s.checkCredentials(username, password)) found = s;

        if (found == null) {
            recordFailure(username);
            throw new AuthenticationException("Invalid Username or Password");
        }

        // The password was right; only now do we tell the student why they cannot enter.
        if (found instanceof Student s) {
            if (s.getStatus() == Student.Status.PENDING) {
                throw new AuthenticationException(
                        "Your registration is still waiting for admin approval. You cannot log in yet.");
            }
            if (s.getStatus() == Student.Status.REJECTED) {
                throw new AuthenticationException(
                        "Your registration was rejected. Please contact the college office.");
            }
        }
        failedLogins.remove(username);
        lockedUntil.remove(username);
        return found;
    }

    private long remainingLockSeconds(String username) {
        Long until = lockedUntil.get(username);
        if (until == null) return 0;
        long left = until - System.currentTimeMillis();
        if (left <= 0) {
            lockedUntil.remove(username);
            failedLogins.remove(username);
            return 0;
        }
        return (left + 999) / 1000;
    }

    private void recordFailure(String username) {
        int[] count = failedLogins.computeIfAbsent(username, k -> new int[1]);
        count[0]++;
        if (count[0] >= MAX_FAILED_LOGINS) {
            lockedUntil.put(username, System.currentTimeMillis() + LOCK_MILLIS);
        }
    }

    public boolean isUsernameTaken(String username) {
        for (Admin a : admins) if (a.getUsername().equalsIgnoreCase(username)) return true;
        for (Faculty f : faculties) if (f.getUsername().equalsIgnoreCase(username)) return true;
        for (Student s : students) if (s.getUsername().equalsIgnoreCase(username)) return true;
        return false;
    }

    // ---------------------------------------------------------------
    // SETUP HELPERS
    // ---------------------------------------------------------------

    public void registerAdmin(Admin admin) {
        admins.add(admin);
    }

    public List<Admin> getAllAdmins() {
        return admins;
    }

    // ---------------------------------------------------------------
    // COURSE MANAGEMENT
    // ---------------------------------------------------------------

    public void addCourse(String courseCode, String courseName, String facultyId)
            throws UserNotFoundException {
        if (findCourseByCode(courseCode) != null) {
            throw new IllegalArgumentException("Course code already exists.");
        }
        Faculty faculty = findFacultyById(facultyId);
        if (faculty == null) {
            throw new UserNotFoundException("Faculty not found. Cannot assign course.");
        }
        courses.add(new Course(courseCode, courseName, faculty));
    }

    public void removeCourse(String courseCode) throws CourseNotFoundException {
        Course course = findCourseByCode(courseCode);
        if (course == null) {
            throw new CourseNotFoundException("Course not found.");
        }
        feedbacks.removeIf(fb -> fb.getCourse().equals(course));
        courses.remove(course);
    }

    public Course findCourseByCode(String courseCode) {
        for (Course c : courses) {
            if (c.getCourseCode().equalsIgnoreCase(courseCode)) return c;
        }
        return null;
    }

    public List<Course> getAllCourses() {
        return courses;
    }

    public List<Course> getCoursesByFaculty(Faculty faculty) {
        List<Course> result = new ArrayList<>();
        for (Course c : courses) {
            if (c.getAssignedFaculty().equals(faculty)) result.add(c);
        }
        return result;
    }

    // ---------------------------------------------------------------
    // FACULTY MANAGEMENT
    // ---------------------------------------------------------------

    /** passwordHash must come from PasswordUtil.hash(). */
    public void addFaculty(String facultyId, String name, String username, String passwordHash) {
        if (findFacultyById(facultyId) != null) {
            throw new IllegalArgumentException("Faculty ID already exists.");
        }
        if (isUsernameTaken(username)) {
            throw new IllegalArgumentException("Username already taken.");
        }
        faculties.add(new Faculty(facultyId, name, username, passwordHash));
    }

    public void removeFaculty(String facultyId) throws UserNotFoundException {
        Faculty faculty = findFacultyById(facultyId);
        if (faculty == null) {
            throw new UserNotFoundException("Faculty not found.");
        }
        List<Course> theirCourses = getCoursesByFaculty(faculty);
        courses.removeAll(theirCourses);
        feedbacks.removeIf(fb -> fb.getFaculty().equals(faculty));
        faculties.remove(faculty);
    }

    public Faculty findFacultyById(String facultyId) {
        for (Faculty f : faculties) {
            if (f.getFacultyId().equalsIgnoreCase(facultyId)) return f;
        }
        return null;
    }

    public List<Faculty> getAllFaculties() {
        return faculties;
    }

    // ---------------------------------------------------------------
    // STUDENT MANAGEMENT
    // ---------------------------------------------------------------

    /** Simple form kept for the console demo: an approved student without a profile. */
    public void addStudent(String studentId, String name, String username, String passwordHash) {
        Student s = new Student(studentId, name, username, passwordHash);
        s.setApproval("admin", java.time.LocalDateTime.now().toString(), "ADMIN_CREATED", "Created by an administrator");
        addStudent(s);
    }

    /** Adds a student object as it is (PENDING for self-registration, APPROVED when admin-created). */
    public void addStudent(Student student) {
        if (findStudentById(student.getStudentId()) != null) {
            throw new IllegalArgumentException("Student ID already exists.");
        }
        if (isUsernameTaken(student.getUsername())) {
            throw new IllegalArgumentException("Username already taken.");
        }
        if (student.getRegNo() != null && findStudentByRegNo(student.getRegNo()) != null) {
            throw new IllegalArgumentException("This register number is already registered.");
        }
        students.add(student);
    }

    public void removeStudent(String studentId) throws UserNotFoundException {
        Student student = findStudentById(studentId);
        if (student == null) {
            throw new UserNotFoundException("Student not found.");
        }
        students.remove(student);
    }

    public Student findStudentById(String studentId) {
        for (Student s : students) {
            if (s.getStudentId().equalsIgnoreCase(studentId)) return s;
        }
        return null;
    }

    public Student findStudentByRegNo(String regNo) {
        for (Student s : students) {
            if (s.getRegNo() != null && s.getRegNo().equalsIgnoreCase(regNo)) return s;
        }
        return null;
    }

    public List<Student> getAllStudents() {
        return students;
    }

    public List<Student> getStudentsByStatus(Student.Status status) {
        List<Student> result = new ArrayList<>();
        for (Student s : students) if (s.getStatus() == status) result.add(s);
        return result;
    }

    // ---------------------------------------------------------------
    // FEEDBACK (console demo only - see class comment)
    // ---------------------------------------------------------------

    @Override
    public void submitFeedback(Student student, Course course,
                                int teachingRating, int materialRating, String comment)
            throws InvalidRatingException, DuplicateFeedbackException {

        if (!student.isApproved()) {
            throw new IllegalStateException("Only approved students can submit feedback.");
        }
        if (teachingRating < 1 || teachingRating > 5 || materialRating < 1 || materialRating > 5) {
            throw new InvalidRatingException("Invalid rating. Rating must be between 1 and 5.");
        }
        String key = student.getStudentId() + "|" + course.getCourseCode();
        if (!demoSubmissions.add(key)) {
            throw new DuplicateFeedbackException("You have already submitted feedback for this course.");
        }
        // The feedback object itself holds no student information.
        feedbacks.add(new Feedback(course, course.getAssignedFaculty(),
                teachingRating, materialRating, comment));
    }

    @Override
    public List<Feedback> getFeedbackForFaculty(Faculty faculty) {
        List<Feedback> result = new ArrayList<>();
        for (Feedback fb : feedbacks) {
            if (fb.getFaculty().equals(faculty)) result.add(fb);
        }
        return result;
    }

    public double getAverageTeachingRating(List<Feedback> feedbackList) {
        if (feedbackList.isEmpty()) return 0.0;
        int total = 0;
        for (Feedback fb : feedbackList) total += fb.getTeachingRating();
        return (double) total / feedbackList.size();
    }

    public double getAverageMaterialRating(List<Feedback> feedbackList) {
        if (feedbackList.isEmpty()) return 0.0;
        int total = 0;
        for (Feedback fb : feedbackList) total += fb.getMaterialRating();
        return (double) total / feedbackList.size();
    }
}
