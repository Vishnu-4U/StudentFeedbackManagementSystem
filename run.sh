#!/usr/bin/env bash
# Compiles the project and starts the Swing GUI. Run from anywhere: ./run.sh
cd "$(dirname "$0")" || exit 1

if ! command -v javac >/dev/null 2>&1; then
  echo "javac not found. Install a JDK (version 21 or newer) and try again." >&2
  exit 1
fi
if ! ls lib/sqlite-jdbc*.jar >/dev/null 2>&1; then
  echo "No sqlite-jdbc jar in the lib folder. Put the sqlite-jdbc jar into lib/ and run again." >&2
  exit 1
fi

mkdir -p out
# Classpath lib/* picks up whatever sqlite-jdbc version is in lib/ (no version number needed).
javac -encoding UTF-8 -cp "lib/*" -d out $(find src -name "*.java") || { echo "Compilation failed." >&2; exit 1; }
exec java -cp "out:lib/*" GuiMain
