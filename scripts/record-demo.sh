#!/usr/bin/env bash
# Records a real screen recording of the debug APK on a running emulator.
# Order: cold launch (splash) -> cards enter -> open add sheet -> type -> set a time in the
#        time picker -> save -> complete the task -> All lists -> swipe a card right (complete)
#        -> swipe another left (delete + undo snackbar).
# The seeded cards include one due ~75 s out, so its countdown visibly ticks during the clip,
# and one that is already late, so the red "متأخر" state is on screen.
# Whole run is ~60 s. Output: demo.mp4, a few stills for the README/site (shot-*.png) and
# ui dumps on failure, all in $OUT (default ./demo-out).
# Exits non-zero if the app never reaches the foreground or a tap target is missing, so a
# broken recording can never be published as a good one. The stills and the widget attempt
# after the clip are best effort and never fail the run.
set -u
PKG=com.abdullah.glasstodo
# MainActivity is android:exported="false"; the launcher entry point is the enabled
# activity-alias .IconGt, so adb must start that component, not .MainActivity.
LAUNCH=$PKG/.IconGt
APK=${APK:-app/build/outputs/apk/debug/GlassTodo-debug.apk}
OUT=${OUT:-demo-out}
FAILED=0
UNDO_SEEN=0
PICKER_SEEN=0
WIDGET_SEEN=0
mkdir -p "$OUT"
[ -f "$APK" ] || APK=$(ls app/build/outputs/apk/debug/*.apk | head -1)
echo "APK: $APK"

focus_now() {
  adb shell dumpsys window 2>/dev/null | grep -m1 -E 'mCurrentFocus|mFocusedApp' | tr -d '\r'
}

# The window-focus line is not reliable on a cold emulator (a first launch can take
# 20-40 s while the APK is dexopted, and the focus line can still name the launcher
# while the app is already drawing). What the taps actually need is the app's own UI
# hierarchy, so wait for that instead.
ui_has_app() {
  adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml 2>/dev/null | grep -q "package=\"$PKG\""
}

wait_ui() { # waits until the app's own UI is the thing on screen
  local i
  for i in $(seq 1 60); do
    if ui_has_app; then
      echo "app UI on screen after ${i} checks"
      adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1
      return 0
    fi
    sleep 1
  done
  echo "APP UI NEVER APPEARED (last focus: $(focus_now))"
  adb pull /sdcard/ui.xml "$OUT/ui-not-foreground.xml" >/dev/null 2>&1
  return 1
}

launch() { # cold start the app and confirm its UI is on screen
  adb shell am force-stop $PKG >/dev/null 2>&1
  adb shell am start -W -n "$LAUNCH" 2>&1 | tail -3
  wait_ui && return 0
  echo "retrying with the launcher intent"
  adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
  wait_ui && return 0
  adb shell am start -W -n "$LAUNCH" 2>&1 | tail -3
  wait_ui
}

adb wait-for-device
adb shell input keyevent 82 >/dev/null 2>&1 || true
adb shell settings put global window_animation_scale 1
adb shell settings put global transition_animation_scale 1
adb shell settings put global animator_duration_scale 1
adb install -r "$APK" || { echo "install failed"; exit 1; }

# --- seed a few tasks (first launch creates the prefs dir, then we overwrite and relaunch) ---
launch || { echo "app did not start; aborting before recording"; exit 1; }
sleep 5
adb shell am force-stop $PKG
TODAY=$(adb shell date +%F | tr -d '\r')
DEV_HHMM=$(adb shell date +%H:%M | tr -d '\r')
NOW_MS=$(($(date +%s) * 1000))
# Times are computed from the device's own clock, so no timezone guessing is involved.
# soon = 75 s out (its countdown drops under a minute early in the clip and then ticks),
# late = 10 min ago (the red "متأخر" state).
SOON_HHMM=$(python3 -c "import datetime,sys; print((datetime.datetime.strptime(sys.argv[1],'%H:%M')+datetime.timedelta(seconds=75)).strftime('%H:%M'))" "$DEV_HHMM")
LATE_HHMM=$(python3 -c "import datetime,sys; print((datetime.datetime.strptime(sys.argv[1],'%H:%M')-datetime.timedelta(minutes=10)).strftime('%H:%M'))" "$DEV_HHMM")
echo "device time $DEV_HHMM -> soon=$SOON_HHMM late=$LATE_HHMM"
python3 - "$TODAY" "$NOW_MS" "$SOON_HHMM" "$LATE_HHMM" <<'PY'
import json, sys, html
today, now, soon, late = sys.argv[1], int(sys.argv[2]), sys.argv[3], sys.argv[4]
items = [
 dict(id="d1", text="Fix widget refresh bug", done=False, updatedAt=now-4000, deleted=False, createdAt=now-4000, dueDate=today, tag="work", emoji="\U0001F6E0", time=soon),
 dict(id="d2", text="اشتري لبن وعيش", done=False, updatedAt=now-3000, deleted=False, createdAt=now-3000, dueDate=today, tag="groceries", emoji="\U0001F95B", time=None),
 dict(id="d3", text="Push GlassTodo release", done=False, updatedAt=now-2000, deleted=False, createdAt=now-2000, dueDate=today, tag="work", emoji="\U0001F4E6", time=late),
 dict(id="d4", text="Read the Compose docs", done=True, updatedAt=now-1000, deleted=False, createdAt=now-1000, dueDate=today, tag="personal", emoji="\U0001F4DA", time=None),
]
xml = '<?xml version=\'1.0\' encoding=\'utf-8\' standalone=\'yes\' ?>\n<map>\n    <string name="items">%s</string>\n</map>\n' % html.escape(json.dumps(items, ensure_ascii=False), quote=True)
open("/tmp/todo_prefs.xml", "w", encoding="utf-8").write(xml)
PY
adb push /tmp/todo_prefs.xml /data/local/tmp/todo_prefs.xml >/dev/null
adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/todo_prefs.xml shared_prefs/todo_prefs.xml'" \
  || echo "WARN: seeding the task list failed"
echo "seeded prefs: $(adb shell "run-as $PKG cat shared_prefs/todo_prefs.xml" 2>/dev/null | wc -c) bytes"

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
tap() { # $1 attr $2 value  (retries: a tap target can lag a beat behind an animation)
  local xy attempt
  for attempt in 1 2 3; do
    if xy=$(UIX="$OUT/ui.xml" center "$1" "$2"); then
      adb shell input tap $xy
      return 0
    fi
    [ "$attempt" -lt 3 ] && sleep 2
  done
  echo "NOT FOUND: $1=$2"
  cp "$OUT/ui.xml" "$OUT/ui-missing-$(echo "$2" | tr -c 'A-Za-z0-9' _).xml" 2>/dev/null
  return 1
}
close_ime() { # the composer's Save sits under the keyboard, so hide it first
  local shown
  shown=$(adb shell dumpsys input_method 2>/dev/null | grep -c 'mInputShown=true' || true)
  if [ "${shown:-0}" -gt 0 ]; then
    adb shell input keyevent 4 >/dev/null 2>&1 || true
    sleep 1
  fi
}
swipe_card() { # $1 = card text, $2 = right|left
  local xy cy x1 x2
  xy=$(UIX="$OUT/ui.xml" center text "$1") || {
    echo "SWIPE TARGET NOT FOUND: $1"
    cp "$OUT/ui.xml" "$OUT/ui-missing-swipe-$(echo "$1" | tr -c 'A-Za-z0-9' _).xml" 2>/dev/null
    return 1
  }
  cy=$(echo "$xy" | awk '{print $2}')
  if [ "$2" = right ]; then x1=90; x2=650; else x1=650; x2=90; fi
  echo "swipe $2 on \"$1\" at y=$cy"
  adb shell input swipe $x1 $cy $x2 $cy 260
}

# --- record ---
adb shell rm -f /sdcard/demo.mp4
adb shell screenrecord --time-limit 80 --size 720x1600 --bit-rate 6000000 /sdcard/demo.mp4 &
REC=$!
sleep 2
adb shell am start -W -n "$LAUNCH" >/dev/null 2>&1  # cold start: splash plays
wait_ui || FAILED=$((FAILED+1))
sleep 4                                             # splash + cards enter
sleep 3                                             # let the home settle
tap content-desc "New task" || FAILED=$((FAILED+1)); sleep 2    # sheet rises
adb shell input text "Call%sthe%sdentist"; sleep 2              # sheet auto-focuses the name field
# best effort: show the new time picker. If the dialog is not there, close it and carry on
# so the rest of the clip is never left stuck behind a dialog.
if tap text "Set time"; then
  sleep 2
  if tap text "OK"; then PICKER_SEEN=1; sleep 1; else adb shell input keyevent 4; fi
fi
close_ime                                                            # Save hides under the IME
tap text "Save" || FAILED=$((FAILED+1)); sleep 3                # new card enters
tap text "Call the dentist" || FAILED=$((FAILED+1)); sleep 2    # task detail
tap text "Mark done" || FAILED=$((FAILED+1)); sleep 3           # completes
tap text "All lists" || FAILED=$((FAILED+1)); sleep 3           # All Lists tab
swipe_card "Fix widget refresh bug" right || FAILED=$((FAILED+1)); sleep 3   # swipe right completes
swipe_card "Push GlassTodo release" left || FAILED=$((FAILED+1)); sleep 1    # swipe left deletes
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1
grep -q 'text="Undo"' "$OUT/ui.xml" && UNDO_SEEN=1 || UNDO_SEEN=0
sleep 10                                            # tail: undo snackbar stays on screen
wait $REC
adb pull /sdcard/demo.mp4 "$OUT/demo.mp4"

# --- stills for the README and the docs site (after the clip, so they cannot disturb it) ---
still() { # $1 = file name
  adb exec-out screencap -p > "$OUT/$1" 2>/dev/null
  echo "still $1: $(wc -c < "$OUT/$1" 2>/dev/null) bytes"
}
tap text "Home" >/dev/null 2>&1 || true; sleep 2; still shot-home.png
tap text "All lists" >/dev/null 2>&1 || true; sleep 2; still shot-lists.png
tap content-desc "New task" >/dev/null 2>&1 || true; sleep 2; still shot-add.png
adb shell input keyevent 4 >/dev/null 2>&1 || true   # close the sheet

# --- best effort: put the 4x2 widget on the launcher and grab it ---
adb shell input keyevent 3 >/dev/null 2>&1 || true   # HOME
sleep 3
adb shell input swipe 360 1150 360 1150 1200 >/dev/null 2>&1 || true   # long press empty area
sleep 3
tap text "Widgets" >/dev/null 2>&1 || true
sleep 3
tap text "GlassTodo" >/dev/null 2>&1 || true
sleep 4
adb shell input swipe 360 900 360 1100 1400 >/dev/null 2>&1 || true     # drag the preview down
sleep 4
adb shell input keyevent 3 >/dev/null 2>&1 || true
sleep 3
still shot-widget.png
adb shell uiautomator dump /sdcard/ui2.xml >/dev/null 2>&1
adb pull /sdcard/ui2.xml "$OUT/ui-widget.xml" >/dev/null 2>&1
grep -q 'Fix widget refresh bug\|GlassTodo' "$OUT/ui-widget.xml" 2>/dev/null && WIDGET_SEEN=1 || WIDGET_SEEN=0

ls -la "$OUT"
{
  echo "failed_tap_targets=$FAILED"
  echo "undo_snackbar=$UNDO_SEEN"
  echo "time_picker=$PICKER_SEEN"
  echo "widget_on_launcher=$WIDGET_SEEN"
  echo "seeded_cards_visible=$(grep -c 'Fix widget refresh bug' "$OUT/ui.xml" 2>/dev/null || echo 0)"
  echo "device_time=$DEV_HHMM soon=$SOON_HHMM late=$LATE_HHMM"
} > "$OUT/notes.txt"
cat "$OUT/notes.txt"
test -s "$OUT/demo.mp4" || { echo "no video was pulled"; exit 1; }
[ "$FAILED" -eq 0 ] || { echo "$FAILED step(s) failed; see ui-missing-*.xml"; exit 1; }
echo "demo recorded"
