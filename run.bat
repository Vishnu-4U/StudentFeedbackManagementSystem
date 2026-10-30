@echo off
rem Compiles the project and starts the Swing GUI. Double-click or run from any folder.
cd /d "%~dp0"

where javac >nul 2>nul
if errorlevel 1 (
  echo javac not found. Install a JDK ^(version 21 or newer^) and try again.
  pause
  exit /b 1
)
if not exist lib\sqlite-jdbc*.jar (
  echo No sqlite-jdbc jar in the lib folder. Put the sqlite-jdbc jar into lib\ and run again.
  pause
  exit /b 1
)

if not exist out mkdir out
rem lib\* picks up whatever sqlite-jdbc version is in lib\ - no version number needed.
javac -encoding UTF-8 -cp "lib\*" -d out src\GuiMain.java src\Main.java src\database\*.java src\gui\*.java src\interfaces\*.java src\models\*.java src\security\*.java src\services\*.java src\exceptions\*.java
if errorlevel 1 (
  echo Compilation failed.
  pause
  exit /b 1
)
java -cp "out;lib\*" GuiMain
if errorlevel 1 pause
