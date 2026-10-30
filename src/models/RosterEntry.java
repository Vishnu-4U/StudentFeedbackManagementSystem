package models;

/** One line of the optional college roster used to verify that a registering student really belongs here. */
public record RosterEntry(String regNo, String name, String department) {}
