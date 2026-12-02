#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
ADB="${ANDROID_HOME:-$HOME/Library/Android/sdk}/platform-tools/adb"
"$ADB" reverse tcp:8765 tcp:8765
exec python3 backend/server.py --db backend/bugs.sqlite3
