#!/usr/bin/env bash
# إثبات على الإموليتور: المهمة اللي خلصت بتفضل على الودجت للأبد قبل الإصلاح، وبعده بتمشي.
#
# المرحلتين على نفس الجهاز، بنفس القايمة (مهمة خلصت الأولى + تلات مفتوحة):
#   before = نسخة main اللي بتشحن النهاردة     after = نسخة الإصلاح
#
# الودجت بيتصوّر من شاشة معاينة الودجت جوه التطبيق: نفس الـRemoteViews
# (TodoWidgetProvider.build) ونفس الصفوف (widgetRow) ونفس بيانات الودجت. لانشر الـCI
# مش بيسيب الودجت يتحط عليه، والمستضيف (AppWidgetHost) بيرفض ربط ودجت من نفس الباكدج.
#
# في مرحلة after بس فيه دوسة حقيقية على صف الودجت في شاشة المعاينة، واللي بتبعته هو نفس
# الفعل اللي الصف بيبعته في اللانشر (ACTION_TOGGLE مع الـid) لنفس الريسيفر.
set -u
PKG=com.abdullah.glasstodo
LAUNCH=$PKG/.IconGt
PREVIEW=$PKG/.IconWidgetPreview
OUT=${OUT:-widget-proof}
BEFORE_APK=${BEFORE_APK:-/tmp/before.apk}
AFTER_APK=${AFTER_APK:-/tmp/after.apk}
DONE_TEXT=${DONE_TEXT:-"Buy milk and bread"}   # مهمة بتدخل الودجت وهي خلصت
OPEN_TEXT=${OPEN_TEXT:-"Call mom"}             # مهمة مفتوحة، وفي after بنعلّمها من الودجت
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
dump_ui() { # $1 = file name، بيعيد المحاولة: uiautomator بيفشل لو الشاشة مش ساكنة
  adb shell rm -f /sdcard/ui.xml >/dev/null 2>&1
  local i
  for i in 1 2 3; do
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    adb pull /sdcard/ui.xml "$OUT/$1" >/dev/null 2>&1
    [ -s "$OUT/$1" ] && break
    sleep 2
  done
  say "dump $1: $(wc -c < "$OUT/$1" 2>/dev/null || echo 0) bytes"
}
present() { # $1 = dump, $2 = نص -> PRESENT | ABSENT | NO-DUMP
  UIX="$OUT/$1" python3 - "$2" <<'PY'
import os, sys, xml.etree.ElementTree as ET
want = sys.argv[1]
try:
    root = ET.parse(os.environ["UIX"]).getroot()
except Exception:
    print("NO-DUMP"); sys.exit(0)
for n in root.iter("node"):
    if want in (n.get("text") or ""):
        print("PRESENT"); sys.exit(0)
print("ABSENT")
PY
}
center_of() { # $1 = dump, $2 = نص -> "x y"
  UIX="$OUT/$1" python3 - "$2" <<'PY'
import os, re, sys, xml.etree.ElementTree as ET
want = sys.argv[1]
try:
    root = ET.parse(os.environ["UIX"]).getroot()
except Exception:
    sys.exit(1)
for n in root.iter("node"):
    if want in (n.get("text") or ""):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
        print((x1 + x2) // 2, (y1 + y2) // 2); sys.exit(0)
sys.exit(1)
PY
}
store_state() { # $1 = id -> done=… doneAt=…
  adb shell "run-as $PKG cat shared_prefs/todo_prefs.xml" 2>/dev/null | tr -d '\r' > "$OUT/store.xml"
  python3 - "$1" "$OUT/store.xml" <<'PY'
import sys, html, json, re
want, path = sys.argv[1], sys.argv[2]
try:
    s = open(path, encoding="utf-8", errors="replace").read()
except Exception:
    print("store=unreadable"); raise SystemExit
if not s.strip():
    print("store=missing"); raise SystemExit
m = re.search(r'<string name="items">(.*?)</string>', s, re.S)
if not m:
    print("store=no-items-key"); raise SystemExit
try:
    items = json.loads(html.unescape(m.group(1)))
except Exception:
    print("store=unreadable"); raise SystemExit
t = [i for i in items if str(i.get("id")) == want]
if not t:
    print("store=task-not-found"); raise SystemExit
t = t[0]
print("done=%s doneAt=%s" % (t.get("done"), t.get("doneAt")))
PY
}
widget_window() { adb shell "run-as $PKG cat shared_prefs/widget_done.xml" 2>/dev/null | tr -d '\r' | grep -c "$1" || true; }
log_lines() { adb logcat -d -s GlassTodoWidget:* 2>/dev/null | tr -d '\r'; }

# قايمة الودجت: مهمة خلصت الأول، وبعدها تلات مفتوحة
seed_widget_list() {
  local today now
  today=$(adb shell date +%F | tr -d '\r')
  now=$(($(date +%s) * 1000))
  python3 - "$today" "$now" > /tmp/todo_prefs.xml <<'PY'
import sys, json, html
today, now = sys.argv[1], int(sys.argv[2])
def t(i, text, done, at):
    return dict(id=i, text=text, done=done, updatedAt=at, deleted=False, createdAt=at,
                dueDate=today, tag="", emoji="", time=None, durationMin=None, allDay=False,
                endDate=None, repeat=None, priority=0, doneOn="",
                doneAt=(at if done else 0), postponed=0)
items = [
    t("w1", "Buy milk and bread", True, now - 30_000),
    t("w2", "Call mom", False, now - 20_000),
    t("w3", "Book a dentist appointment", False, now - 10_000),
    t("w4", "Gym at seven", False, now - 5_000),
]
xml = ("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
       '    <string name="items">%s</string>\n</map>\n'
       % html.escape(json.dumps(items, ensure_ascii=False), quote=True))
print(xml)
PY
  adb push /tmp/todo_prefs.xml /data/local/tmp/todo_prefs.xml >/dev/null 2>&1
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/todo_prefs.xml shared_prefs/todo_prefs.xml'" >/dev/null 2>&1 \
    || say "WARN: seeding the widget list failed"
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
    || say "WARN: seeding the onboarding step failed"
  cat > /tmp/sync_prefs.xml <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="url">http://10.0.2.2:8765</string>
    <string name="token">stub-token</string>
    <string name="user">demo.noor</string>
</map>
XML
  adb push /tmp/sync_prefs.xml /data/local/tmp/sync_prefs.xml >/dev/null 2>&1
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/sync_prefs.xml shared_prefs/sync_prefs.xml'" >/dev/null 2>&1 \
    || say "WARN: seeding the sync config failed"
}

preview() { # إعادة فتح شاشة المعاينة، عشان تعيد قراءة القايمة زي ما اللانشر بيعمل
  adb shell am force-stop $PKG >/dev/null 2>&1
  adb shell am start -W -a com.abdullah.glasstodo.WIDGET_PREVIEW -n $PREVIEW >/dev/null 2>&1
  sleep 7
}

app_shows_done() { # $1 = label, $2 = نص المهمة
  adb shell am force-stop $PKG >/dev/null 2>&1
  adb shell am start -W -n "$LAUNCH" >/dev/null 2>&1
  sleep 7
  dump_ui "$1-app.xml"
  if xy=$(center_of "$1-app.xml" "All lists"); then
    adb shell input tap $xy
    sleep 4
    dump_ui "$1-app-lists.xml"
    if xy2=$(center_of "$1-app-lists.xml" "Completed"); then
      adb shell input tap $xy2
      sleep 4
    else
      say "$1: the Completed segment was not found"
    fi
    shot "$1-4-app-completed.png"
    dump_ui "$1-app-completed.xml"
    say "$1: the app shows \"$2\" completed = $(present "$1-app-completed.xml" "$2")"
  else
    say "$1: could not reach All lists in the app"
  fi
}

run_phase() { # $1 = label, $2 = apk, $3 = tap (yes|no)
  local label=$1 apk=$2 tap=$3 after done_after open_after
  say "================ $label ================"
  say "$label: apk $apk ($(stat -c%s "$apk" 2>/dev/null || echo 0) bytes)"
  adb uninstall $PKG >/dev/null 2>&1 || true
  adb install -r "$apk" >/dev/null 2>&1 || { say "$label: INSTALL FAILED"; return 1; }
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
  # إذن المنبّهات الدقيق: التطبيق بيطلبه من المستخدم، والإموليتور مش بيتصفحه، فبنمنحه
  adb shell cmd appops set $PKG SCHEDULE_EXACT_ALARM allow >/dev/null 2>&1 || true
  # أول تشغيل بيعمل مجلد الـprefs، وبعده بنقفل التطبيق قبل الحقن عشان ما يكتبش فوقه
  adb shell am start -W -n "$LAUNCH" >/dev/null 2>&1
  sleep 7
  adb shell am force-stop $PKG >/dev/null 2>&1
  sleep 2
  seed_widget_list
  adb shell "run-as $PKG sh -c 'rm -f shared_prefs/widget_done.xml'" >/dev/null 2>&1 || true
  say "$label: store before -> $(store_state w1) / $(store_state w2)"

  adb logcat -c >/dev/null 2>&1 || true
  preview
  shot "$label-1-widget-before.png"
  dump_ui "$label-1.xml"
  say "$label: the finished task is on the widget before anything = $(present "$label-1.xml" "$DONE_TEXT")"
  say "$label: the open task is on the widget = $(present "$label-1.xml" "$OPEN_TEXT")"

  if [ "$tap" = "yes" ]; then
    if xy=$(center_of "$label-1.xml" "$OPEN_TEXT"); then
      say "$label: tapping the widget row \"$OPEN_TEXT\" at $xy"
      adb shell input tap $xy
      sleep 6
      preview
      shot "$label-2-widget-right-after-tap.png"
      dump_ui "$label-2.xml"
      say "$label: the tapped row right after the tap = $(present "$label-2.xml" "$OPEN_TEXT")"
      say "$label: store right after the tap -> $(store_state w2)"
      say "$label: in the two-minute window = $(widget_window w2)"
    else
      say "$label: the row to tap was not on screen"
    fi
  else
    say "$label: no tap in this phase (the finished task is already on the widget)"
    shot "$label-2-widget-right-after-tap.png"
  fi

  say "$label: waiting ${WAIT_SECONDS}s"
  sleep "$WAIT_SECONDS"
  preview
  shot "$label-3-widget-after-wait.png"
  dump_ui "$label-3.xml"
  done_after=$(present "$label-3.xml" "$DONE_TEXT")
  open_after=$(present "$label-3.xml" "$OPEN_TEXT")
  say "$label: finished task after the wait = $done_after"
  say "$label: tapped task after the wait = $open_after"
  say "$label: prune lines -> $(log_lines | grep -c 'prune fired')"
  say "$label: last collection line -> $(log_lines | grep 'collection rows=' | tail -1)"
  say "$label: store after the wait -> $(store_state w1) / $(store_state w2)"
  say "$label: FATAL exceptions -> $(adb logcat -d 2>/dev/null | grep -c 'FATAL EXCEPTION')"

  app_shows_done "$label" "$OPEN_TEXT"
  echo "$label finished-row=$done_after tapped-row=$open_after" >> "$OUT/result.txt"
  # المطلوب: في after المهمة اللي خلصت مش على الودجت خالص
  if [ "$label" = "after" ]; then
    [ "$done_after" = "ABSENT" ] && return 0 || return 2
  fi
  [ "$done_after" = "PRESENT" ] && return 0 || return 2
}

adb wait-for-device
adb shell input keyevent 82 >/dev/null 2>&1 || true
adb shell settings put global window_animation_scale 0 >/dev/null 2>&1 || true
adb shell settings put global transition_animation_scale 0 >/dev/null 2>&1 || true
adb shell settings put global animator_duration_scale 0 >/dev/null 2>&1 || true
# الشاشة تفضل صاحية: الدقيقتين بنستناهم، والشاشة مقفولة = doze
adb shell svc power stayon true >/dev/null 2>&1 || true
adb shell settings put system screen_off_timeout 1800000 >/dev/null 2>&1 || true

# سيرفر مزامنة وهمي زي اللي اللقطات بتستخدمه، عشان التطبيق ما يقعدش في مسار الخطأ
python3 scripts/stub-sync.py >"$OUT/stub.log" 2>&1 &
STUB_PID=$!
sleep 1
kill -0 "$STUB_PID" 2>/dev/null && say "stub sync server up" || say "WARN: stub sync server did not start"
trap 'kill "$STUB_PID" >/dev/null 2>&1 || true' EXIT

: > "$OUT/result.txt"
run_phase before "$BEFORE_APK" no
BEFORE_RESULT=$?
run_phase after "$AFTER_APK" yes
AFTER_RESULT=$?

say "================ summary ================"
cat "$OUT/result.txt" | tee -a "$LOG"
if [ "$BEFORE_RESULT" -eq 0 ] && [ "$AFTER_RESULT" -eq 0 ]; then
  say "PASS: the shipped build keeps a finished task on the widget; the fixed build does not"
  exit 0
fi
say "CHECK: before=$BEFORE_RESULT after=$AFTER_RESULT (want 0 and 0)"
exit 1
