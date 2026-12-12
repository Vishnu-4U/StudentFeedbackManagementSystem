#!/usr/bin/env bash
set -e
cd "$(dirname "$0")" || exit 1
command -v javac >/dev/null 2>&1 || { echo "javac not found. Install JDK 21 or newer." >&2; exit 1; }
mode="${1:-}"
if [[ -z "$mode" ]]; then
  echo "Choose launch mode:"
  echo "  1. GUI"
  echo "  2. Console demo"
  read -r -p "Enter 1 or 2 [1]: " choice
  [[ "$choice" == "2" ]] && mode=console || mode=gui
fi
case "$mode" in gui|console) ;; *) echo "Usage: ./run.sh [gui|console]" >&2; exit 2 ;; esac
mkdir -p out
javac -encoding UTF-8 -cp 'lib/*' -d out $(find src -name '*.java' -print)
if [[ "$mode" == console ]]; then
  exec java -cp 'out:lib/*' Main
else
  exec java -cp 'out:lib/*' GuiMain
fi
