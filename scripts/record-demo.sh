#!/usr/bin/env bash
# Records a real screen recording of the debug APK on a running emulator.
# Order: cold launch (splash) -> cards enter -> open add sheet -> type -> save -> complete the task
#        -> All lists -> swipe a card right (complete) -> swipe another left (delete + undo snackbar).
# Whole run is ~50 s. Output: demo.mp4 (and ui dumps on failure) in $OUT (default ./demo-out).
# Exits non-zero if the app never reaches the foreground or a tap target is missing, so a
# broken recording can never be published as a good one.
set -u
PKG=com.abdullah.glasstodo
# MainActivity is android:exported="false"; the launcher entry point is the enabled
# activity-alias .IconGt, so adb must start that component, not .MainActivity.
LAUNCH=$PKG/.IconGt
APK=${APK:-app/build/outputs/apk/debug/GlassTodo-debug.apk}
OUT=${OUT:-demo-out}
FAILED=0
UNDO_SEEN=0
mkdir -p "$OUT"
[ -f "$APK" ] || APK=$(ls app/build/outputs/apk/debug/*.apk | head -1)
echo "APK: $APK"

focus_now() {
  adb shell dumpsys window 2>/dev/null | grep -m1 -E 'mCurrentFocus|mFocusedApp' | tr -d '\r'
}

wait_foreground() { # waits until the app owns the focused window
  local i f
  for i in $(seq 1 25); do
    f=$(focus_now)
    case "$f" in
      *"$PKG"*) echo "foreground: $f"; return 0 ;;
    esac
    sleep 1
  done
  echo "APP NEVER REACHED FOREGROUND (last focus: ${f:-unknown})"
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/ui-not-foreground.xml" >/dev/null 2>&1
  return 1
}

launch() { # cold start the app and confirm it is on screen
  adb shell am force-stop $PKG >/dev/null 2>&1
  adb shell am start -n "$LAUNCH" 2>&1 | tail -2
  wait_foreground || { adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; wait_foreground; }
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
tap() { # $1 attr $2 value
  local xy
  xy=$(UIX="$OUT/ui.xml" center "$1" "$2") || {
    echo "NOT FOUND: $1=$2"
    cp "$OUT/ui.xml" "$OUT/ui-missing-$(echo "$2" | tr -c 'A-Za-z0-9' _).xml" 2>/dev/null
    return 1
  }
  adb shell input tap $xy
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
adb shell screenrecord --time-limit 70 --size 720x1600 --bit-rate 6000000 /sdcard/demo.mp4 &
REC=$!
sleep 2
adb shell am start -n "$LAUNCH" >/dev/null          # cold start: splash plays
wait_foreground || FAILED=$((FAILED+1))
sleep 4                                             # splash + cards enter
sleep 3                                             # let the home settle
tap content-desc "New task" || FAILED=$((FAILED+1)); sleep 2    # sheet rises
adb shell input text "Call%sthe%sdentist"; sleep 2              # sheet auto-focuses the name field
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
ls -la "$OUT"
{
  echo "failed_tap_targets=$FAILED"
  echo "undo_snackbar=$UNDO_SEEN"
  echo "seeded_cards_visible=$(grep -c 'Fix widget refresh bug' "$OUT/ui.xml" 2>/dev/null || echo 0)"
} > "$OUT/notes.txt"
cat "$OUT/notes.txt"
test -s "$OUT/demo.mp4" || { echo "no video was pulled"; exit 1; }
[ "$FAILED" -eq 0 ] || { echo "$FAILED step(s) failed; see ui-missing-*.xml"; exit 1; }
echo "demo recorded"
