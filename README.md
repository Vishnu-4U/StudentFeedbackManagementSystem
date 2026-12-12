# Student Feedback Management System

Java 21+, Swing GUI, SQLite (`sqlite-jdbc` in `lib/`). The project retains two independent launchers:

- `GuiMain` — Swing application backed by `feedback.db`.
- `Main` — console demonstration backed only by in-memory data. It never opens or writes the SQLite database.

## Launch

From the project folder:

- Windows: `run.bat gui` or `run.bat console` (run `run.bat` with no argument to choose interactively).
- Linux/macOS: `./run.sh gui` or `./run.sh console` (run `./run.sh` with no argument to choose interactively).

The scripts compile source into `out/` and run the selected launcher. Manual class-path launch is also supported:

```sh
javac -cp "lib/*" -d out <all source files>
java -cp "out;lib/*" GuiMain   # Windows
java -cp "out:lib/*" GuiMain   # Linux/macOS
```

From `src/`, the GUI can also be compiled/launched without specifying a class path; the application searches `lib/`, `../lib/`, and `../../lib/` for the SQLite JDBC jar and registers a JDBC driver bridge:

```sh
javac GuiMain.java
java GuiMain
```

## Fixed console demo accounts

These credentials are for the in-memory console demo only and are printed when it starts:

| Role | Username | Password |
|---|---|---|
| Admin | `admin` | `Admin@123` |
| Faculty | `gargi` | `Faculty@123` |
| Faculty | `shandry` | `Faculty@123` |
| Student | `vishnu` | `Student@123` |

They are not inserted into the GUI database. A new GUI database still requires first-time admin setup. An existing legacy default admin is still required to change the old password on login.

## Updated dashboard UI

The admin Summary tab now uses a modern card-based dashboard built with Java Swing and Java2D (no web frontend). It displays approved students, faculty, courses, anonymous feedback responses, pending approvals, category averages, rating distribution, faculty rating overview, and a system snapshot. All figures are read from the existing SQLite database through the current application services and analytics repository.

## Existing application features

- Student self-registration remains `PENDING` until administrator approval.
- Approval supports roster comparison, manual verification method/note, approver/time, duplicate prevention and rejection reason.
- Optional college roster with CSV import; anonymous feedback with category ratings, optional comments and database-enforced one-per-student/course/period receipts.
- Minimum-response privacy threshold, filters and Java2D analytics; faculty access is limited to its own courses.
- Salted PBKDF2 password hashes, prepared SQL statements, validation, role checks and five-failure login lockout.
- Database schema upgrades run automatically after creating a timestamped backup under `backups/`.

## Tests

Run from the project folder after compiling:

```sh
mkdir -p tests-out
javac -cp "out:lib/*" -d tests-out tests/SystemTests.java tests/gui/GuiSmokeTest.java
java -cp "out:lib/*:tests-out" SystemTests feedback.db
java -cp "out:lib/*:tests-out" gui.GuiSmokeTest feedback.db /tmp/sffs-gui-shots
```

`SystemTests` contains 57 checks and runs against a temporary copy of the database. The GUI smoke test renders the dashboards and requires a desktop session (or `xvfb-run` on Linux), for example:

```sh
xvfb-run -a java -cp "out:lib/*:tests-out" gui.GuiSmokeTest feedback.db /tmp/sffs-gui-shots
```
