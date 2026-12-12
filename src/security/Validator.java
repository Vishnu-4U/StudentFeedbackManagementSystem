package security;

import java.util.regex.Pattern;

/** Input validation shared by the registration form, the admin forms and the database layer. */
public final class Validator {

    private static final Pattern NAME = Pattern.compile("[\\p{L}][\\p{L} .'-]{1,59}");
    private static final Pattern REG_NO = Pattern.compile("[A-Z0-9][A-Z0-9/-]{3,19}");
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9._]{4,20}");
    private static final Pattern DEPARTMENT = Pattern.compile("[\\p{L}0-9][\\p{L}0-9 &.,()'-]{1,59}");

    private Validator() {}

    /** Student ID typed by the student: 1-20 letters, digits, '-' or '_'. */
    public static String studentId(String value) {
        String v = value == null ? "" : value.trim();
        if (!v.matches("[A-Za-z0-9_-]{1,20}")) {
            throw new IllegalArgumentException("Student ID is required: 1-20 letters, digits, '-' or '_'.");
        }
        return v;
    }

    public static String name(String value) {
        String v = collapse(value);
        if (!NAME.matcher(v).matches()) {
            throw new IllegalArgumentException("Name must be 2-60 letters (spaces, . ' - allowed).");
        }
        return v;
    }

    /** Returns the register number in its normal form (upper case). */
    public static String regNo(String value) {
        String v = value == null ? "" : value.trim().toUpperCase();
        if (!REG_NO.matcher(v).matches()) {
            throw new IllegalArgumentException(
                    "Register number must be 4-20 characters: letters, digits, '-' or '/'.");
        }
        return v;
    }

    public static String department(String value) {
        String v = collapse(value);
        if (!DEPARTMENT.matcher(v).matches()) {
            throw new IllegalArgumentException("Department must be 2-60 characters.");
        }
        return v;
    }

    public static String username(String value) {
        String v = value == null ? "" : value.trim();
        if (!USERNAME.matcher(v).matches()) {
            throw new IllegalArgumentException(
                    "Username must be 4-20 characters: letters, digits, '.' or '_'.");
        }
        return v;
    }

    public static int year(int y) {
        if (y < 1 || y > 6) throw new IllegalArgumentException("Year must be between 1 and 6.");
        return y;
    }

    public static int semester(int s) {
        if (s < 1 || s > 12) throw new IllegalArgumentException("Semester must be between 1 and 12.");
        return s;
    }

    /** At least 8 characters with a letter and a digit, and not the same as the username. */
    public static void password(String password, String username) {
        if (password == null || password.length() < 8 || password.length() > 100) {
            throw new IllegalArgumentException("Password must be 8-100 characters.");
        }
        boolean letter = false, digit = false;
        for (char c : password.toCharArray()) {
            if (Character.isLetter(c)) letter = true;
            if (Character.isDigit(c)) digit = true;
        }
        if (!letter || !digit) {
            throw new IllegalArgumentException("Password must contain at least one letter and one digit.");
        }
        if (username != null && password.equalsIgnoreCase(username)) {
            throw new IllegalArgumentException("Password must not be the same as the username.");
        }
    }

    public static String comment(String value) {
        String v = value == null ? "" : value.trim();
        if (v.length() > 500) throw new IllegalArgumentException("Comment can have at most 500 characters.");
        return v;
    }

    /** Normal form used to compare names/departments with the roster. */
    public static String normalize(String value) {
        if (value == null) return "";
        String v = value.toUpperCase().replaceAll("[^\\p{L}0-9 ]", " ").trim().replaceAll("\\s+", " ");
        String[] tokens = v.split(" ");
        java.util.Arrays.sort(tokens);               // "Nair Anu" == "Anu Nair"
        return String.join(" ", tokens);
    }

    private static String collapse(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ");
    }
}
