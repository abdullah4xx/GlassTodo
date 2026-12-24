#!/usr/bin/env bash
# Reproduces the 1.9.19 widget failure on a real API 34 emulator with a real store.
# Branch-only diagnostic: never merged, never shipped. Runs inside record-demo.sh after
# the seed, so the store it reads is the same one the stills are taken from.
set -u
PKG=com.abdullah.glasstodo
OUT=${OUT:-demo-out}
say() { echo "[repro] $*"; }

say "seeded todo_prefs bytes: $(adb shell "run-as $PKG cat shared_prefs/todo_prefs.xml" 2>/dev/null | wc -c)"
say "seeded dueDate fields: $(adb shell "run-as $PKG cat shared_prefs/todo_prefs.xml" 2>/dev/null | grep -o 'dueDate' | wc -l)"
say "device date: $(adb shell date +%F | tr -d '\r')"

say "=== A: widget preview (app-side rows, real store) ==="
adb logcat -c
adb shell am start -W -a com.abdullah.glasstodo.WIDGET_PREVIEW -n $PKG/.IconWidgetPreview >/dev/null 2>&1
sleep 10
adb exec-out screencap -p > "$OUT/A-preview.png" 2>/dev/null
adb logcat -d -v brief -s GlassTodoWidget:V AndroidRuntime:E | tr -d '\r' | tail -120
adb shell am force-stop "$PKG"
sleep 2

say "=== B: real AppWidgetHost + real TodoWidgetService collection ==="
adb shell appwidget grantbind --package "$PKG" || say "grantbind failed"
adb logcat -c
adb shell am start -W -n $PKG/.WidgetHostRepro >/dev/null 2>&1
sleep 25
adb exec-out screencap -p > "$OUT/B-host.png" 2>/dev/null
adb logcat -d -v brief -s WREPRO:V AndroidRuntime:E RemoteViews:V RemoteViewsAdapter:V | tr -d '\r' | tail -200
say "=== B: service record ==="
adb shell dumpsys activity services "$PKG" 2>/dev/null | grep -iE 'ServiceRecord|app=|TodoWidgetService' | head -10
say "=== B: reflection / export failures in the full log ==="
adb logcat -d | tr -d '\r' | grep -iE 'setColorFilter|NoSuchMethod|ActionException|SecurityException|not exported|Bad app widget|RemoteViews' | tail -40
adb shell am force-stop "$PKG"
sleep 1
say "=== repro block done ==="
