package services;

import models.RosterEntry;
import models.Student;
import security.Validator;

/** Compares a registration with the (optional) college roster. */
public final class RosterVerifier {

    public enum Result {
        /** Roster has this register number and name + department agree. */
        MATCH,
        /** Roster has this register number but name or department differ. */
        MISMATCH,
        /** Register number is not in the roster (or there is no roster): manual verification is needed. */
        NOT_IN_ROSTER
    }

    public record Report(Result result, boolean nameMatches, boolean departmentMatches, RosterEntry entry) {
        public String describe(Student s) {
            return switch (result) {
                case NOT_IN_ROSTER ->
                        "Register number " + s.getRegNo() + " is NOT in the college roster.\n"
                      + "You must verify this person another way and record how.";
                case MATCH ->
                        "Roster record found and it MATCHES the registration (name and department).";
                case MISMATCH ->
                    """
                    Roster record found but it DIFFERS from the registration:
                                            Name:       %s
                                            Department: %s""".formatted(
                                                        nameMatches ? "matches" : "roster says '" + entry.name() + "'",
                                                        departmentMatches ? "matches" : "roster says '" + entry.department() + "'");
            };
        }
    }

    private RosterVerifier() {}

    public static Report check(Student s, RosterEntry entry) {
        if (entry == null) {
            return new Report(Result.NOT_IN_ROSTER, false, false, null);
        }
        boolean name = Validator.normalize(s.getName()).equals(Validator.normalize(entry.name()));
        boolean dept = Validator.normalize(s.getDepartment()).equals(Validator.normalize(entry.department()));
        return new Report(name && dept ? Result.MATCH : Result.MISMATCH, name, dept, entry);
    }
}
