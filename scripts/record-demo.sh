#!/usr/bin/env bash
# Records a real screen recording of the debug APK on a running emulator.
# Order: cold launch (splash) -> cards enter -> open add sheet -> type -> save -> complete the task.
# Whole run is ~45 s. Output: demo.mp4 (and ui dumps on failure) in $OUT (default ./demo-out).
set -u
PKG=com.abdullah.glasstodo
APK=${APK:-app/build/outputs/apk/debug/GlassTodo-debug.apk}
OUT=${OUT:-demo-out}
mkdir -p "$OUT"
[ -f "$APK" ] || APK=$(ls app/build/outputs/apk/debug/*.apk | head -1)

adb wait-for-device
adb shell input keyevent 82 >/dev/null 2>&1 || true
adb shell settings put global window_animation_scale 1
adb shell settings put global transition_animation_scale 1
adb shell settings put global animator_duration_scale 1
adb install -r "$APK"

# --- seed a few tasks (first launch creates the prefs dir, then we overwrite and relaunch) ---
adb shell am start -n $PKG/.MainActivity >/dev/null 2>&1 || adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null
sleep 5
adb shell am force-stop $PKG
TODAY=$(adb shell date +%F | tr -d '\r')
NOW_MS=$(($(date +%s) * 1000))
python3 - "$TODAY" "$NOW_MS" <<'PY'
import json, sys, html
today, now = sys.argv[1], int(sys.argv[2])
items = [
 dict(id="d1", text="Fix widget refresh bug", done=False, updatedAt=now-4000, deleted=False, createdAt=now-4000, dueDate=today, tag="work", emoji="\U0001F6E0"),
 dict(id="d2", text="اشتري لبن وعيش", done=False, updatedAt=now-3000, deleted=False, createdAt=now-3000, dueDate=today, tag="groceries", emoji="\U0001F95B"),
 dict(id="d3", text="Push GlassTodo release", done=False, updatedAt=now-2000, deleted=False, createdAt=now-2000, dueDate=today, tag="work", emoji="\U0001F4E6"),
 dict(id="d4", text="Read the Compose docs", done=True, updatedAt=now-1000, deleted=False, createdAt=now-1000, dueDate=today, tag="personal", emoji="\U0001F4DA"),
]
xml = '<?xml version=\'1.0\' encoding=\'utf-8\' standalone=\'yes\' ?>\n<map>\n    <string name="items">%s</string>\n</map>\n' % html.escape(json.dumps(items, ensure_ascii=False), quote=True)
open("/tmp/todo_prefs.xml", "w", encoding="utf-8").write(xml)
PY
adb push /tmp/todo_prefs.xml /data/local/tmp/todo_prefs.xml >/dev/null
adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/todo_prefs.xml shared_prefs/todo_prefs.xml'"

# --- helpers: tap by visible text / content description using uiautomator bounds ---
center() { # $1 = attr (text|content-desc) $2 = value
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1
  python3 - "$1" "$2" <<'PY'
import os, re, sys, xml.etree.ElementTree as ET
attr, val = sys.argv[1], sys.argv[2]
try:
    root = ET.parse(os.environ.get("UIX", "demo-out/ui.xml")).getroot()
except Exception:
    sys.exit(1)
nodes = list(root.iter("node"))
hit = [n for n in nodes if n.get(attr) == val] or [n for n in nodes if val in (n.get(attr) or "")]
if not hit:
    sys.exit(1)
x1, y1, x2, y2 = map(int, re.findall(r"\d+", hit[0].get("bounds")))
print((x1 + x2) // 2, (y1 + y2) // 2)
PY
}
tap() { # $1 attr $2 value
  local xy
  xy=$(UIX="$OUT/ui.xml" center "$1" "$2") || { echo "NOT FOUND: $1=$2"; cp "$OUT/ui.xml" "$OUT/ui-missing-$(echo "$2" | tr -c 'A-Za-z0-9' _).xml" 2>/dev/null; return 1; }
  adb shell input tap $xy
}

# --- record ---
adb shell rm -f /sdcard/demo.mp4
adb shell screenrecord --time-limit 55 --size 720x1600 --bit-rate 6000000 /sdcard/demo.mp4 &
REC=$!
sleep 2
adb shell am start -n $PKG/.MainActivity >/dev/null          # cold start: splash plays
sleep 4                                                         # splash + cards enter
sleep 3                                                         # let the home settle
tap content-desc "New task"; sleep 2                            # sheet rises
adb shell input text "Call%sthe%sdentist"; sleep 2             # sheet auto-focuses the name field
tap text "Save"; sleep 3                                        # new card enters
tap text "Call the dentist"; sleep 2                            # task detail
tap text "Mark done"; sleep 3                                   # completes
tap text "All lists"; sleep 3                                   # All Lists tab
sleep 20                                                        # tail so nothing is cut off
wait $REC
adb pull /sdcard/demo.mp4 "$OUT/demo.mp4"
ls -la "$OUT"
test -s "$OUT/demo.mp4"
