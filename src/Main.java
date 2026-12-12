import exceptions.*;
import java.util.List;
import java.util.Scanner;
import models.*;
import security.PasswordUtil;
import services.FeedbackSystemEngine;


public class Main {

    private static final Scanner sc = new Scanner(System.in);
    private static final FeedbackSystemEngine engine = new FeedbackSystemEngine();

    public static void main(String[] args) {
        loadSampleData();

        System.out.println("========================================");
        System.out.println("       STUDENT FEEDBACK SYSTEM");
        System.out.println("========================================");

        boolean running = true;
        while (running) {
            System.out.println("\n1. Login");
            System.out.println("2. Exit");
            System.out.print("Enter choice: ");
            String choice = sc.nextLine().trim();

            switch (choice) {
                case "1" -> login();
                case "2" -> {
                    running = false;
                    System.out.println("Goodbye!");
                }
                default -> System.out.println("Invalid choice. Please try again.");
            }
        }
    }

    // ---------------------------------------------------------------
    // LOGIN
    // ---------------------------------------------------------------

    private static void login() {
        System.out.print("Username: ");
        String username = sc.nextLine().trim();
        System.out.print("Password: ");
        String password = sc.nextLine().trim();

        try {
            User user = engine.authenticate(username, password);

           
            user.displayDashboardHeader();

            switch (user) {
                case Admin admin -> adminMenu(admin);
                case Faculty faculty -> facultyMenu(faculty);
                case Student student -> studentMenu(student);
                default -> {}
            }
        } catch (AuthenticationException e) {
            System.out.println(e.getMessage());
        }
    }

    // ---------------------------------------------------------------
    // ADMIN DASHBOARD
    // ---------------------------------------------------------------

    private static void adminMenu(Admin admin) {
        System.out.println("\nWelcome, " + admin.getName() + "!");
        boolean loggedIn = true;
        while (loggedIn) {
            System.out.println("\n1. Add Course");
            System.out.println("2. Remove Course");
            System.out.println("3. Add Faculty");
            System.out.println("4. Remove Faculty");
            System.out.println("5. Add Student");
            System.out.println("6. Remove Student");
            System.out.println("7. View Faculty Feedback");
            System.out.println("8. View All Courses");
            System.out.println("9. View All Faculties");
            System.out.println("10. View All Students");
            System.out.println("11. Logout");
            System.out.print("Enter your choice: ");
            String choice = sc.nextLine().trim();

            switch (choice) {
                case "1" -> addCourse();
                case "2" -> removeCourse();
                case "3" -> addFaculty();
                case "4" -> removeFaculty();
                case "5" -> addStudent();
                case "6" -> removeStudent();
                case "7" -> viewFacultyFeedback();
                case "8" -> viewAllCourses();
                case "9" -> viewAllFaculties();
                case "10" -> viewAllStudents();
                case "11" -> {
                    loggedIn = false;
                    System.out.println("Logged out.");
                }
                default -> System.out.println("Invalid choice. Please try again.");
            }
        }
    }

    private static void addCourse() {
        System.out.print("Enter Course Code: ");
        String code = sc.nextLine().trim();
        System.out.print("Enter Course Name: ");
        String name = sc.nextLine().trim();

        if (code.isEmpty() || name.isEmpty()) {
            System.out.println("Course code and name cannot be empty.");
            return;
        }

        List<Faculty> faculties = engine.getAllFaculties();
        if (faculties.isEmpty()) {
            System.out.println("No faculties available. Add a faculty first.");
            return;
        }
        System.out.println("Select Faculty:");
        for (Faculty f : faculties) {
            System.out.println(f.getFacultyId() + " - " + f.getName());
        }
        System.out.print("Enter Faculty ID: ");
        String facultyId = sc.nextLine().trim();

        try {
            engine.addCourse(code, name, facultyId);
            System.out.println("Course added successfully.");
        } catch (UserNotFoundException | IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
    }

    private static void removeCourse() {
        System.out.print("Enter Course Code to remove: ");
        String code = sc.nextLine().trim();
        try {
            engine.removeCourse(code);
            System.out.println("Course removed successfully.");
        } catch (CourseNotFoundException e) {
            System.out.println(e.getMessage());
        }
    }

    private static void addFaculty() {
        System.out.print("Faculty ID: ");
        String id = sc.nextLine().trim();
        System.out.print("Faculty Name: ");
        String name = sc.nextLine().trim();
        System.out.print("Username: ");
        String username = sc.nextLine().trim();
        System.out.print("Password: ");
        String password = sc.nextLine().trim();

        if (id.isEmpty() || name.isEmpty() || username.isEmpty() || password.isEmpty()) {
            System.out.println("All fields are required.");
            return;
        }

        try {
            engine.addFaculty(id, name, username, PasswordUtil.hash(password));
            System.out.println("Faculty added successfully.");
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
    }

    private static void removeFaculty() {
        List<Faculty> faculties = engine.getAllFaculties();
        if (faculties.isEmpty()) {
            System.out.println("No faculties to remove.");
            return;
        }
        System.out.println("Available Faculties:");
        for (Faculty f : faculties) {
            System.out.println(f.getFacultyId() + " - " + f.getName());
        }
        System.out.print("Enter Faculty ID: ");
        String id = sc.nextLine().trim();
        try {
            engine.removeFaculty(id);
            System.out.println("Faculty removed successfully.");
        } catch (UserNotFoundException e) {
            System.out.println(e.getMessage());
        }
    }

    private static void addStudent() {
        System.out.print("Student ID: ");
        String id = sc.nextLine().trim();
        System.out.print("Student Name: ");
        String name = sc.nextLine().trim();
        System.out.print("Username: ");
        String username = sc.nextLine().trim();
        System.out.print("Password: ");
        String password = sc.nextLine().trim();

        if (id.isEmpty() || name.isEmpty() || username.isEmpty() || password.isEmpty()) {
            System.out.println("All fields are required.");
            return;
        }

        try {
            engine.addStudent(id, name, username, PasswordUtil.hash(password));
            System.out.println("Student added successfully.");
        } catch (IllegalArgumentException e) {
            System.out.println(e.getMessage());
        }
    }

    private static void removeStudent() {
        List<Student> students = engine.getAllStudents();
        if (students.isEmpty()) {
            System.out.println("No students to remove.");
            return;
        }
        System.out.println("Available Students:");
        for (Student s : students) {
            System.out.println(s.getStudentId() + " - " + s.getName());
        }
        System.out.print("Enter Student ID: ");
        String id = sc.nextLine().trim();
        try {
            engine.removeStudent(id);
            System.out.println("Student removed successfully.");
        } catch (UserNotFoundException e) {
            System.out.println(e.getMessage());
        }
    }

    private static void viewFacultyFeedback() {
        List<Faculty> faculties = engine.getAllFaculties();
        if (faculties.isEmpty()) {
            System.out.println("No faculties available.");
            return;
        }
        System.out.println("\n===== SELECT FACULTY =====");
        for (Faculty f : faculties) {
            System.out.println(f.getFacultyId() + " - " + f.getName());
        }
        System.out.print("Enter Faculty ID: ");
        String id = sc.nextLine().trim();
        Faculty faculty = engine.findFacultyById(id);
        if (faculty == null) {
            System.out.println("Faculty not found.");
            return;
        }
        printFeedbackReport(faculty);
    }

    private static void viewAllCourses() {
        printAllCourses();
    }

    private static void viewAllFaculties() {
        List<Faculty> faculties = engine.getAllFaculties();
        System.out.println("\n===== ALL FACULTIES =====");
        if (faculties.isEmpty()) {
            System.out.println("No faculties found.");
            return;
        }
        for (Faculty f : faculties) {
            System.out.println(f.getFacultyId() + " - " + f.getName() + " (username: " + f.getUsername() + ")");
        }
    }

    private static void viewAllStudents() {
        List<Student> students = engine.getAllStudents();
        System.out.println("\n===== ALL STUDENTS =====");
        if (students.isEmpty()) {
            System.out.println("No students found.");
            return;
        }
        for (Student s : students) {
            System.out.println(s.getStudentId() + " - " + s.getName() + " (username: " + s.getUsername() + ")");
        }
    }

    // ---------------------------------------------------------------
    // FACULTY DASHBOARD
    // ---------------------------------------------------------------

    private static void facultyMenu(Faculty faculty) {
        boolean loggedIn = true;
        while (loggedIn) {
            System.out.println("\n1. View My Courses");
            System.out.println("2. View My Feedback");
            System.out.println("3. Logout");
            System.out.print("Enter your choice: ");
            String choice = sc.nextLine().trim();

            switch (choice) {
                case "1" -> viewMyCourses(faculty);
                case "2" -> printFeedbackReport(faculty);
                case "3" -> {
                    loggedIn = false;
                    System.out.println("Logged out.");
                }
                default -> System.out.println("Invalid choice. Please try again.");
            }
        }
    }

    private static void viewMyCourses(Faculty faculty) {
        List<Course> myCourses = engine.getCoursesByFaculty(faculty);
        System.out.println("\n===== MY COURSES =====");
        if (myCourses.isEmpty()) {
            System.out.println("You have no assigned courses.");
            return;
        }
        for (Course c : myCourses) {
            System.out.println(c.getCourseCode() + " - " + c.getCourseName());
        }
    }

   
    private static void printFeedbackReport(Faculty faculty) {
        List<Feedback> feedbackList = engine.getFeedbackForFaculty(faculty);
        System.out.println("\n=================================");
        System.out.println("Faculty: " + faculty.getName());
        System.out.println("=================================");

        if (feedbackList.isEmpty()) {
            System.out.println("No feedback submitted yet.");
            return;
        }

        // Group by course for a readable report.
        for (Course course : engine.getCoursesByFaculty(faculty)) {
            System.out.println("\nCourse: " + course.getCourseName());
            System.out.println("----------------------------------");
            boolean any = false;
            for (Feedback fb : feedbackList) {
                if (fb.getCourse().equals(course)) {
                    any = true;
                    System.out.println("Student: (anonymous)");
                    System.out.println("Teaching Rating: " + fb.getTeachingRating());
                    System.out.println("Material Rating: " + fb.getMaterialRating());
                    System.out.println("Comment: " + fb.getComment());
                    System.out.println("----------------------------------");
                }
            }
            if (!any) {
                System.out.println("No feedback for this course yet.");
                System.out.println("----------------------------------");
            }
        }

        double avgTeaching = engine.getAverageTeachingRating(feedbackList);
        double avgMaterial = engine.getAverageMaterialRating(feedbackList);
        System.out.printf("%nAverage Teaching Rating: %.1f%n", avgTeaching);
        System.out.printf("Average Material Rating: %.1f%n", avgMaterial);
    }

    // ---------------------------------------------------------------
    // STUDENT DASHBOARD
    // ---------------------------------------------------------------

    private static void studentMenu(Student student) {
        boolean loggedIn = true;
        while (loggedIn) {
            System.out.println("\n1. View Courses");
            System.out.println("2. Submit Feedback");
            System.out.println("3. Logout");
            System.out.print("Enter your choice: ");
            String choice = sc.nextLine().trim();

            switch (choice) {
                case "1" -> printAllCourses();
                case "2" -> submitFeedback(student);
                case "3" -> {
                    loggedIn = false;
                    System.out.println("Logged out.");
                }
                default -> System.out.println("Invalid choice. Please try again.");
            }
        }
    }

    private static void printAllCourses() {
        List<Course> allCourses = engine.getAllCourses();
        System.out.println("\n===== AVAILABLE COURSES =====");
        if (allCourses.isEmpty()) {
            System.out.println("No courses available.");
            return;
        }
        for (Course c : allCourses) {
            System.out.println(c);
            System.out.println("---------------------------------");
        }
    }

    private static void submitFeedback(Student student) {
        System.out.print("Enter Course Code: ");
        String code = sc.nextLine().trim();
        Course course = engine.findCourseByCode(code);
        if (course == null) {
            System.out.println("Course not found.");
            return;
        }

        try {
            System.out.print("Teaching Rating (1-5): ");
            int teachingRating = Integer.parseInt(sc.nextLine().trim());
            System.out.print("Material Rating (1-5): ");
            int materialRating = Integer.parseInt(sc.nextLine().trim());
            System.out.print("Comments: ");
            String comment = sc.nextLine().trim();

            engine.submitFeedback(student, course, teachingRating, materialRating, comment);
            System.out.println("Feedback submitted successfully.");
        } catch (NumberFormatException e) {
            System.out.println("Rating must be a number between 1 and 5.");
        } catch (InvalidRatingException | DuplicateFeedbackException e) {
            System.out.println(e.getMessage());
        }
    }

    // ---------------------------------------------------------------
    // SAMPLE DATA
    // ---------------------------------------------------------------

    /** Fixed, documented demo accounts. This engine is in-memory and never opens SQLite. */
    private static void loadSampleData() {
        engine.registerAdmin(new Admin("A1", "System Admin", "admin", PasswordUtil.hash("Admin@123")));
        engine.addFaculty("1", "Gargi", "gargi", PasswordUtil.hash("Faculty@123"));
        engine.addFaculty("2", "Shandry", "shandry", PasswordUtil.hash("Faculty@123"));
        engine.addStudent("S1", "Vishnu", "vishnu", PasswordUtil.hash("Student@123"));
        System.out.println("\nCONSOLE DEMO LOGINS (in-memory only; nothing is saved):");
        System.out.println("  admin   / Admin@123");
        System.out.println("  gargi   / Faculty@123");
        System.out.println("  shandry / Faculty@123");
        System.out.println("  vishnu  / Student@123\n");

        try {
            engine.addCourse("CS01", "Object Oriented Programming", "1");
            engine.addCourse("CS02", "Data Structures and Algorithms", "2");
        } catch (UserNotFoundException e) {
            // Will not happen with the sample data above.
            System.out.println("Error loading sample data: " + e.getMessage());
        }
    }

}
