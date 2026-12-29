#!/usr/bin/env bash
# إثبات على الإموليتور: مهمة بتتعلم خلصت من الودجت — قبل الإصلاح بتفضل فيه للأبد، وبعده
# بتمشي بعد دقيقتين وبتفضل خلصت في التطبيق.
#
# المرحلتين على نفس الجهاز: نسخة main اللي بتشحن النهاردة (before) ونسخة الإصلاح (after).
# الدوسة في المرحلتين هي نفس الفعل اللي صف الودجت بيبعته بالظبط
# (com.abdullah.glasstodo.TOGGLE مع id، لنفس الريسيفر)، بتتبعت بصلاحية التطبيق نفسه
# (run-as) لأن الريسيفر مش exported — يعني مش بنفتح باب جديد في التطبيق عشان الاختبار.
#
# الودجت نفسه بيتصوّر من شاشة المعاينة (WidgetPreviewActivity): نفس الـRemoteViews
# (TodoWidgetProvider.build) ونفس الصفوف (widgetRow) ونفس بيانات الودجت. لانشر الـCI
# مش بيسيب الودجت يتحط عليه (ده مسجّل في verify.txt بتاع اللقطات)، والمستضيف الحقيقي
# (AppWidgetHost) بيرفض ربط ودجت من نفس الباكدج.
set -u
PKG=com.abdullah.glasstodo
LAUNCH=$PKG/.IconGt
PREVIEW=$PKG/.IconWidgetPreview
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
present() { # $1 = dump file, $2 = text -> PRESENT | ABSENT | NO-DUMP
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
store_state() { # $1 = id -> done=… doneAt=…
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
widget_window() { adb shell "run-as $PKG cat shared_prefs/widget_done.xml" 2>/dev/null | tr -d '\r' | grep -c "$TASK_ID" || true; }
log_lines() { adb logcat -d -s GlassTodoWidget:* 2>/dev/null | tr -d '\r'; }

# الدوسة على الصف: نفس الفعل ونفس الـid اللي صف الودجت بيبعتهم، من صلاحية التطبيق
tap_row_from_widget() {
  adb shell "run-as $PKG am broadcast -a com.abdullah.glasstodo.TOGGLE -n $PKG/.TaskActionReceiver --es id $TASK_ID" 2>&1 | tail -2 | sed 's/^/    /'
}

# شاشة التطبيق: المهمة لسه خلصت (أحسن جهد؛ الفشل هنا مش بيفشّل التشغيل)
app_shows_done() { # $1 = label
  adb shell am force-stop $PKG >/dev/null 2>&1
  adb shell am start -W -n "$LAUNCH" >/dev/null 2>&1
  sleep 7
  dump_ui "$1-app.xml"
  if xy=$(UIX="$OUT/$1-app.xml" python3 - <<'PYPICK'
import os, re, xml.etree.ElementTree as ET
root = ET.parse(os.environ["UIX"]).getroot()
for n in root.iter("node"):
    if "All lists" in (n.get("text") or "") or "كل القوايم" in (n.get("text") or ""):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PYPICK
  ); then
    adb shell input tap $xy
    sleep 4
    dump_ui "$1-app-lists.xml"
    if xy2=$(UIX="$OUT/$1-app-lists.xml" python3 - <<'PYPICK'
import os, re, xml.etree.ElementTree as ET
root = ET.parse(os.environ["UIX"]).getroot()
for n in root.iter("node"):
    if "Completed" in (n.get("text") or "") or "خلصت" in (n.get("text") or ""):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
        print((x1 + x2) // 2, (y1 + y2) // 2)
        break
PYPICK
    ); then
      adb shell input tap $xy2
      sleep 4
    else
      say "$1: the Completed segment was not found"
    fi
    shot "$1-4-app-completed.png"
    dump_ui "$1-app-completed.xml"
    say "$1: the app shows the task completed = $(present "$1-app-completed.xml" "$TASK_TEXT")"
  else
    say "$1: could not reach All lists in the app"
  fi
}

preview() { # فتح شاشة معاينة الودجت من جديد، عشان تعيد قراءة القايمة زي ما اللانشر بيعمل
  adb shell am force-stop $PKG >/dev/null 2>&1
  adb shell am start -W -a com.abdullah.glasstodo.WIDGET_PREVIEW -n $PREVIEW >/dev/null 2>&1
  sleep 7
}

run_phase() { # $1 = label, $2 = apk
  local label=$1 apk=$2 after window
  say "================ $label ================"
  say "$label: apk $apk ($(stat -c%s "$apk" 2>/dev/null || echo 0) bytes)"
  adb uninstall $PKG >/dev/null 2>&1 || true
  adb install -r "$apk" >/dev/null 2>&1 || { say "$label: INSTALL FAILED"; return 1; }
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
  # إذن المنبّهات الدقيق: التطبيق بيطلبه من المستخدم في الإعدادات، والإموليتور مش بيتصفحه،
  # فبنمنحه من الشل عشان المنبّه اللي بيشيل الصف بعد دقيقتين يبقى مضبوط زي عند اللي منحه
  adb shell cmd appops set $PKG SCHEDULE_EXACT_ALARM allow >/dev/null 2>&1 || true
  # أول تشغيل بيعمل مجلد الـprefs، وبعده بنقفل التطبيق قبل الحقن عشان ما يكتبش فوقه
  adb shell am start -W -n "$LAUNCH" >/dev/null 2>&1
  sleep 7
  adb shell am force-stop $PKG >/dev/null 2>&1
  sleep 2
  seed en >/dev/null 2>&1 || say "$label: seed failed"
  # شاشة الترحيب: بنقول إنها اتشافتها عشان لقطة التطبيق تطلع على الشاشة الرئيسية
  cat > /tmp/onboarding_prefs.xml <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <int name="step" value="5" />
    <boolean name="welcome_seen" value="true" />
    <boolean name="notif_asked" value="true" />
</map>
XML
  adb push /tmp/onboarding_prefs.xml /data/local/tmp/onboarding_prefs.xml >/dev/null 2>&1
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/onboarding_prefs.xml shared_prefs/onboarding.xml'" >/dev/null 2>&1 \
    || say "$label: seeding the onboarding step failed"
  # نافذة الدقيقتين بتبدأ فاضية في كل مرحلة، وإلا المرحلة التانية تورّث حالة الأولى
  adb shell "run-as $PKG sh -c 'rm -f shared_prefs/widget_done.xml'" >/dev/null 2>&1 || true
  say "$label: store before the tap -> $(store_state "$TASK_ID")"

  adb logcat -c >/dev/null 2>&1 || true
  preview
  shot "$label-1-widget-before-tap.png"
  dump_ui "$label-1.xml"
  say "$label: the task row is on the widget before the tap = $(present "$label-1.xml" "$TASK_TEXT")"

  say "$label: tapping the row the way the widget row does"
  tap_row_from_widget
  sleep 6
  preview
  shot "$label-2-widget-right-after-tap.png"
  dump_ui "$label-2.xml"
  say "$label: row right after the tap = $(present "$label-2.xml" "$TASK_TEXT")"
  say "$label: store right after the tap -> $(store_state "$TASK_ID")"
  say "$label: in the two-minute window = $(widget_window)"

  say "$label: waiting ${WAIT_SECONDS}s"
  sleep "$WAIT_SECONDS"
  preview
  shot "$label-3-widget-after-wait.png"
  dump_ui "$label-3.xml"
  after=$(present "$label-3.xml" "$TASK_TEXT")
  say "$label: row after the wait = $after"
  say "$label: prune lines -> $(log_lines | grep -c 'prune fired')"
  say "$label: last collection line -> $(log_lines | grep 'collection rows=' | tail -1)"
  say "$label: in the two-minute window after the wait = $(widget_window)"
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
# الشاشة تفضل صاحية: الدقيقتين بنستناهم، والشاشة مقفولة = doze
adb shell svc power stayon true >/dev/null 2>&1 || true
adb shell settings put system screen_off_timeout 1800000 >/dev/null 2>&1 || true

. scripts/seed-tasks.sh

# سيرفر مزامنة وهمي زي اللي اللقطات بتستخدمه، عشان التطبيق ما يقعدش في مسار الخطأ
STUB_PORT=${STUB_PORT:-8765}
export STUB_PORT
python3 scripts/stub-sync.py >"$OUT/stub.log" 2>&1 &
STUB_PID=$!
sleep 1
kill -0 "$STUB_PID" 2>/dev/null && say "stub sync server up on $STUB_PORT" || say "WARN: stub sync server did not start"
trap 'kill "$STUB_PID" >/dev/null 2>&1 || true' EXIT

: > "$OUT/result.txt"
run_phase before "$BEFORE_APK"
BEFORE_RESULT=$?
run_phase after "$AFTER_APK"
AFTER_RESULT=$?

say "================ summary ================"
cat "$OUT/result.txt" | tee -a "$LOG"
if [ "$BEFORE_RESULT" -ne 0 ] && [ "$AFTER_RESULT" -eq 0 ]; then
  say "PASS: on the shipped build the checked task stayed on the widget; with the fix it left and stayed completed in the app"
  exit 0
fi
say "CHECK: before=$BEFORE_RESULT after=$AFTER_RESULT (want before!=0, after=0)"
exit 1
