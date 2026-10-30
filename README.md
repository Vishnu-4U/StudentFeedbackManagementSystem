# Student Feedback Management System (Java Swing + SQLite)

## Run (no JDBC problems)
Needs a JDK 21+. The SQLite driver jar is already in `lib/` (any version works, no version number is used in the commands).

- Windows: double-click `run.bat` (or run it in a terminal)
- Linux/macOS: `./run.sh`

Both scripts compile everything into `out/` and start `GuiMain` from the project folder.
Manual commands: `javac -cp "lib/*" -d out <all .java files>` and `java -cp "out:lib/*" GuiMain` (Windows: `out;lib\*`).
The driver is loaded with `Class.forName("org.sqlite.JDBC")`; if the jar is missing you get a clear message telling you what to do.

## First start
* An old `feedback.db` is upgraded automatically; a copy is saved first in `backups/`.
  Old users stay approved, old feedback is kept (made anonymous), passwords become salted hashes.
* The old default admin (`admin` / `admin123`) must choose a new password at its first login.
* On a brand-new database the program asks you to create the administrator (no built-in password).

## Roles
* **Student**: registers (status PENDING, cannot log in) -> admin approves -> profile, courses, submit feedback, feedback status, help.
* **Admin**: summary, approval requests, students, college roster, feedback analytics, courses, faculty, feedback periods.
* **Faculty**: assigned courses, anonymous reports and charts for own courses only.

## Tests
`tests/SystemTests.java` (57 checks, run on a copy of the database) and `tests/gui/GuiSmokeTest.java`.
```
javac -cp "out:lib/*" -d tests-out tests/SystemTests.java
java  -cp "out:lib/*:tests-out" SystemTests feedback.db
```
`Main.java` is the old console demo (in-memory, random demo passwords printed at start).
