@echo off
setlocal EnableDelayedExpansion
cd /d "%~dp0"
where javac >nul 2>nul || (echo javac not found. Install JDK 21 or newer.& exit /b 1)
set "MODE=%~1"
if "%MODE%"=="" (
  echo Choose launch mode:
  echo   1. GUI
  echo   2. Console demo
  set /p "CHOICE=Enter 1 or 2: "
  if "!CHOICE!"=="" set "CHOICE=1"
  if "!CHOICE!"=="2" (set "MODE=console") else (set "MODE=gui")
)
if /I not "%MODE%"=="gui" if /I not "%MODE%"=="console" (echo Usage: run.bat [gui^|console]& exit /b 2)
if not exist out mkdir out
javac -encoding UTF-8 -cp "lib\*" -d out src\GuiMain.java src\Main.java src\database\*.java src\gui\*.java src\interfaces\*.java src\models\*.java src\security\*.java src\services\*.java src\exceptions\*.java
if errorlevel 1 (echo Compilation failed.& exit /b 1)
if /I "%MODE%"=="console" (java -cp "out;lib\*" Main) else (java -cp "out;lib\*" GuiMain)
endlocal
