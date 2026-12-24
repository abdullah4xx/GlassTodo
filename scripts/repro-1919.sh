#!/usr/bin/env bash
# Reproduces the 1.9.19 widget failure on a real API 34 emulator with a real store.
# Branch-only diagnostic: never merged, never shipped.
set -u
PKG=com.abdullah.glasstodo
OUT=repro-out
mkdir -p "$OUT"
say() { echo "[repro] $*"; }

APK=$(ls app/build/outputs/apk/debug/*.apk 2>/dev/null | head -1)
say "apk=$APK"
adb install -r "$APK" >/dev/null 2>&1 || say "install failed"
adb shell pm clear "$PKG" >/dev/null 2>&1 || true
adb shell am start -W -n $PKG/.IconGt >/dev/null 2>&1
sleep 10

# shellcheck disable=SC1091
. scripts/seed-tasks.sh
seed en
say "seeded todo_prefs bytes: $(adb shell "run-as $PKG cat shared_prefs/todo_prefs.xml" 2>/dev/null | wc -c)"
say "seeded rows: $(adb shell "run-as $PKG cat shared_prefs/todo_prefs.xml" 2>/dev/null | grep -o 'dueDate' | wc -l) dueDate fields"
adb shell am force-stop "$PKG"
sleep 2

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
say "=== B: is the service bound ==="
adb shell dumpsys activity services "$PKG" 2>/dev/null | grep -iE 'ServiceRecord|app=|TodoWidgetService|bind' | head -20
say "=== B: any security/reflection failure in the full log ==="
adb logcat -d | tr -d '\r' | grep -iE 'setColorFilter|NoSuchMethod|ActionException|SecurityException|not exported|Bad app widget' | tail -40

say "=== done ==="
ls -l "$OUT" 2>/dev/null
