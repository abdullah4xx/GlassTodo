#!/usr/bin/env bash
# Runs inside the emulator step after scripts/record-demo.sh, on a real API 34 Pixel 6.
# It exists to answer two questions with evidence instead of opinion:
#
#   A. tapping the check ring on a task card — does it actually save?
#   B. the widget's "+" — does it open the composer, and does the composer render at all?
#
# Everything it learns goes to $OUT/verify.txt, and the ui dumps it relied on are copied
# into $OUT so the evidence travels with the run. Nothing here aborts the build: a broken
# answer is still an answer.
set -u
PKG=com.abdullah.glasstodo
LAUNCH=$PKG/.IconGt
OUT=${OUT:-demo-out}
mkdir -p "$OUT"
V="$OUT/verify.txt"
: > "$V"
say() { echo "[verify] $*" | tee -a "$V"; }
. scripts/seed-tasks.sh

dump_ui() { # $1 = file name inside $OUT
  adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/$1" >/dev/null 2>&1
  [ -s "$OUT/$1" ] && grep -q 'hierarchy' "$OUT/$1"
}

# prints "x y" for the clickable card row that contains $1, or for a node with text $1
card_xy() { # $1 = card text, $2 = dump file (default ui.xml)
  UIX="$OUT/${2:-ui.xml}" python3 - "$1" <<'PY'
import os, re, sys, xml.etree.ElementTree as ET
want = sys.argv[1]
try:
    root = ET.parse(os.environ["UIX"]).getroot()
except Exception:
    sys.exit(1)
parent = {c: p for p in root.iter() for c in p}
def box(n):
    return tuple(map(int, re.findall(r"\d+", n.get("bounds") or "")))
hit = None
for n in root.iter("node"):
    if want in (n.get("text") or ""):
        hit = n
        break
if hit is None:
    sys.exit(1)
row = hit
while row is not None and row.get("clickable") != "true":
    row = parent.get(row)
if row is None:
    row = hit
x1, y1, x2, y2 = box(row)
print((x1 + x2) // 2, (y1 + y2) // 2, x1, y1, x2, y2)
PY
}

prefs() { # writes the app's stored task list to $OUT/prefs.xml and prints its size
  adb shell "run-as $PKG cat shared_prefs/todo_prefs.xml" 2>/dev/null | tr -d '\r' > "$OUT/prefs.xml"
  wc -c < "$OUT/prefs.xml"
}
done_state() { # $1 = task id -> true/false/unknown
  prefs >/dev/null
  python3 - "$1" "$OUT/prefs.xml" <<'PY'
import html, json, re, sys
tid, path = sys.argv[1], sys.argv[2]
raw = open(path, encoding="utf-8", errors="replace").read()
m = re.search(r'<string name="items">(.*)</string>', raw, re.S)
if not m:
    print("unknown(len=%d)" % len(raw)); sys.exit(0)
try:
    items = json.loads(html.unescape(m.group(1)))
except Exception:
    print("unparsed"); sys.exit(0)
for it in items:
    if it.get("id") == tid:
        print("true" if it.get("done") else "false"); sys.exit(0)
print("missing")
PY
}

launch() {
  adb shell am force-stop $PKG >/dev/null 2>&1
  adb shell am start -W -n "$LAUNCH" 2>&1 | tail -2 | tee -a "$V"
  local i
  for i in $(seq 1 40); do
    dump_ui ui.xml && grep -q "package=\"$PKG\"" "$OUT/ui.xml" && return 0
    sleep 1
  done
  return 1
}

# ---------------- A. the done tick ----------------
say "=== A: tap the check ring on a task card ==="
# The demo recording already completes and swipes some of the seeded cards, so this test
# seeds its own list first and uses a card the recording never touches.
adb shell am force-stop $PKG >/dev/null 2>&1
seed
launch || say "WARN: app did not come up for test A"
sleep 6
BEFORE=$(done_state d4)
say "d4 (Read the Compose docs) done before tap: $BEFORE"
if dump_ui verify-a1.xml; then
  XY=$(card_xy "Read the Compose docs" verify-a1.xml)
  say "card row (x y x1 y1 x2 y2): ${XY:-not found}"
  if [ -n "${XY:-}" ]; then
    # the ring is 30dp, centred 12dp padding + 15dp in from the card's right edge
    DENS=$(adb shell wm density | grep -o '[0-9]\+' | head -1)
    [ -n "${DENS:-}" ] || DENS=420
    RING_X=$(printf '%s\n' "$XY" | awk -v d="$DENS" '{printf "%d", $5 - 27*d/160}')
    RING_Y=$(printf '%s\n' "$XY" | awk '{print $2}')
    say "tapping the ring at ($RING_X,$RING_Y) density=$DENS"
    adb shell input tap "$RING_X" "$RING_Y"
    sleep 4
    say "d4 done right after the tap: $(done_state d4)"
    adb exec-out screencap -p > "$OUT/verify-a-tapped.png" 2>/dev/null
    adb shell am force-stop $PKG >/dev/null 2>&1
    sleep 2
    adb shell am start -W -n "$LAUNCH" >/dev/null 2>&1
    sleep 6
    say "d4 done after killing and reopening the app: $(done_state d4)"
    dump_ui verify-a2.xml && say "relaunched ui dump saved"
    adb exec-out screencap -p > "$OUT/verify-a-relaunch.png" 2>/dev/null
  else
    say "FAIL: could not locate the card"
  fi
else
  say "FAIL: could not dump the ui"
fi

# ---------------- B. the widget's plus ----------------
say "=== B1: is the home screen actually up? ==="
# The seed writes a placeholder sync config so the app skips the sign-in gate; if that
# failed, every test below would be measuring the sign-in screen instead.
if dump_ui verify-b1.xml; then
  if grep -q 'Read the Compose docs' "$OUT/verify-b1.xml"; then
    say "B1 PASS: home screen with the seeded cards"
  else
    say "B1 FAIL: seeded cards are not on screen"
    python3 - "$OUT/verify-b1.xml" <<'PY' >> "$V"
import re, sys
x = open(sys.argv[1], encoding="utf-8").read()
print("visible text:", re.findall(r'text="([^"]{2,40})"', x)[:15])
PY
  fi
fi
adb exec-out screencap -p > "$OUT/verify-b1-home.png" 2>/dev/null

say "=== B2: tap the widget's + on the launcher ==="
adb shell input keyevent 3 >/dev/null 2>&1
sleep 3
if dump_ui verify-b2-launcher.xml && grep -q 'text="+"' "$OUT/verify-b2-launcher.xml"; then
  adb exec-out screencap -p > "$OUT/verify-b2-widget.png" 2>/dev/null
  XY=$(UIX="$OUT/verify-b2-launcher.xml" python3 - <<'PY'
import os, re, xml.etree.ElementTree as ET
root = ET.parse(os.environ["UIX"]).getroot()
for n in root.iter("node"):
    if (n.get("text") or "") == "+":
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PY
)
  say "widget plus at: ${XY:-not found}"
  if [ -n "${XY:-}" ]; then
    adb logcat -c >/dev/null 2>&1 || true
    adb shell input tap $XY
    sleep 6
    adb shell dumpsys activity activities 2>/dev/null | grep -m2 -E 'mResumedActivity|topResumedActivity' | tr -d '\r' | tee -a "$V"
    dump_ui verify-b2-after.xml
    if grep -q 'AddTodoActivity\|Add task\|New task' "$OUT/verify-b2-after.xml" 2>/dev/null; then
      say "B2 PASS: the widget's + opened the composer"
    else
      say "B2 FAIL: the widget's + did nothing"
    fi
    say "--- logcat around the tap ---"
    adb logcat -d 2>/dev/null | grep -iE 'AddTodoActivity|FATAL EXCEPTION|AndroidRuntime|glasstodo' | tail -40 | tee -a "$V"
    adb exec-out screencap -p > "$OUT/verify-b2-after.png" 2>/dev/null
  fi
else
  say "B2 SKIP: no widget on the launcher (text=\"+\" not in the dump)"
  python3 - "$OUT/verify-b2-launcher.xml" <<'PY' >> "$V" 2>/dev/null
import re, sys
x = open(sys.argv[1], encoding="utf-8").read()
print("launcher text:", re.findall(r'text="([^"]{1,30})"', x)[:25])
PY
fi

say "=== summary ==="
say "d4 before tap: $BEFORE | after tap: $(done_state d4)"
ls -la "$OUT" | tee -a "$V"
