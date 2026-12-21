#!/usr/bin/env bash
# Runs inside the emulator step of .github/workflows/demo.yml, on a real API 34 Pixel 6.
# It does two things, in this order, because the stills matter more than the clip:
#
#   1. stills for the README and the docs site, taken from the real debug APK with seeded
#      tasks: shot-home.png, shot-due.png, shot-add.png, shot-edit.png, shot-schedule.png,
#      shot-lists.png, shot-profile.png, shot-wide.png (landscape/tablet layout) and a
#      best-effort shot-widget.png from the launcher.
#   2. a short recording of the core loop: demo.mp4.
#
# A still that cannot be taken is logged and never aborts the run; the run fails only when
# the app itself never reaches the foreground, so a broken build can never publish pictures
# of something else. Everything lands in $OUT (default demo-out).
set -u
PKG=com.abdullah.glasstodo
# MainActivity is android:exported="false"; the launcher entry point is the enabled
# activity-alias .IconGt, so adb must start that component, not .MainActivity.
LAUNCH=$PKG/.IconGt
APK=${APK:-app/build/outputs/apk/debug/GlassTodo-debug.apk}
OUT=${OUT:-demo-out}
mkdir -p "$OUT"
[ -f "$APK" ] || APK=$(ls app/build/outputs/apk/debug/*.apk | head -1)
echo "APK: $APK"
say() { echo "[shots] $*"; }

focus_now() { adb shell dumpsys window 2>/dev/null | grep -m1 -E 'mCurrentFocus|mFocusedApp' | tr -d '\r'; }

# uiautomator, not the window-focus line: focus is unreliable on a cold emulator, and the
# app's own hierarchy is what the taps actually need.
dump_ui() { # $1 = file name inside $OUT (default ui.xml)
  local f=${1:-ui.xml}
  adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1
  adb shell uiautomator dump /sdcard/ui.xml >"$OUT/$f.log" 2>&1
  adb pull /sdcard/ui.xml "$OUT/$f" >/dev/null 2>&1
  [ -s "$OUT/$f" ] && grep -q 'hierarchy' "$OUT/$f"
}
ui_has_app() { dump_ui ui.xml && grep -q "package=\"$PKG\"" "$OUT/ui.xml"; }

wait_ui() {
  local i
  for i in $(seq 1 45); do
    if ui_has_app; then say "app UI on screen after ${i} checks"; return 0; fi
    sleep 1
  done
  say "APP UI NEVER APPEARED (last focus: $(focus_now))"
  return 1
}

launch() {
  adb shell am force-stop $PKG >/dev/null 2>&1
  adb shell am start -W -n "$LAUNCH" 2>&1 | tail -3
  wait_ui && return 0
  say "retrying with the launcher intent"
  adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
  wait_ui && return 0
  adb shell am start -W -n "$LAUNCH" 2>&1 | tail -3
  wait_ui
}

# --- tap by visible text / content description, using uiautomator bounds ---
center() { # $1 = attr (text|content-desc) $2 = value
  UIX="$OUT/ui.xml" python3 - "$1" "$2" <<'PY'
import os, re, sys, xml.etree.ElementTree as ET
attr, val = sys.argv[1], sys.argv[2]
try:
    root = ET.parse(os.environ["UIX"]).getroot()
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
tap() { # $1 attr $2 value  (retries: a tap target can lag a beat behind an animation)
  local xy attempt
  for attempt in 1 2 3; do
    dump_ui ui.xml
    if xy=$(center "$1" "$2"); then
      adb shell input tap $xy
      return 0
    fi
    [ "$attempt" -lt 3 ] && sleep 2
  done
  say "NOT FOUND: $1=$2"
  cp "$OUT/ui.xml" "$OUT/ui-missing-$(echo "$2" | tr -c 'A-Za-z0-9' _).xml" 2>/dev/null
  return 1
}
close_ime() { # the inline field's Add button sits above the keyboard, but Save hides under it
  local shown
  shown=$(adb shell dumpsys input_method 2>/dev/null | grep -c 'mInputShown=true' || true)
  if [ "${shown:-0}" -gt 0 ]; then
    adb shell input keyevent 4 >/dev/null 2>&1 || true
    sleep 1
  fi
}
swipe_card() { # $1 = card text, $2 = right|left
  local xy cy x1 x2
  dump_ui ui.xml
  xy=$(center text "$1") || { say "SWIPE TARGET NOT FOUND: $1"; return 1; }
  cy=$(echo "$xy" | awk '{print $2}')
  if [ "$2" = right ]; then x1=90; x2=650; else x1=650; x2=90; fi
  say "swipe $2 on \"$1\" at y=$cy"
  adb shell input swipe $x1 $cy $x2 $cy 260
}
shot() { # $1 = file name
  adb exec-out screencap -p > "$OUT/$1" 2>/dev/null
  local n
  n=$(wc -c < "$OUT/$1" 2>/dev/null || echo 0)
  say "still $1: $n bytes"
  [ "${n:-0}" -gt 20000 ] || say "WARNING: $1 looks empty"
}

adb wait-for-device
adb shell input keyevent 82 >/dev/null 2>&1 || true
adb shell settings put global window_animation_scale 1
adb shell settings put global transition_animation_scale 1
adb shell settings put global animator_duration_scale 1
adb install -r "$APK" || { echo "install failed"; exit 1; }
# v1.6.0 asks for POST_NOTIFICATIONS on first launch; granting it up front keeps the system
# dialog out of the screenshots (and out of the way of every tap below).
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true

# --- seed tasks: first launch creates the prefs dir, then we overwrite and relaunch ---
seed() {
  local TODAY DEV_HHMM NOW_MS SOON LATE
  TODAY=$(adb shell date +%F | tr -d '\r')
  DEV_HHMM=$(adb shell date +%H:%M | tr -d '\r')
  NOW_MS=$(($(date +%s) * 1000))
  # Times come from the device's own clock, so no timezone guessing is involved.
  # soon = 9 min out (its countdown reads 0:09 and drops to 0:08 while the stills run),
  # late = 12 min ago (the red "متأخر" state and the "Due now" banner).
  SOON=$(python3 -c "import datetime,sys; print((datetime.datetime.strptime(sys.argv[1],'%H:%M')+datetime.timedelta(minutes=9)).strftime('%H:%M'))" "$DEV_HHMM")
  LATE=$(python3 -c "import datetime,sys; print((datetime.datetime.strptime(sys.argv[1],'%H:%M')-datetime.timedelta(minutes=12)).strftime('%H:%M'))" "$DEV_HHMM")
  say "device time $DEV_HHMM -> soon=$SOON late=$LATE"
  python3 - "$TODAY" "$NOW_MS" "$SOON" "$LATE" <<'PY'
import json, sys, html
today, now, soon, late = sys.argv[1], int(sys.argv[2]), sys.argv[3], sys.argv[4]
items = [
 dict(id="d1", text="Fix widget refresh bug", done=False, updatedAt=now-5000, deleted=False,
      createdAt=now-5000, dueDate=today, tag="work", emoji="\U0001F6E0", time=soon, durationMin=45, repeat=None),
 dict(id="d2", text="اشتري لبن وعيش", done=False, updatedAt=now-4000, deleted=False,
      createdAt=now-4000, dueDate=today, tag="groceries", emoji="\U0001F95B", time=None, durationMin=None, repeat=None),
 dict(id="d3", text="Push the GlassTodo release", done=False, updatedAt=now-3000, deleted=False,
      createdAt=now-3000, dueDate=today, tag="work", emoji="\U0001F4E6", time=late, durationMin=30, repeat=None),
 dict(id="d4", text="Read the Compose docs", done=False, updatedAt=now-2000, deleted=False,
      createdAt=now-2000, dueDate=today, tag="personal", emoji="\U0001F4DA", time=None, durationMin=None, repeat="dow:1,3,5"),
 dict(id="d5", text="Review the sync errors", done=True, updatedAt=now-1000, deleted=False,
      createdAt=now-1000, dueDate=today, tag="work", emoji="\u2705", time=None, durationMin=None, repeat=None),
]
xml = '<?xml version=\'1.0\' encoding=\'utf-8\' standalone=\'yes\' ?>\n<map>\n    <string name="items">%s</string>\n</map>\n' % html.escape(json.dumps(items, ensure_ascii=False), quote=True)
open("/tmp/todo_prefs.xml", "w", encoding="utf-8").write(xml)
PY
  cat > /tmp/sync_prefs.xml <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="url">https://glasstodo.abdullah684u.workers.dev</string>
    <string name="token">ci-emulator-placeholder</string>
</map>
XML
  adb push /tmp/todo_prefs.xml /data/local/tmp/todo_prefs.xml >/dev/null
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/todo_prefs.xml shared_prefs/todo_prefs.xml'" \
    || say "WARN: seeding the task list failed"
  say "seeded prefs: $(adb shell "run-as $PKG cat shared_prefs/todo_prefs.xml" 2>/dev/null | wc -c) bytes"
  # Since the accounts work the app opens on the sign-in screen and nothing else shows until
  # it is configured. A placeholder sync config keeps the emulator on the home screen: the
  # token never reaches a server, sync just reports its error, and the stills stay honest.
  adb push /tmp/sync_prefs.xml /data/local/tmp/sync_prefs.xml >/dev/null 2>&1
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/sync_prefs.xml shared_prefs/sync_prefs.xml'" \
    || say "WARN: seeding the sync config failed"
  say "seeded sync config: $(adb shell "run-as $PKG cat shared_prefs/sync_prefs.xml" 2>/dev/null | wc -c) bytes"
}

launch || { echo "app did not start; aborting before taking pictures"; exit 1; }
sleep 4
adb shell am force-stop $PKG >/dev/null 2>&1
seed
launch || { echo "app did not start after seeding; aborting"; exit 1; }
sleep 5

# ---------------- stills ----------------
# The "Due now" banner covers the header when a seeded task is already late; keep one picture
# of it, then dismiss it so every other still shows the list instead of the banner.
for i in 1 2 3; do
  dump_ui ui.xml
  grep -q 'Due now' "$OUT/ui.xml" 2>/dev/null && break
  sleep 2
done
if grep -q 'Due now' "$OUT/ui.xml" 2>/dev/null; then
  shot shot-due.png
  tap content-desc "Dismiss" || true
  sleep 3
fi
shot shot-home.png

# the inline add field: "+" opens it at the top and the keyboard comes up by itself
tap content-desc "New task" || true
sleep 3
adb shell input text "Call%sthe%sdentist"
sleep 2
shot shot-add-keyboard.png
close_ime
sleep 2
shot shot-add.png
tap text "Close" || true
sleep 2

# the full edit sheet: tap a card, then scroll to the schedule block
tap text "Fix widget refresh bug" || true
sleep 3
shot shot-edit.png
adb shell input swipe 540 1700 540 1000 400
sleep 2
shot shot-schedule.png
tap text "Chosen days" || true
sleep 2
shot shot-schedule-days.png
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 2

tap text "All lists" || true
sleep 3
shot shot-lists.png
tap text "Profile" || true
sleep 3
shot shot-profile.png
tap text "Home" || true
sleep 3

# landscape: the wide layout swaps the bottom bar for a navigation rail and opens a detail pane
adb shell settings put system accelerometer_rotation 0 >/dev/null 2>&1
adb shell settings put system user_rotation 1 >/dev/null 2>&1
sleep 4
tap text "Fix widget refresh bug" || true
sleep 3
shot shot-wide.png
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 1
adb shell settings put system user_rotation 0 >/dev/null 2>&1
adb shell settings put system accelerometer_rotation 1 >/dev/null 2>&1
sleep 3

# --- best effort: put the 4x2 widget on the launcher and grab it ---
adb shell input keyevent 3 >/dev/null 2>&1 || true
sleep 3
adb shell input swipe 540 1500 540 1500 1200 >/dev/null 2>&1 || true
sleep 3
tap text "Widgets" || true
sleep 3
# The picker lists every app alphabetically; Glass Todo is well below the fold.
for i in 1 2 3 4 5 6 7 8; do
  dump_ui ui-picker.xml
  grep -q 'text="Glass Todo"' "$OUT/ui-picker.xml" 2>/dev/null && break
  say "picker: Glass Todo not on screen yet (scroll $i)"
  adb shell input swipe 540 1600 540 800 350 >/dev/null 2>&1 || true
  sleep 2
done
tap text "Glass Todo" || true
sleep 4
dump_ui ui-widget-preview.xml
say "widget preview dump: $(wc -c < "$OUT/ui-widget-preview.xml" 2>/dev/null || echo 0) bytes"
# long-press the preview, then drag it up to the first free row of the home screen
PREVIEW_XY=$(UIX="$OUT/ui-widget-preview.xml" python3 scripts/widget-preview-xy.py)
say "widget preview at: ${PREVIEW_XY:-not found}"
if [ -n "${PREVIEW_XY:-}" ]; then
  adb shell input swipe $PREVIEW_XY 540 700 1600 >/dev/null 2>&1 || true
  sleep 5
fi
adb shell input keyevent 3 >/dev/null 2>&1 || true
sleep 3
shot shot-widget.png
dump_ui ui-launcher.xml
say "launcher has the widget's plus: $(grep -c 'text="+"' "$OUT/ui-launcher.xml" 2>/dev/null || echo 0)"

# ---------------- the clip ----------------
adb shell am force-stop $PKG >/dev/null 2>&1
seed
adb shell rm -f /sdcard/demo.mp4
adb shell screenrecord --time-limit 50 --size 720x1600 --bit-rate 6000000 /sdcard/demo.mp4 &
REC=$!
sleep 2
adb shell am start -W -n "$LAUNCH" >/dev/null 2>&1  # cold start: splash plays
wait_ui || say "WARN: the app did not come up for the recording"
sleep 4
tap content-desc "New task" || true; sleep 2
adb shell input text "Call%sthe%sdentist"; sleep 2
tap content-desc "Add task" || true; sleep 3
tap text "Call the dentist" || true; sleep 2
tap text "Mark done" || true; sleep 3
swipe_card "Fix widget refresh bug" right || true; sleep 3
wait $REC
adb pull /sdcard/demo.mp4 "$OUT/demo.mp4" >/dev/null 2>&1 || true

ls -la "$OUT"
{
  echo "stills=$(ls "$OUT"/shot-*.png 2>/dev/null | wc -l)"
  echo "video_bytes=$(wc -c < "$OUT/demo.mp4" 2>/dev/null || echo 0)"
  echo "seeded_cards_visible=$(grep -c 'Fix widget refresh bug' "$OUT/ui.xml" 2>/dev/null || echo 0)"
  echo "device_time=$(adb shell date +%H:%M | tr -d '\r')"
} > "$OUT/notes.txt"
cat "$OUT/notes.txt"

# --- the two reported bugs, with evidence ---
bash scripts/verify-bugs.sh || echo "[verify] script exited $?"
