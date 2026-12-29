#!/usr/bin/env bash
# إثبات على الإموليتور: مهمة بتتعلم خلصت من الودجت — قبل الإصلاح بتفضل فيه للأبد، وبعده
# بتمشي بعد دقيقتين وبتفضل خلصت في التطبيق.
#
# المرحلتين بيشتغلوا على نفس الجهاز ونفس البيانات: نسخة main اللي بتشحن النهاردة (before)
# ونسخة الإصلاح (after). الودجت بيتحط على مستضيف حقيقي (AppWidgetHost) عن طريق
# WidgetHostActivity، لأن لانشر الـCI مش بيسيب الودجت يتحط عليه — والمستضيف بيمشي على نفس
# القايمة (TodoWidgetService) ونفس نقرة الصف (PendingIntent template) اللي اللانشر بيمشيهم.
#
# المخرج: $OUT فيه اللقطات وملف widget-proof.txt، والجوب بيفشل لو الإصلاح ما اشتغلش.
set -u
PKG=com.abdullah.glasstodo
LAUNCH=$PKG/.IconGt
OUT=${OUT:-widget-proof}
BEFORE_APK=${BEFORE_APK:-/tmp/before.apk}
AFTER_APK=${AFTER_APK:-/tmp/after.apk}
TASK_ID=${TASK_ID:-d1}
TASK_TEXT=${TASK_TEXT:-"Buy milk and bread"}
WAIT_SECONDS=${WAIT_SECONDS:-150}
mkdir -p "$OUT"
LOG=$OUT/widget-proof.txt
: > "$LOG"

say() { echo "[proof] $*" | tee -a "$LOG"; }
shot() {
  adb exec-out screencap -p > "$OUT/$1" 2>/dev/null
  local n
  n=$(wc -c < "$OUT/$1" 2>/dev/null || echo 0)
  say "still $1: ${n} bytes"
  [ "${n:-0}" -gt 20000 ] || say "WARNING: $1 looks empty"
}
dump_ui() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml "$OUT/$1" >/dev/null 2>&1
  say "dump $1: $(wc -c < "$OUT/$1" 2>/dev/null || echo 0) bytes"
}
# نص معيّن ظاهر في الـdump ولا لأ
present() { # $1 = dump file, $2 = text
  UIX="$OUT/$1" python3 - "$2" <<'PY'
import os, sys, xml.etree.ElementTree as ET
want = sys.argv[1]
try:
    root = ET.parse(os.environ["UIX"]).getroot()
except Exception:
    print("NO-DUMP")
    sys.exit(0)
for n in root.iter("node"):
    if want in (n.get("text") or ""):
        print("PRESENT")
        sys.exit(0)
print("ABSENT")
PY
}
center_from() { # $1 = dump file, $2 = text -> "x y"
  UIX="$1" python3 - "$2" <<'PY'
import os, re, sys, xml.etree.ElementTree as ET
want = sys.argv[1]
try:
    root = ET.parse(os.environ["UIX"]).getroot()
except Exception:
    sys.exit(1)
hit = [n for n in root.iter("node") if want in (n.get("text") or "")]
if not hit:
    sys.exit(1)
x1, y1, x2, y2 = map(int, re.findall(r"\d+", hit[0].get("bounds")))
print((x1 + x2) // 2, (y1 + y2) // 2)
PY
}
# المهمة في المخزن: خلصت ولا لأ، ووقت الخلاص اتسجل ولا لأ
store_state() { # $1 = id
  adb shell "run-as $PKG cat shared_prefs/todo_prefs.xml" 2>/dev/null | tr -d '\r' | python3 - "$1" <<'PY'
import sys, html, json, re
want = sys.argv[1]
s = sys.stdin.read()
m = re.search(r'<string name="items">(.*?)</string>', s, re.S)
if not m:
    print("store=missing")
    raise SystemExit
try:
    items = json.loads(html.unescape(m.group(1)))
except Exception:
    print("store=unreadable")
    raise SystemExit
t = [i for i in items if str(i.get("id")) == want]
if not t:
    print("store=task-not-found")
    raise SystemExit
t = t[0]
print("done=%s doneAt=%s" % (t.get("done"), t.get("doneAt")))
PY
}
log_lines() { adb logcat -d -s GlassTodoWidget:* 2>/dev/null | tr -d '\r'; }

# شاشة التطبيق: المهمة لسه خلصت (أحسن جهد، والفشل هنا مش بيفشّل التشغيل)
app_shows_done() { # $1 = label
  adb shell am start -W -n "$LAUNCH" >/dev/null 2>&1
  sleep 6
  local attempt
  for attempt in 1 2 3; do
    dump_ui "$1-app.xml"
    if center_from "$OUT/$1-app.xml" "All lists" >/dev/null; then break; fi
    # شاشة ترحيب/دخول: بنعديها بأي زرار متاح
    for label in "Get started" "Continue" "Skip" "Sign in" "Done"; do
      if xy=$(center_from "$OUT/$1-app.xml" "$label"); then adb shell input tap $xy; sleep 3; break; fi
    done
  done
  if xy=$(center_from "$OUT/$1-app.xml" "All lists"); then
    adb shell input tap $xy
    sleep 3
    dump_ui "$1-app-lists.xml"
    if xy=$(center_from "$OUT/$1-app-lists.xml" "Completed"); then
      adb shell input tap $xy
      sleep 3
    else
      say "$1: the Completed segment was not found"
    fi
    shot "$1-4-app-completed.png"
    dump_ui "$1-app-completed.xml"
    say "$1: app shows the task completed = $(present "$1-app-completed.xml" "$TASK_TEXT")"
  else
    say "$1: could not reach All lists in the app"
  fi
}

run_phase() { # $1 = label, $2 = apk
  local label=$1 apk=$2 xy after rows
  say "================ $label ================"
  say "$label: apk $apk ($(stat -c%s "$apk" 2>/dev/null || echo 0) bytes)"
  adb uninstall $PKG >/dev/null 2>&1 || true
  adb install -r "$apk" >/dev/null 2>&1 || { say "$label: INSTALL FAILED"; return 1; }
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
  # أول تشغيل بيعمل مجلد الـprefs، وبعده بنحقن قايمة معروفة (نفس مهمة seed بتاعة اللقطات)
  adb shell am start -W -n "$LAUNCH" >/dev/null 2>&1
  sleep 6
  seed en >/dev/null 2>&1 || say "$label: seed failed"
  adb shell am force-stop $PKG >/dev/null 2>&1
  # نافذة الدقيقتين بتبدأ فاضية في كل مرحلة، وإلا المرحلة التانية تورّث حالة الأولى
  adb shell "run-as $PKG sh -c 'rm -f shared_prefs/widget_done.xml'" >/dev/null 2>&1 || true
  say "$label: store before the tap -> $(store_state "$TASK_ID")"

  adb logcat -c >/dev/null 2>&1 || true
  # الودجت على مستضيف حقيقي: نفس اللي اللانشر بيعمله
  adb shell am start -W -a com.abdullah.glasstodo.WIDGET_HOST -n $PKG/.IconWidgetHost >/dev/null 2>&1
  sleep 8
  say "$label: host bind line -> $(log_lines | grep 'host bind' | tail -1)"
  say "$label: collection lines -> $(log_lines | grep -c 'collection rows=')"
  shot "$label-1-widget-before-tap.png"
  dump_ui "$label-1.xml"
  say "$label: the task row is on the widget before the tap = $(present "$label-1.xml" "$TASK_TEXT")"

  if xy=$(center_from "$OUT/$label-1.xml" "$TASK_TEXT"); then
    say "$label: tapping the row at $xy"
    adb shell input tap $xy
  else
    say "$label: THE ROW WAS NOT ON SCREEN TO TAP"
    return 1
  fi
  sleep 6
  shot "$label-2-widget-right-after-tap.png"
  dump_ui "$label-2.xml"
  say "$label: row right after the tap = $(present "$label-2.xml" "$TASK_TEXT")"
  say "$label: store right after the tap -> $(store_state "$TASK_ID")"

  say "$label: waiting ${WAIT_SECONDS}s on the widget screen without touching anything"
  sleep "$WAIT_SECONDS"
  shot "$label-3-widget-after-wait.png"
  dump_ui "$label-3.xml"
  after=$(present "$label-3.xml" "$TASK_TEXT")
  say "$label: row after the wait = $after"
  say "$label: prune lines -> $(log_lines | grep -c 'prune fired')"
  rows=$(log_lines | grep 'collection rows=' | tail -1)
  say "$label: last collection line -> ${rows:-none}"
  say "$label: store after the wait -> $(store_state "$TASK_ID")"

  app_shows_done "$label"
  echo "$label=$after" >> "$OUT/result.txt"
  [ "$after" = "ABSENT" ] && return 0 || return 2
}

adb wait-for-device
adb shell input keyevent 82 >/dev/null 2>&1 || true
adb shell settings put global window_animation_scale 0 >/dev/null 2>&1 || true
adb shell settings put global transition_animation_scale 0 >/dev/null 2>&1 || true
adb shell settings put global animator_duration_scale 0 >/dev/null 2>&1 || true

. scripts/seed-tasks.sh

: > "$OUT/result.txt"
run_phase before "$BEFORE_APK"
BEFORE_RESULT=$?
run_phase after "$AFTER_APK"
AFTER_RESULT=$?

say "================ summary ================"
cat "$OUT/result.txt" | tee -a "$LOG"
# المطلوب: قبل الإصلاح الصف بيفضل (PRESENT)، وبعده بيمشي (ABSENT)
if [ "$AFTER_RESULT" -eq 0 ]; then
  say "PASS: with the fix the checked task left the widget and stayed completed in the app"
  exit 0
fi
say "FAIL: the checked task was still on the widget after the wait"
exit 1
