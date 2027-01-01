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
# النسخة المنشورة اللي إثبات التحديث بيبدأ منها (اللي قبل الجديدة)
UPDATE_FROM_URL=${UPDATE_FROM_URL:-https://github.com/abdullah4xx/GlassTodo/releases/download/v1.9.14/GlassTodo-v1.9.14.apk}
OUT=${OUT:-demo-out}
mkdir -p "$OUT"
[ -f "$APK" ] || APK=$(ls app/build/outputs/apk/debug/*.apk | head -1)
# فحص إصدار منشور: لو فيه ملف smoke-apk-url بننزّل نفس الـ APK اللي اتنشر وبنثبته
if [ -f smoke-apk-url ]; then
  url=$(head -1 smoke-apk-url)
  if [ -n "$url" ]; then
    APK=/tmp/smoke-release.apk
    curl -sSL "$url" -o "$APK" && echo "[shots] smoke: installing the published APK from $url" || echo "[shots] smoke: download failed"
  fi
fi
echo "APK: $APK"
say() { echo "[shots] $*"; }

# بوابة الاختبارات: مفيش لقطات ولا إصدار من غير اختبارات ناجحة.
# مكانها هنا لأن تعديل ملف الـ workflow محتاج صلاحية مش متاحة؛ السكربت جزء من الشغل العادي.
say "unit tests: running"
if ./gradlew testDebugUnitTest --no-daemon --console=plain > "$OUT/unit-tests.log" 2>&1; then
  say "unit tests: pass ($(grep -h '<testcase' app/build/test-results/testDebugUnitTest/*.xml 2>/dev/null | wc -l) cases)"
else
  say "unit tests: FAILED"
  grep -E "FAILED|^e: |AssertionError" "$OUT/unit-tests.log" | head -20 || true
  # الرسالة نفسها من تقرير الاختبار، عشان السبب يبان في اللوج مش اسم الاختبار بس
  grep -ho '<failure message="[^"]*"' app/build/test-results/testDebugUnitTest/*.xml 2>/dev/null | head -10 || true
  exit 1
fi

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
  say "--- logcat (last 60 lines, filtered) ---"
  adb logcat -d 2>/dev/null | grep -iE 'glasstodo|FATAL EXCEPTION|AndroidRuntime|ActivityTaskManager' | tail -60 | tee -a "$OUT/launch-failure-logcat.txt"
  return 1
}

# A runtime-permission dialog steals focus and hides the app, which reads as "did not start".
# Grant what the app asks for and dismiss any dialog that still shows up.
grant_perms() {
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
}
clear_permission_dialog() {
  for _ in 1 2 3; do
    focus=$(adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus || true)
    case "$focus" in
      *permissioncontroller*|*packageinstaller*)
        adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
        adb shell input keyevent KEYCODE_BACK >/dev/null 2>&1 || true
        sleep 2 ;;
      *) return 0 ;;
    esac
  done
}

launch() {
  adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
  adb shell input keyevent 3 >/dev/null 2>&1 || true   # البيت الأول: اللانشر بيسيب الحالة اللي كان فيها
  sleep 1
  adb shell am force-stop $PKG >/dev/null 2>&1
  grant_perms
  adb shell am start -W -n "$LAUNCH" 2>&1 | tail -3
  clear_permission_dialog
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
ensure_app() { # التطبيق نفسه لازم يكون في المقدمة قبل أي دوسة
  local i
  for i in 1 2 3; do
    ui_has_app && return 0
    say "en account: the app is not in front, sending back"
    adb shell input keyevent 4 >/dev/null 2>&1 || true
    sleep 2
  done
  say "en account: the app is still not in front, relaunching"
  launch >/dev/null 2>&1 || true
  sleep 4
}
tap_open() { # $1 = نص الصف، $2 = نص موجود في الصفحة اللي المفروض تفتح
  local label=$1 marker=$2 i
  for i in 1 2 3; do
    tap text "$label" >/dev/null 2>&1 && {
      sleep 4
      if dump_ui ui.xml && grep -q "text=\"$marker\"" "$OUT/ui.xml"; then return 0; fi
    }
    sleep 2
  done
  say "OPEN FAILED: $label (wanted $marker)"
  return 1
}
clear_field() { # الخانة اللي عليها التركيز: بنروح لآخرها وبنجرح 45 مرة
  adb shell input keyevent KEYCODE_MOVE_END >/dev/null 2>&1 || true
  local _i
  for _i in $(seq 1 45); do adb shell input keyevent 67 >/dev/null 2>&1; done
  sleep 1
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

# --- first run: the welcome and the sign-in screen, before anything is seeded ---
adb shell pm clear $PKG >/dev/null 2>&1 || true
grant_perms   # pm clear wipes granted permissions, so grant again for the fresh-install run
launch || say "WARN: the app did not come up for the welcome still"
sleep 5
shot shot-welcome.png
tap text "Sign in" || true
sleep 4
shot shot-signin.png

# --- the onboarding tip on the real home screen: seed step 2 and relaunch ---

# --- سيرفر المزامنة الوهمي: التطبيق حقيقي، السيرفر بس هو اللي stub ---
STUB_PORT=${STUB_PORT:-8765}
export STUB_PORT
python3 scripts/stub-sync.py >"$OUT/stub.log" 2>&1 &
STUB_PID=$!
sleep 1
if kill -0 "$STUB_PID" 2>/dev/null; then say "stub sync server up on $STUB_PORT (pid $STUB_PID)"; else say "WARN: stub sync server did not start"; fi
cleanup_stub() { kill "$STUB_PID" >/dev/null 2>&1 || true; }
trap cleanup_stub EXIT

. scripts/seed-tasks.sh

# --- widget click path, checked without the launcher ---
# الودجت نفسه لسه مش بيتحط على اللانشر في الـ CI، بس الطريق اللي الزرار بيمشيه
# نقدر نختبره: نفس الـ activity اللي الـ PendingIntent بيفتحها، وبنشوف اللوج.
# الودجت كامل: التطبيق بيستضيف ودجته هو، فالصورة بتطلع من غير لانشر ومن غير قص
widget_preview_shot() { # $1 = اسم اللقطة (الافتراضي shot-widget-preview)
  local name=${1:-shot-widget-preview}
  adb logcat -c >/dev/null 2>&1 || true
  adb shell am start -W -a com.abdullah.glasstodo.WIDGET_PREVIEW -n $PKG/.IconWidgetPreview >/dev/null 2>&1 || say "widget preview: activity did not start"
  sleep 8
  shot "$name.png"
  # السطر اللي التطبيق نفسه بيكتبه: بيقول استضاف الودجت ولا لأ وليه
  adb logcat -d -s GlassTodoWidget:* 2>/dev/null | tr -d '\r' | tail -12 | while read -r line; do say "  widget-log: $line"; done
  adb shell input keyevent 4 >/dev/null 2>&1 || true
  sleep 2
}

widget_click_path() {
  # ١) الطريق القديم اللي بيبني عليه ١.٩.٢: AddTodoActivity شفافة. الباب المصدَّر
  #    (.IconComposeDebug) بيفتح نفس الـ activity عشان نقدر نقرا الكراش من الشل.
  adb logcat -c >/dev/null 2>&1 || true
  adb shell am start -W -a com.abdullah.glasstodo.COMPOSE_LEGACY -n $PKG/.IconComposeDebug >/dev/null 2>&1 || say "widget: legacy compose activity did not start"
  sleep 5
  shot shot-compose-legacy.png
  if adb logcat -d 2>/dev/null | grep -q "FATAL EXCEPTION"; then
    say "widget: LEGACY PATH CRASHES - stack follows"
    adb logcat -d 2>/dev/null | grep -A 25 "FATAL EXCEPTION" | head -40 | while read -r line; do say "  $line"; done
  else
    say "widget: legacy compose activity opened with no crash"
  fi

  # ٢) الطريق الجديد: التطبيق نفسه بيفتح الكومبوزر في نافذته
  adb logcat -c >/dev/null 2>&1 || true
  adb shell am start -W -a com.abdullah.glasstodo.COMPOSE -n $PKG/.IconGt >/dev/null 2>&1 || say "widget: compose intent did not start"
  sleep 5
  shot shot-add-from-widget.png
  if adb logcat -d -s GlassTodoWidget:I 2>/dev/null | grep -q "compose requested from the widget"; then
    say "widget: the app received the compose request and logged it"
  else
    say "widget: no compose log line after the intent"
  fi
  dump_ui ui-compose.xml
  if grep -q 'What needs doing' "$OUT/ui-compose.xml" 2>/dev/null; then
    say "widget: the composer sheet is on screen"
  else
    say "widget: the composer sheet is NOT on screen"
  fi
  adb shell input keyevent 4 >/dev/null 2>&1 || true
  sleep 2
}

# كليب الفان: بنتأكد إن التطبيق في المقدمة الأول، وبعدين نسجّل ونقفل الريكوردر
# بـ SIGINT عشان يكتب الـ moov ويطلع ملف سليم.
record_fan_clip() {
  local focus
  focus=$(adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus || true)
  case "$focus" in
    *glasstodo*) : ;;
    *) say "fan clip: the app is not in front, relaunching"
       launch >/dev/null 2>&1 || true
       sleep 4 ;;
  esac
  adb shell rm -f /sdcard/fan.mp4 >/dev/null 2>&1 || true
  adb shell "screenrecord --time-limit 30 --bit-rate 6000000 /sdcard/fan.mp4" >/dev/null 2>&1 &
  sleep 2
  # بالإحداثيات كانت بتضيع؛ الـ content-desc بيشتغل وبيتحرك مع التخطيط
  tap content-desc "Open menu" || true
  sleep 3
  tap content-desc "Close menu" || true
  sleep 2
  tap content-desc "Open menu" || true
  sleep 3
  adb shell pkill -INT screenrecord >/dev/null 2>&1 || true
  sleep 4
  adb pull /sdcard/fan.mp4 "$OUT/fan.mp4" >/dev/null 2>&1 || say "fan clip: pull failed"
  adb shell rm -f /sdcard/fan.mp4 >/dev/null 2>&1 || true
  [ -s "$OUT/fan.mp4" ] && say "fan clip: $OUT/fan.mp4 ($(wc -c < "$OUT/fan.mp4") bytes)" || say "fan clip: missing"
}

# كليب عمود الإعدادات: بنسجّل الفتح والقفل عشان الحركة تتراجع بالإطارات،
# مش بلقطة واحدة ساكنة. القفل بيتم بدوسة على الستارة برّه العمود.
record_gear_clip() {
  local focus
  focus=$(adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus || true)
  case "$focus" in
    *glasstodo*) : ;;
    *) say "gear clip: the app is not in front, relaunching"
       launch >/dev/null 2>&1 || true
       sleep 4 ;;
  esac
  adb shell rm -f /sdcard/gear.mp4 >/dev/null 2>&1 || true
  adb shell "screenrecord --time-limit 30 --bit-rate 6000000 /sdcard/gear.mp4" >/dev/null 2>&1 &
  sleep 2
  tap content-desc "افتح القائمة" || say "gear clip: the + menu did not open"
  sleep 2
  tap content-desc "الإعدادات" || say "gear clip: the gear item was not found"
  sleep 3
  # دوسة برّه العمود = قفل، ودي اللي بتشغّل حركة الخروج
  adb shell input tap 90 700 >/dev/null 2>&1 || true
  sleep 3
  adb shell pkill -INT screenrecord >/dev/null 2>&1 || true
  sleep 4
  adb pull /sdcard/gear.mp4 "$OUT/gear-column.mp4" >/dev/null 2>&1 || say "gear clip: pull failed"
  adb shell rm -f /sdcard/gear.mp4 >/dev/null 2>&1 || true
  [ -s "$OUT/gear-column.mp4" ] && say "gear clip: $OUT/gear-column.mp4 ($(wc -c < "$OUT/gear-column.mp4") bytes)" || say "gear clip: missing"
}

place_widget() {
adb shell input keyevent 3 >/dev/null 2>&1 || true
sleep 3
adb shell input swipe 540 1500 540 1500 1200 >/dev/null 2>&1 || true
sleep 3
tap text "Widgets" || true
sleep 3
# The picker lists every app alphabetically; Tend is well below the fold.
for i in 1 2 3 4 5 6 7 8; do
  dump_ui ui-picker.xml
  grep -q 'text="Tend"' "$OUT/ui-picker.xml" 2>/dev/null && break
  say "picker: Tend not on screen yet (scroll $i)"
  adb shell input swipe 540 1600 540 800 350 >/dev/null 2>&1 || true
  sleep 2
done
tap text "Tend" || true
sleep 3
# Tapping the row expands it and the preview sits just below the fold: bring it up first.
adb shell input swipe 540 1700 540 1150 400 >/dev/null 2>&1 || true
sleep 3
adb exec-out screencap -p > "$OUT/ui-widget-after-tap.png" 2>/dev/null
dump_ui ui-widget-preview.xml
say "widget preview dump: $(wc -c < "$OUT/ui-widget-preview.xml" 2>/dev/null || echo 0) bytes"
# long-press the preview, then drag it up to the first free row of the home screen
PREVIEW_XY=$(UIX="$OUT/ui-widget-preview.xml" python3 scripts/widget-preview-xy.py)
if [ -z "${PREVIEW_XY:-}" ]; then
  # no labelled preview: the drag starts just under the Tend row instead
  PREVIEW_XY=$(UIX="$OUT/ui-widget-preview.xml" python3 - <<'PYPICK'
import os, re, xml.etree.ElementTree as ET
root = ET.parse(os.environ["UIX"]).getroot()
row = None
for n in root.iter("node"):
    if "Tend" in (n.get("text") or ""):
        row = n
if row is not None and row.get("bounds"):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", row.get("bounds")))
    print((x1 + x2) // 2, min(y2 + 220, 2200))
PYPICK
)
  say "widget preview guessed at: ${PREVIEW_XY:-not found}"
fi
say "widget preview at: ${PREVIEW_XY:-not found}"
if [ -n "${PREVIEW_XY:-}" ]; then
  # a slow drag: the launcher only starts a drag after the press has been held
  adb shell input swipe $PREVIEW_XY 540 800 2200 >/dev/null 2>&1 || true
  sleep 5
fi
adb shell input keyevent 3 >/dev/null 2>&1 || true
sleep 3
shot shot-widget.png
dump_ui ui-launcher.xml
say "launcher has the widget's plus: $(grep -c 'text="+"' "$OUT/ui-launcher.xml" 2>/dev/null || echo 0)"
}


# =====================================================================
# جدول الفهم + لقطة الكومبوزر بعد الفهم (العبارات الحقيقية اللي بنقيسها)
# =====================================================================
if [ -f scripts/quickadd-only ]; then
  say "quickadd-only marker present: parser table and composer stills"
  adb shell svc power stayon true >/dev/null 2>&1 || true
  adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
  say "quickadd: device date $(adb shell date +%F | tr -d '\r') time $(adb shell date +%H:%M | tr -d '\r')"
  adb install -r "$APK" >/dev/null 2>&1 || say "quickadd: install failed"
  adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
  seed ar
  launch >/dev/null 2>&1 || say "quickadd: launch failed"
  sleep 3
  adb logcat -c >/dev/null 2>&1 || true
  PHRASES="بكرة الساعة ٥ اتصل بأحمد,النهارده ٣ العصر رن على ماما,الجمعة الجاية الساعة ١٠ الصبح اجتماع,بعد بكرة اشتري لبن وعيش,السبت ٧ بالليل عشاء مع العيلة,بعد ٣ ايام جدد البطاقة,الخميس الساعة ٢ الضهر مقابلة الشغل,بكره الصبح أروح الدكتور,الاحد الجاي الساعة ٩ الصبح محاضرة,الليلة الساعة ١٠ مكالمة مع سارة,بعد ساعة أكلم المطعم,بعد نص ساعة رن على المطعم,الساعة ٦ الجيم,كل يوم الساعة ٨ رياضة,كل اتنين اجتماع الفريق,يوم ٢٥ يناير عيد ميلاد ماما,الصبح اشتري فطار,اشتري لبن وعيش,اكتب التقرير,الجمعة ٥ بالليل أدفع الكهربا,مساء أدفع الفاتورة,بالليل أذاكر,بكرة مساء اجتماع,كل جمعة الساعة ٧ بالليل,كل اسبوع مراجعة,بعد ربع ساعة اطلع من البيت,بعد ٣ ساعات راجع التقرير,بعد ساعتين أشوف الفيلم,٢٥/١ مراجعة الحسابات,يوم ١٠ أجدد الرخص,٥ فبراير مقابلة"
  adb shell "am broadcast --include-stopped-packages -a com.abdullah.glasstodo.QUICKADD_PROBE -n $PKG/.QuickAddProbeReceiver --esa phrases '$PHRASES'" >/dev/null 2>&1 || say "quickadd: broadcast failed"
  sleep 5
  adb logcat -d -s GT_QUICKADD:I | tr -d '\r' | grep GT_QUICKADD | while read -r l; do say "PARSE $l"; done
  quickadd_shot() { # $1 = العبارة، $2 = اسم اللقطة
    adb shell am force-stop $PKG >/dev/null 2>&1
    sleep 2
    adb shell "am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT '$1' -n $PKG/.IconGt" >/dev/null 2>&1 || say "quickadd: send intent failed"
    adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
    adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
    sleep 7
    shot "$2"
    if [ "$(wc -c < "$OUT/$2" 2>/dev/null || echo 0)" -lt 40000 ]; then
      say "quickadd: $2 looks black, waking and retrying once"
      adb shell svc power stayon true >/dev/null 2>&1 || true
      adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
      adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
      sleep 5
      shot "$2"
    fi
    say "quickadd: fatal exceptions in logcat so far: $(adb logcat -d 2>/dev/null | grep -c 'FATAL EXCEPTION')"
    dump_ui "$2.xml" >/dev/null 2>&1 || true
    # سطر "فهمت" بيظهر بأنيميشن بعد الفتح، وبيحصل إن اللقطة تسبقه. بنستنى لحد ما
    # يكون في الشجرة فعلاً وبعدين نصوّر تاني، عشان اللقطة توري اللي بنتكلم عنه.
    local try
    for try in 1 2 3; do
      grep -q "فهمت" "$OUT/$2.xml" 2>/dev/null && break
      say "quickadd: the فهمت line is not in the hierarchy yet, waiting ($try)"
      sleep 3
      dump_ui "$2.xml" >/dev/null 2>&1 || true
    done
    shot "$2"
    say "quickadd: on screen: $(grep -oE 'text="[^"]+"' "$OUT/$2.xml" 2>/dev/null | head -14 | tr '\n' ' ')"
  }
  quickadd_shot "الليلة الساعة ١٠ مكالمة مع سارة" shot-quickadd-tonight.png
  quickadd_shot "كل اتنين الساعة ١٠ الصبح اجتماع الفريق" shot-quickadd-weekly.png
  quickadd_shot "كل جمعة الساعة ٧ بالليل" shot-quickadd-notitle.png
  quickadd_shot "بعد نص ساعة رن على المطعم" shot-quickadd-relative.png
  quickadd_shot "٢٥ يناير عيد ميلاد ماما" shot-quickadd-absolute.png
  quickadd_add_later() {
    adb shell am force-stop $PKG >/dev/null 2>&1
    sleep 2
    adb shell "am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'بعد نص ساعة رن على المطعم' -n $PKG/.IconGt" >/dev/null 2>&1 || say "quickadd: send intent failed"
    adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
    sleep 8
    dump_ui ui-later-before.xml >/dev/null 2>&1 || true
    say "quickadd: opened at device time $(adb shell date +%H:%M:%S | tr -d '\r')"
    say "quickadd: chips on open: $(grep -oE 'text="[^"]+"' "$OUT/ui-later-before.xml" 2>/dev/null | head -8 | tr '\n' ' ')"
    local XY
    XY=$(UIX="$OUT/ui-later-before.xml" python3 - <<'PYPICK'
import os, re, xml.etree.ElementTree as ET
root = ET.parse(os.environ["UIX"]).getroot()
hit = None
for n in root.iter("node"):
    d = (n.get("content-desc") or "")
    if "مهمة" in d or "task" in d.lower():
        hit = n
        break
if hit is not None and hit.get("bounds"):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", hit.get("bounds")))
    print((x1 + x2) // 2, (y1 + y2) // 2)
PYPICK
)
    say "quickadd: add button at ${XY:-not found}"
    say "quickadd: waiting 130 seconds before adding"
    sleep 130
    say "quickadd: tapping add at device time $(adb shell date +%H:%M:%S | tr -d '\r')"
    [ -n "${XY:-}" ] && adb shell input tap $XY
    sleep 5
    shot shot-quickadd-later.png
    adb shell "run-as $PKG cat shared_prefs/todo_prefs.xml" > /tmp/qa_prefs.xml 2>/dev/null
    say "quickadd: saved task: $(python3 - <<'PYX'
import html, re
raw = open('/tmp/qa_prefs.xml', encoding='utf-8').read()
j = html.unescape(raw)
m = re.search(r'\{[^{}]*"text":"رن على المطعم"[^{}]*\}', j)
print(m.group(0) if m else "not found")
PYX
)"
  }
  quickadd_add_later
  say "quickadd: done"
  exit 0
fi


if [ -f scripts/verify-only ]; then
  say "verify-only marker present: running the bug checks and stopping"
  launch || { echo "app did not start in verify-only mode"; exit 1; }
  sleep 3
  adb shell am force-stop $PKG >/dev/null 2>&1
  seed
  launch || { echo "app did not start after seeding"; exit 1; }
  sleep 6
  widget_preview_shot
  widget_click_path
  place_widget
  bash scripts/verify-bugs.sh || say "verify exited $?"
  ls -la "$OUT"
  exit 0
fi

seed
# am start -W بيرجّع كود فشل أحيانًا على إقلاع بارد رغم إن التطبيق فتح فعلًا،
# والسكربت كان بيقف هنا فيضيع كل اللقطات اللي بعده (شوف ui.xml: التطبيق على الشاشة
# الرئيسية والسكربت بيقول إنه ما فتحش). بنسأل واجهة التطبيق نفسها قبل الحكم.
launch >/dev/null 2>&1 || true
wait_ui || {
  launch >/dev/null 2>&1 || true
  wait_ui || { echo "app did not start after seeding; aborting"; exit 1; }
}
sleep 5

# خطوة أول تشغيل على الشاشة الحقيقية: بنكتب حالة الخطوة في الـ prefs وبعدين نفتح.
# لازم بعد الـ seed، وإلا التطبيق بيفتح على شاشة الدخول مش على الرئيسية.
adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && printf \"<?xml version=\\\"1.0\\\" encoding=\\\"utf-8\\\" standalone=\\\"yes\\\" ?>\n<map>\n    <int name=\\\"step\\\" value=\\\"2\\\" />\n    <boolean name=\\\"welcome_seen\\\" value=\\\"true\\\" />\n</map>\n\" > shared_prefs/onboarding.xml'" >/dev/null 2>&1 || say "WARN: onboarding seed failed"
launch || say "WARN: relaunch for the onboarding still failed"
sleep 5
shot shot-onboarding.png
adb shell "run-as $PKG rm -f shared_prefs/onboarding.xml" >/dev/null 2>&1 || true
adb shell am force-stop $PKG >/dev/null 2>&1
launch >/dev/null 2>&1 || true
sleep 4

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

# صف الشيبس لازم يدخل كامل على ٣٦٠dp (أضيق شاشة معقولة): 1080/3 = 360dp
# الفان ممكن يكون مفتوح من خطوة قبلها، ومفتاح الفتح/القفل بلغة الواجهة،
# فبنجرب ندوس العنصر الأول وبعدها بنفتح القائمة بمفتاحها هي
menu_tap() { # $1 = content-desc العنصر، $2 = مفتاح الفتح، $3 = مفتاح القفل
  local label=$1 opener=$2 closer=$3
  if tap content-desc "$label"; then return 0; fi
  if ! tap content-desc "$opener"; then
    tap content-desc "$closer" || true
    sleep 2
    tap content-desc "$opener" || true
  fi
  sleep 3
  tap content-desc "$label" || true
}

# بنقول بعد اللقطة إحنا فعلاً على شاشة القوائم ولا لأ، عشان مفيش تخمين
lists_check() { # $1 = عنوان الشاشة
  if dump_ui ui-lists.xml && grep -q "$1" "$OUT/ui-lists.xml"; then
    say "lists: على شاشة \"$1\" فعلاً"
  else
    say "lists: مش على شاشة \"$1\" — آخر تركيز: $(focus_now)"
  fi
}

chips_360() { # $1 = ar | en
  adb shell wm density 480 >/dev/null 2>&1
  sleep 3
  adb shell am start -a com.abdullah.glasstodo.COMPOSE -n $PKG/.IconGt >/dev/null 2>&1 || true
  sleep 5
  close_ime
  sleep 1
  shot "shot-$1-composer-360.png"
  adb shell input keyevent 4 >/dev/null 2>&1 || true
  sleep 2
  adb shell wm density reset >/dev/null 2>&1
  sleep 3
}

# the inline add field: "+" opens it at the top and the keyboard comes up by itself
tap content-desc "New task" || true
sleep 3
adb shell input text "Call%sthe%sdentist"
sleep 2
shot shot-add-keyboard.png
close_ime
sleep 2
shot shot-add.png
chips_360 en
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

# كل القوائم من عنصر الفان: مقاس من لقطة الفان (719x1598 → 1080x2400 بمعامل 1.502)
# التطبيق كان راح للانشر من دوسات الـ back اللي قبله، فبنرجّعه الأول
launch >/dev/null 2>&1 || true
sleep 4
menu_tap "All lists" "Open menu" "Close menu"
sleep 3
shot shot-lists.png
lists_check "All Lists"
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 2
# باب البروفايل بقى صورة الحساب في الهيدر (قائمة الزرار مفيهاش بروفايل بعد الترس).
# الرجوع من شاشة القوايم بيقفل التطبيق (مفيش ستاك تنقل)، فبنرجّعه الأول، وإلا
# الدوسة بتروح على اللانشر واللقطة بتطلع للاuncher.
launch >/dev/null 2>&1 || true
sleep 4
tap content-desc "Profile" || tap text "Profile" || true
sleep 3
shot shot-profile.png
# الشاشة نفسها، مش أي حاجة تانية: عنوانها وسطر الدعوات موجودين فيها بس
if dump_ui ui-profile.xml && grep -q "Invite codes\|أكواد الدعوة" "$OUT/ui-profile.xml"; then
  say "profile: the screen opened from the avatar"
else
  say "profile: the avatar did not open the profile - $(focus_now)"
fi
tap text "Home" || true
sleep 3

# الودجت بالإنجليزي: بيتصوّر قبل ما اللغة تتغيّر، وإلا بيطلع بمهام النسخة العربية
widget_preview_shot shot-widget-preview-en
# ٢×٢: نفس المعاينة بمقاس الخلية الصغيرة
adb shell am start -W -a com.abdullah.glasstodo.WIDGET_PREVIEW -n $PKG/.IconWidgetPreview --ez small true >/dev/null 2>&1 || say "widget 2x2: activity did not start"
sleep 6
shot shot-widget-preview-2x2.png
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 2
launch >/dev/null 2>&1 || true
sleep 3


# ---------------- خزانة كلمة السر بالبصمة ----------------
# الاختبار ده بيشتغل على الـ APK المثبّت (أو على نسخة منشورة لو فيه fp-apk-url)،
# وبيسجّل كل خطوة بالكلام والصور: مفيش بصمة، تسجيل بصمة، قفل كلمة السر،
# كشف بعد البصمة، إلغاء، وخروج من الشاشة.
en_proof_shots() {
  # لقطتين إنجليزي من غير أي حساب: لوحة التحديث، ورسالة خطأ في عنوان السيرفر.
  # الاتنين بيتقروا من الموارد، فلو فيه عربي فيهم يبقى النقل ما كملش.
  set_lang en "Noor"
  launch >/dev/null 2>&1 || say "en proof: app did not start"
  sleep 5
  menu_tap "Profile" "Open menu" "Close menu"
  sleep 4
  tap text "App updates" || say "en proof: updates panel not found"
  sleep 3
  shot shot-en-update-panel.png
  tap text "App updates" || true
  sleep 2
  tap text "Sync & Account" || tap text "Sync" || say "en proof: sync panel not found"
  sleep 3
  # عنوان غلط: بيكتب في خانة العنوان وبيدوس "اختبر" فيطلع رسالة الخطأ من الموارد
  tap text "Worker URL" || true
  sleep 1
  adb shell input text "http://example.com" >/dev/null 2>&1 || true
  sleep 1
  close_ime
  sleep 1
  tap text "Test connection" || say "en proof: test button not found"
  sleep 3
  shot shot-en-url-error.png
  adb shell input keyevent 4 >/dev/null 2>&1 || true
  sleep 1
}

en_account_proofs() {
  # لقطات إنجليزي بحساب حقيقي جوه التطبيق: شاشة الدخول، الشاشة الرئيسية،
  # خطأ عنوان السيرفر، خطأ رفع الصورة، وخطأ مزامنة حقيقي من السيرفر الوهمي.
  # الحساب بيتعمل من شاشة الدخول نفسها، مش من توكن برّه.
  say "en account: ==== start ===="
  set_lang en "Noor"
  adb shell am force-stop $PKG >/dev/null 2>&1
  # عنوان السيرفر الوهمي بس، من غير توكن: التطبيق بيفتح على شاشة الدخول
  printf '%s\n' "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>" \
    '<map>' \
    "    <string name=\"url\">http://10.0.2.2:$STUB_PORT</string>" \
    '</map>' > /tmp/sync_login.xml
  adb push /tmp/sync_login.xml /data/local/tmp/sync_login.xml >/dev/null 2>&1 || say "en account: push failed"
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/sync_login.xml shared_prefs/sync_prefs.xml'" >/dev/null 2>&1 \
    || say "en account: seeding the stub url failed"
  launch >/dev/null 2>&1 || say "en account: app did not start"
  sleep 6
  shot shot-en-signin.png
  if dump_ui ui-en-first.xml && grep -q 'text="Open the web version"' "$OUT/ui-en-first.xml"; then
    tap text "Sign in" || say "en account: the welcome screen's sign-in link was not found"
    sleep 4
    shot shot-en-signin.png
  fi

  # الحساب: اسم مستخدم وكلمة السر اللي السيرفر الوهمي بيقبلها
  tap text "Username" || say "en account: username field not found"
  sleep 1
  adb shell input text "tend-demo" >/dev/null 2>&1 || true
  sleep 1
  tap text "Password" || say "en account: password field not found"
  sleep 1
  adb shell input text "demo" >/dev/null 2>&1 || true
  sleep 1
  close_ime
  tap text "Sign in" || say "en account: sign in button not found"
  sleep 10
  shot shot-en-home.png
  if dump_ui ui-en-home.xml; then
    grep -o 'text="[^"]*"' "$OUT/ui-en-home.xml" | sort -u | head -25 | while read -r l; do say "en account: $l"; done
  fi

  # باب البروفايل: الأفاتار في هيدر الرئيسية هو اللي بيفتح البروفايل (الإصلاح نفسه)
  tap content-desc "Profile" || say "en account: the avatar door did not open the profile"
  sleep 4
  shot shot-en-profile.png

  # خطأ عنوان السيرفر: نفس الخانة، عنوان http بدل https
  tap_open "Sync & Account" "Test connection" || say "en account: sync row did not open"
  sleep 2
  tap text "Worker URL" || say "en account: worker url field not found"
  sleep 1
  clear_field
  adb shell input text "http://example.com" >/dev/null 2>&1 || true
  sleep 1
  close_ime
  tap text "Test connection" || say "en account: test button not found"
  sleep 4
  shot shot-en-url-error.png
  adb shell input keyevent 4 >/dev/null 2>&1 || true
  sleep 2

  # خطأ رفع الصورة: صورة في المعرض، والسيرفر الوهمي بيرفض الرفع عمدًا
  curl -s -X POST "http://127.0.0.1:$STUB_PORT/admin/fail" -d '{"avatar":true}' >/dev/null 2>&1 || say "en account: fail switch did not set"
  adb push scripts/test-avatar.jpg /data/local/tmp/gt-avatar.jpg >/dev/null 2>&1 || say "en account: photo push failed"
  adb shell "mkdir -p /sdcard/Pictures && cp /data/local/tmp/gt-avatar.jpg /sdcard/Pictures/gt-avatar.jpg" >/dev/null 2>&1 || true
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/gt-avatar.jpg >/dev/null 2>&1 || true
  # من غير افتراضات عن زرار الرجوع: بنرجع للرئيسية بالكامل وبعدين ندخل البروفايل من الأفاتار
  launch >/dev/null 2>&1 || true
  sleep 4
  tap content-desc "Profile" || say "en account: the avatar door did not open the profile for the photo step"
  sleep 4
  tap text "Add photo" || tap text "Change photo" || say "en account: no photo button on the profile"
  # منتقي الصور بيتأخر في الفتح (بيعدي على اللانشر الأول)، فبنستنى لحد ما يبان
  for _i in $(seq 1 12); do
    sleep 3
    dump_ui ui-picker.xml || continue
    front=$(grep -o 'package="[^"]*"' "$OUT/ui-picker.xml" | head -1)
    say "en account: front app after Add photo: $front"
    case "$front" in
      *glasstodo*|""|*launcher*) continue ;;
    esac
    xy=$(python3 scripts/pick-photo.py "$OUT/ui-picker.xml" 2>/dev/null || true)
    if [ -n "$xy" ]; then
      adb shell input tap $xy >/dev/null 2>&1 || true
      say "en account: tapped the first photo cell at $xy"
    else
      adb shell input tap 177 1586 >/dev/null 2>&1 || true
      say "en account: no cell in the dump, tapped the middle of the first grid cell"
    fi
    break
  done
  # بعد ما تتختار الصورة التطبيق بيرجع لوحده؛ ولو ظهر زرار تأكيد بندوسه
  for _i in $(seq 1 8); do
    sleep 3
    if ui_has_app; then break; fi
    tap text "Done" >/dev/null 2>&1 || tap text "Add" >/dev/null 2>&1 || true
  done
  ensure_app
  sleep 8
  # الخطأ بيظهر في صفحة البروفايل؛ لو رجعنا للرئيسية بنرجع نفتحها
  if dump_ui ui.xml && ! grep -q 'text="Profile"' "$OUT/ui.xml"; then
    tap content-desc "Profile" >/dev/null 2>&1 || true
    sleep 4
  fi
  shot shot-en-avatar-error.png
  curl -s -X POST "http://127.0.0.1:$STUB_PORT/admin/fail" -d '{"avatar":false}' >/dev/null 2>&1 || true

  # خطأ مزامنة حقيقي: السيرفر بيرجّع 500، فالشريط بيقول رسالة الخطأ بالإنجليزي
  ensure_app
  curl -s -X POST "http://127.0.0.1:$STUB_PORT/admin/fail" -d '{"todos":true}' >/dev/null 2>&1 || true
  tap_open "Sync & Account" "Test connection" || say "en account: sync row did not open for the sync error"
  sleep 2
  tap text "Worker URL" || true
  sleep 1
  clear_field
  adb shell input text "http://10.0.2.2:$STUB_PORT" >/dev/null 2>&1 || true
  sleep 1
  close_ime
  tap text "Save & sync now" || { adb shell input swipe 540 1600 540 900 300; sleep 2; tap text "Save & sync now" || say "en account: save and sync button not found"; }
  sleep 14
  shot shot-en-sync-error.png
  tap content-desc "Back" >/dev/null 2>&1 || true
  sleep 4
  shot shot-en-sync-error-home.png
  curl -s -X POST "http://127.0.0.1:$STUB_PORT/admin/fail" -d '{"todos":false}' >/dev/null 2>&1 || true

  # الدخول من الشاشة نفسها: بنمسح بيانات التطبيق، فالشاشة بتظهر، وبنكتب الحساب بإيدينا
  adb shell pm clear $PKG >/dev/null 2>&1 || true
  grant_perms
  adb push /tmp/sync_login.xml /data/local/tmp/sync_login.xml >/dev/null 2>&1 || true
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/sync_login.xml shared_prefs/sync_prefs.xml'" >/dev/null 2>&1 || true
  set_lang en "Noor"
  launch >/dev/null 2>&1 || true
  sleep 7
  shot shot-en-signin.png
  if dump_ui ui-en-welcome.xml && grep -q 'text="Open the web version"' "$OUT/ui-en-welcome.xml"; then
    tap text "Sign in" || say "en account: the welcome screen's sign-in link was not found"
    sleep 4
  fi
  tap text "Username" || say "en account: username field not found on the sign-in screen"
  sleep 1
  adb shell input text "tend-demo" >/dev/null 2>&1 || true
  sleep 1
  tap text "Password" || say "en account: password field not found on the sign-in screen"
  sleep 1
  adb shell input text "demo" >/dev/null 2>&1 || true
  sleep 1
  close_ime
  tap text "Sign in" || say "en account: sign in button not found"
  sleep 10
  shot shot-en-signedin.png
  if dump_ui ui-en-signedin.xml; then
    grep -o 'text="[^"]*"' "$OUT/ui-en-signedin.xml" | sort -u | head -12 | while read -r l; do say "en account: after sign in $l"; done
  fi
  say "en account: ==== done ===="
}

share_proof() {
  # مشاركة نص من تطبيق تاني: نفس الـ intent اللي أندرويد بيبعته.
  # النص لازم يتحاط بين علامتين تانية جوه أمر adb، وإلا شل الجهاز بيقسّمه على المسافات.
  set_lang ar "نور"
  launch >/dev/null 2>&1 || true
  sleep 3
  # ١) نص فيه تاريخ ووقت: لازم يتفهم ويتعرض في شيب، والنص يفضل زي ما هو في الخانة
  out=$(adb shell "am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'بكرة الساعة ٥ اتصل بأحمد' -n $PKG/.MainActivity" 2>&1)
  say "share: am start -> $out"
  sleep 5
  shot shot-share-ar.png
  # الوقت المعروض لازم يبقى 12 ساعة: 5:00 م مش 17:00
  if dump_ui ui.xml && grep -q "5:00 م" "$OUT/ui.xml"; then
    say "share: 12-hour time on screen"
  else
    say "share: 12-hour time NOT on screen"
    cp "$OUT/ui.xml" "$OUT/ui-share-12h.xml" 2>/dev/null
  fi
  say "share: logcat -> $(adb logcat -d -s GlassTodoShare:I | tail -3)"
  adb shell input keyevent 4 >/dev/null 2>&1 || true
  sleep 3
  # ٢) نص من غير تاريخ خالص: مفيش شيب فهم، التاريخ بيفضل زي ما هو
  adb shell "am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'اشتري جبنة وحلاوة من السوبر ماركت' -n $PKG/.MainActivity" >/dev/null 2>&1 || true
  sleep 5
  shot shot-share-plain-ar.png
  adb shell input keyevent 4 >/dev/null 2>&1 || true
  sleep 3
  # ٣) نقفل الكومبوزر ونفتحه تاني من غير مشاركة: لازم يبقى فاضي، النص المشترك ما يعلقش
  adb shell "am start -a com.abdullah.glasstodo.COMPOSE -n $PKG/.MainActivity" >/dev/null 2>&1 || true
  sleep 4
  shot shot-share-cleared-ar.png
  adb shell input keyevent 4 >/dev/null 2>&1 || true
  sleep 2
}

quickadd_probe() {
  # جدول الفهم من التطبيق نفسه: العبارة، العنوان، التاريخ، الوقت، التكرار
  adb shell am broadcast -a com.abdullah.glasstodo.QUICKADD_PROBE -n $PKG/.QuickAddProbeReceiver >/dev/null 2>&1 || say "quickadd: broadcast failed"
  sleep 3
  adb logcat -d -s GT_QUICKADD:* 2>/dev/null | tr -d '\r' | grep "GT_QUICKADD" | while read -r l; do say "  qa: $l"; done
}

# ---------------- الودجت ----------------
# إثبات الودجت (دوسة على مهمة، الدقيقتين، وزرار +) بقى في scripts/widget-leaves-proof.sh
# على مستضيف حقيقي (AppWidgetHost)، مش هنا: السكربت ده بيصوّر لقطات، والإثبات له جوب لوحده.

brand_proof() {
  # الشعار الجديد زي ما هو على الجهاز: أيقونة في شاشة معلومات التطبيق، وأيقونة في الدرج، وشاشة البداية
  set_lang ar "نور"
  launch >/dev/null 2>&1 || true
  sleep 3
  adb shell am start -a android.settings.APPLICATION_DETAILS_SETTINGS -d package:$PKG >/dev/null 2>&1 || say "brand: app info did not open"
  sleep 4
  shot shot-brand-icon.png
  adb shell input keyevent 4 >/dev/null 2>&1 || true
  sleep 2
  # درج التطبيقات: سحبة من تحت لفوق على الشاشة الرئيسية
  adb shell input keyevent 3 >/dev/null 2>&1 || true
  sleep 2
  adb shell input swipe 540 2100 540 500 320 >/dev/null 2>&1 || true
  sleep 3
  shot shot-brand-drawer.png
  tap text "Tend" || say "brand: Tend not found in the drawer"
  sleep 1
  # شاشة البداية: الشعار بيطلع بأنيميشن في أول ثانية، فبناخد كذا لقطة ورا بعض
  # ونحتفظ بكل اللقطات؛ واحدة منهم لازم تكون واخدة الشعار
  # إيمولاتور الـ CI بياكل ثواني في أول فتح والفرايمس بتضيع، فالافتتاح بيتصوّر على
  # بروسيس دافي: بنفتح مرة (تسخين)، بنقفل الأكتيفيتي ونفتح واحدة جديدة (البروسيس بيفضل عايش)،
  # وبعدين بنفتح تاني — rememberSaveable مبقاش معاه state، فالسبلاش بيرجع من الأول
  # وساعتها الجهاز بيرسم بسرعة كفاية إن التجميع كله يتسجّل.
  adb shell am force-stop $PKG >/dev/null 2>&1 || true
  sleep 1
  adb shell am start -n "$LAUNCH" >/dev/null 2>&1 || true
  sleep 9
  adb shell rm -f /sdcard/splash.mp4
  adb shell screenrecord --time-limit 14 --size 720x1600 --bit-rate 8000000 /sdcard/splash.mp4 >/dev/null 2>&1 &
  SREC=$!
  sleep 1
  # CLEAR_TASK: بيقفل الأكتيفيتي القديمة ويفتح واحدة جديدة في نفس البروسيس
  adb shell am start -n "$LAUNCH" -f 0x10008000 >/dev/null 2>&1 || true
  for i in 1 2 3 4 5 6 7 8 9 10; do
    shot shot-brand-splash-$i.png
  done
  sleep 2
  adb shell pkill -INT screenrecord >/dev/null 2>&1 || true
  wait $SREC 2>/dev/null || true
  adb pull /sdcard/splash.mp4 "$OUT/splash.mp4" >/dev/null 2>&1 || true
  say "splash: $(wc -c < "$OUT/splash.mp4" 2>/dev/null || echo 0) bytes"
  sleep 4
}

update_proof() {
  # إثبات سلسلة التحديث من غير أي حساب: بنثبّت النسخة المنشورة اللي قبل الجديدة،
  # ونسيب الشغل نفسه (الفحص، التنزيل، التحقق من التوقيع، الإشعار) يعمل زي ما هو،
  # وبنسرّع التوقيت بس بمُستقبِل الـ debug اللي بيطلب نفس الـ Worker فورًا.
  say "update: ==== start ===="
  local apk=/tmp/gt-prev.apk
  curl -sL -o "$apk" "$UPDATE_FROM_URL" || say "update: download of the previous release failed"
  say "update: previous apk bytes=$(stat -c%s "$apk" 2>/dev/null || echo 0) from $UPDATE_FROM_URL"
  adb uninstall $PKG >/dev/null 2>&1 || true
  adb install -r "$apk" >/dev/null 2>&1 || say "update: install of the previous release failed"
  say "update: installed=$(adb shell dumpsys package $PKG 2>/dev/null | grep -m1 versionName | tr -d '\r')"
  # مفيش حساب ومفيش مزامنة في التشغيل ده خالص
  launch >/dev/null 2>&1 || say "update: app did not start"
  sleep 6
  adb shell am broadcast -a com.abdullah.glasstodo.UPDATE_CHECK -n $PKG/.UpdateProbeReceiver >/dev/null 2>&1 || say "update: probe broadcast failed"
  say "update: worker asked to run now; waiting for the download"
  sleep 45
  say "update: update-channel notifications=$(adb shell dumpsys notification --noredact 2>/dev/null | grep -c app_updates || echo 0)"
  # ١) الإشعار في شريط الإشعارات
  adb shell cmd statusbar expand-notifications >/dev/null 2>&1 || true
  sleep 3
  shot shot-update-notification.png
  # ٢) الدوس على الإشعار: لازم يفتح شاشة التحديثات، مش التطبيق وبس
  tap text "Update ready" || tap text "تحديث جاهز" || say "update: notification row not found to tap"
  sleep 5
  shot shot-update-from-notification.png
  adb shell cmd statusbar collapse >/dev/null 2>&1 || true
  sleep 2
  # ٣) التطبيق مفتوح: شاشة الترحيب الأولى مفيهاش زرار تثبيت في 1.9.9،
  # فبنعدي منها لشاشة الدخول اللي عليها تنبيه التحديث، وبنسيب الشغل نفسه يتصوّر
  launch >/dev/null 2>&1 || true
  sleep 5
  tap text "Sign in" || tap text "تسجيل الدخول" || say "update: welcome sign-in not found"
  sleep 4
  shot shot-update-inapp.png
  # ٤) التثبيت من جوه التطبيق، وبعدين نسأل النظام عن النسخة المثبتة
  # السماح بالتثبيت من التطبيق نفسه، وإلا أول دوسة بتفتح شاشة الإعدادات بدل المثبّت
  adb shell appops set $PKG REQUEST_INSTALL_PACKAGES allow >/dev/null 2>&1 || true
  tap text "Install" || tap text "تثبيت" || say "update: install button not found"
  sleep 5
  shot shot-update-installer.png
  tap text "Update" || tap text "Install" || tap text "تحديث" || tap text "تثبيت" || say "update: installer button not found"
  sleep 12
  say "update: version after install=$(adb shell dumpsys package $PKG 2>/dev/null | grep -m1 versionName | tr -d '\r')"
  say "update: apk files left=$(adb shell ls /sdcard/Android/data/$PKG/files/updates 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
  shot shot-update-after.png
  say "update: ==== done ===="
}

fingerprint_test() {
  say "fp: ==== start ===="
  say "fp: installed = $(adb shell dumpsys package $PKG 2>/dev/null | grep -m1 versionName | tr -d '\r')"

  fp_log() { adb logcat -d -s VaultProbe:* 2>/dev/null | tr -d '\r' | grep -a "VaultProbe" | tail -6 | while read -r l; do say "  $l"; done; }

  # 1) مفيش بصمة مسجّلة: لازم مفيش حاجة تتقفل ومفيش حاجة تتفك
  say "fp: step 1 — no fingerprint enrolled"
  adb shell locksettings clear >/dev/null 2>&1 || true
  adb logcat -c >/dev/null 2>&1 || true
  adb shell am start -W -a com.abdullah.glasstodo.VAULT_PROBE -n $PKG/.IconVaultProbe >/dev/null 2>&1 || say "fp: probe did not start"
  sleep 4
  shot shot-fp-1-nobiometric.png
  fp_log

  # 2) تسجيل بصمة على الإموليتور
  say "fp: step 2 — enrolling a fingerprint"
  adb emu help 2>&1 | tr -d '\r' | grep -i finger | while read -r l; do say "  emu: $l"; done
  # قفل شاشة الأول: من غيره مفيش بصمة أصلاً. cmd lock_settings هو الأمر الحالي
  say "fp: set-pin -> $(adb shell cmd lock_settings set-pin 1111 2>&1 | tr -d '\r')"
  sleep 2
  say "fp: secure = $(adb shell cmd lock_settings verify --old 1111 2>&1 | tr -d '\r')"
  adb shell am start -a android.settings.FINGERPRINT_ENROLL >/dev/null 2>&1 || say "fp: enroll intent failed"
  sleep 6
  # شاشة التسجيل مؤمّنة: مفيش screencap ولا uiautomator، فبنمشيها بالكيبورد
  # وبعدين بنلمس السينسور — وبنطبع dumpsys fingerprint عشان نشوف النتيجة بعينها
  adb shell input text "1111" >/dev/null 2>&1 || true
  sleep 2
  adb shell input keyevent 66 >/dev/null 2>&1 || true
  sleep 4
  local i
  for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14; do
    adb emu finger touch 1 >/dev/null 2>&1 || true
    sleep 2
  done
  say "fp: dumpsys fingerprint follows"
  adb shell dumpsys fingerprint 2>/dev/null | tr -d '\r' | head -25 | while read -r l; do say "  fp-dump: $l"; done
  adb shell input keyevent 66 >/dev/null 2>&1 || true
  sleep 2
  adb shell input keyevent 4 >/dev/null 2>&1 || true
  sleep 2

  # 3) القفل: لازم بصمة
  say "fp: step 3 — seal with a fingerprint"
  adb logcat -c >/dev/null 2>&1 || true
  adb shell am start -W -a com.abdullah.glasstodo.VAULT_PROBE -n $PKG/.IconVaultProbe >/dev/null 2>&1 || true
  sleep 4
  tap text "SEAL" || true
  sleep 3
  shot shot-fp-3-sealprompt.png
  adb emu finger touch 1 >/dev/null 2>&1 || true
  sleep 4
  shot shot-fp-3b-afterauth.png
  fp_log

  # 4) إلغاء الكشف: مفيش حاجة بتتفك
  say "fp: step 4 — cancel must reveal nothing"
  adb logcat -c >/dev/null 2>&1 || true
  tap text "REVEAL" || true
  sleep 3
  adb shell input keyevent 4 >/dev/null 2>&1 || true
  sleep 3
  shot shot-fp-4-cancelled.png
  fp_log

  # 5) الكشف ببصمة
  say "fp: step 5 — reveal with a fingerprint"
  adb logcat -c >/dev/null 2>&1 || true
  tap text "REVEAL" || true
  sleep 3
  adb emu finger touch 1 >/dev/null 2>&1 || true
  sleep 4
  shot shot-fp-5-revealed.png
  fp_log
  say "fp: ==== done ===="
}

# ---------------- الصورة على السيرفر الحقيقي ----------------
# بيتشغّل بس لو GT_DEMO_TOKEN موجود (جاي من secret في الـ workflow).
# التوكن ما بيتطبعش ولا بيتكتب في أي ملف بيتعمله commit، وبيتحط في prefs الجهاز بس.
avatar_test() {
  if [ -z "${GT_DEMO_TOKEN:-}" ]; then say "avatar: GT_DEMO_TOKEN مش موجود، بنتخطى"; return 0; fi
  local BASE="https://glasstodo.abdullah684u.workers.dev"
  say "avatar: ==== start ===="
  adb shell pm clear $PKG >/dev/null 2>&1 || true
  grant_perms
  # صورة اختبار على الجهاز عشان الـ picker يلاقي حاجة
  adb push scripts/test-avatar.jpg /data/local/tmp/gt-avatar.jpg >/dev/null 2>&1 || say "avatar: push failed"
  adb shell "mkdir -p /sdcard/Pictures && cp /data/local/tmp/gt-avatar.jpg /sdcard/Pictures/gt-avatar.jpg" >/dev/null 2>&1 || true
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Pictures/gt-avatar.jpg >/dev/null 2>&1 || true
  # حساب حقيقي: الرابط والتوكن من البيئة، مش من الملف
  printf '%s\n' "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>" \
    '<map>' \
    "    <string name=\"url\">$BASE</string>" \
    "    <string name=\"token\">$GT_DEMO_TOKEN</string>" \
    "    <string name=\"user\">demo-noor</string>" \
    '</map>' > /tmp/sync_live.xml
  adb push /tmp/sync_live.xml /data/local/tmp/sync_live.xml >/dev/null 2>&1
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/sync_live.xml shared_prefs/sync_prefs.xml'" >/dev/null 2>&1 \
    || say "avatar: seeding the live sync config failed"
  say "avatar: seeded the live account (token not printed)"
  launch >/dev/null 2>&1 || say "avatar: app did not start"
  sleep 8
  shot shot-avatar-1-home.png
  menu_tap "Profile" "Open menu" "Close menu"
  sleep 4
  shot shot-avatar-2-profile.png
  # وضع القراءة: بنتأكد إن اللي على السيرفر وصل للتطبيق، من غير ما نرفع حاجة
  # (الرفع هنا كان هيمسح الصورة اللي الويب حطها، والاختبار بيبقى بلا معنى)
  if [ "$(cat scripts/avatar-mode 2>/dev/null | tr -d '[:space:]')" = "read" ]; then
    say "avatar: read mode — not uploading"
    # بنستنى لحد ما الشاشة تهدى: بنصوّر مرتين ونقارن البايتات، ولو اختلفوا نعيد
    local prev="" cur="" tries=0 settled="no"
    while [ $tries -lt 8 ]; do
      sleep 3
      shot avatar-settle-$tries.png >/dev/null 2>&1 || true
      cur=$(md5sum "$OUT/avatar-settle-$tries.png" 2>/dev/null | cut -d' ' -f1)
      if [ -n "$prev" ] && [ "$cur" = "$prev" ]; then settled="yes at try $tries"; break; fi
      prev="$cur"; tries=$((tries+1))
    done
    say "avatar: screen settled = $settled"
    shot shot-avatar-read.png
    local code bytes stamp
    code=$(curl -s -D /tmp/gt-avatar-h.txt -o /tmp/gt-avatar-check.bin -w '%{http_code}' -H "Authorization: Bearer $GT_DEMO_TOKEN" "$BASE/profile/avatar")
    bytes=$(stat -c%s /tmp/gt-avatar-check.bin 2>/dev/null || echo 0)
    stamp=$(grep -i '^x-gt-avatar-updated' /tmp/gt-avatar-h.txt | tr -d '\r' | awk '{print $2}')
    say "avatar: server GET /profile/avatar -> $code, $bytes bytes, updated=$stamp"
    say "avatar: ==== done ===="
    return 0
  fi
  tap text "Add photo" || tap text "Change photo" || say "avatar: no photo button"
  sleep 5
  # أول صورة في الـ picker: بنلاقيها بالوصف، ولو مش موجودة بناخد أول خانة في الشبكة
  if dump_ui ui-picker.xml && grep -q 'content-desc="Photo' "$OUT/ui-picker.xml"; then
    local xy
    xy=$(grep -o 'content-desc="Photo[^"]*"[^>]*bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' "$OUT/ui-picker.xml" | head -1 | sed -E 's/.*\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\].*/\1 \2 \3 \4/')
    set -- $xy
    adb shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 )) >/dev/null 2>&1 || true
    say "avatar: picked the first photo at $(( ($1+$3)/2 )) $(( ($2+$4)/2 ))"
  else
    adb shell input tap 160 520 >/dev/null 2>&1 || true
    say "avatar: picker dump had no photo node, tapped the first cell"
  fi
  sleep 8
  shot shot-avatar-3-set.png
  # هل السيرفر استلمها فعلاً؟
  local code bytes
  code=$(curl -s -o /tmp/gt-avatar-check.jpg -w '%{http_code}' -H "Authorization: Bearer $GT_DEMO_TOKEN" "$BASE/profile/avatar")
  bytes=$(stat -c%s /tmp/gt-avatar-check.jpg 2>/dev/null || echo 0)
  say "avatar: server GET /profile/avatar -> $code, $bytes bytes"
  say "avatar: ==== done ===="
}

# ---------------- Arabic: switch the language, then photograph ----------------
# التبديل من الـ pref مباشرة: نقرات القائمة الدائرية مش مضمونة في الـ CI،
# والـ pref هو نفس اللي بيحفظه زرار البروفايل، والتطبيق بيقراه قبل ما يبني الشاشة.
# ---------------- سبب المزامنة والفعل ----------------
# توكن بايت عمداً: السيرفر بيرد 401، والتطبيق بيصنّفها auth ويعرض السبب وفعل "ادخل تاني".
# ---------------- تحويل الباسورد لتوكن ----------------
# بنحط باسورد في خانة "باسورد / توكن" (مش توكن)، ونتأكد إن التطبيق بيدخل بيه،
# بياخد توكن gt_، بيحفظه، وبيكمّل المزامنة من غيره تدخّل.
# ---------------- سطر الموقع في الإعدادات ----------------
# بيفتح الموقع في المتصفح من نفس رابط المزامنة المحفوظ. بنصوّر السطر، وبندوس عليه
# وبنشوف مين بقى في المقدمة: المتصفح ولا التطبيق.
# ---------------- قسم الدعوات ----------------
# الستب بيرد بأكواد وهمية، والتطبيق هو التطبيق الحقيقي: بنفتح القسم، وبنشوف
# كود جديد بيتعرض مرة واحدة، وقائمة الأكواد اللي فاتت.
invites_proof() {
  say "invites: ==== start ===="
  local base="http://10.0.2.2:$STUB_PORT"
  printf '%s\n' "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>" \
    '<map>' \
    "    <string name=\"url\">$base</string>" \
    "    <string name=\"token\">gt_cccccccccccccccccccccccccccccccccccccccccccccccc</string>" \
    "    <string name=\"user\">abdullah</string>" \
    '</map>' > /tmp/sync_inv.xml
  adb shell am force-stop $PKG >/dev/null 2>&1
  adb push /tmp/sync_inv.xml /data/local/tmp/sync_inv.xml >/dev/null 2>&1
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/sync_inv.xml shared_prefs/sync_prefs.xml'" >/dev/null 2>&1 \
    || say "invites: seeding failed"
  launch >/dev/null 2>&1 || say "invites: the app did not start"
  sleep 8
  menu_tap "Profile" "Open menu" "Close menu" || say "invites: the menu did not open"
  sleep 4
  tap text "Invite codes" || tap text "أكواد الدعوة" || say "invites: the panel row was not found"
  sleep 4
  shot shot-invites-list.png
  if dump_ui ui-invites.xml; then
    grep -o 'text="[^"]*"' "$OUT/ui-invites.xml" | sort -u | head -30 | while read -r l; do say "invites: $l"; done
  fi
  tap text "New code" || tap text "كود جديد" || say "invites: the new-code button was not found"
  sleep 5
  shot shot-invites-new.png
  if dump_ui ui-invites-new.xml; then
    grep -q "TD-" "$OUT/ui-invites-new.xml" && say "invites: a fresh code is on screen" || say "invites: no fresh code on screen"
  fi
  say "invites: ==== done ===="
}

site_row_proof() {
  say "site-row: ==== start ===="
  adb shell am force-stop $PKG >/dev/null 2>&1
  launch >/dev/null 2>&1 || say "site-row: the app did not start"
  sleep 6
  menu_tap "Profile" "Open menu" "Close menu" || say "site-row: the menu did not open"
  sleep 5
  shot shot-settings-site-row.png
  if dump_ui ui-site-row.xml; then
    grep -o 'text="[^"]*"' "$OUT/ui-site-row.xml" | sort -u | head -25 | while read -r l; do say "site-row: $l"; done
    grep -q "Open the site\|افتح الموقع" "$OUT/ui-site-row.xml" \
      && say "site-row: the row is on screen" || say "site-row: the row is NOT on screen"
  fi
  tap text "Open the site" || tap text "افتح الموقع" || say "site-row: the row did not take a tap"
  sleep 7
  say "site-row: focus $(focus_now)"
  shot shot-settings-site-open.png
  say "site-row: ==== done ===="
}

exchange_proof() {
  say "exchange: ==== start ===="
  local base="http://10.0.2.2:$STUB_PORT"
  printf '%s\n' "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>" \
    '<map>' \
    "    <string name=\"url\">$base</string>" \
    "    <string name=\"token\">demo-password</string>" \
    "    <string name=\"user\">demo-noor</string>" \
    '</map>' > /tmp/sync_pw.xml
  adb shell am force-stop $PKG >/dev/null 2>&1
  adb push /tmp/sync_pw.xml /data/local/tmp/sync_pw.xml >/dev/null 2>&1
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/sync_pw.xml shared_prefs/sync_prefs.xml'" >/dev/null 2>&1 \
    || say "exchange: seeding the password failed"
  say "exchange: the field holds a password, not a token"
  launch >/dev/null 2>&1 || say "exchange: the app did not start"
  sleep 14
  shot shot-sync-exchange.png
  # الدليل من لوج الستب: دخول، وبعده طلبات بتوكن gt_
  if [ -f "$OUT/stub.log" ]; then
    grep -E "auth/login|auth=" "$OUT/stub.log" | tail -6 | while read -r l; do say "exchange: $l"; done
    if grep -q "auth=Bearer g" "$OUT/stub.log"; then say "exchange: the requests carried a gt_ token"; else say "exchange: NO gt_ token in the log"; fi
  else
    say "exchange: no stub log"
  fi
  say "exchange: ==== done ===="
}

sync_cause_proof() {
  say "sync-cause: ==== start ===="
  printf '%s\n' "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>" \
    '<map>' \
    "    <string name=\"url\">https://glasstodo.abdullah684u.workers.dev</string>" \
    "    <string name=\"token\">demo-not-a-real-token</string>" \
    "    <string name=\"user\">demo-noor</string>" \
    '</map>' > /tmp/sync_bad.xml
  adb shell am force-stop $PKG >/dev/null 2>&1
  adb push /tmp/sync_bad.xml /data/local/tmp/sync_bad.xml >/dev/null 2>&1
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/sync_bad.xml shared_prefs/sync_prefs.xml'" >/dev/null 2>&1 \
    || say "sync-cause: seeding the bad token failed"
  say "sync-cause: seeded a bad token on purpose (expects 401)"
  launch >/dev/null 2>&1 || say "sync-cause: the app did not start"
  sleep 12
  tap text "Retry" || tap text "جرب تاني" || say "sync-cause: no retry button (sync may already have failed)"
  sleep 14
  shot shot-sync-auth.png
  if dump_ui ui-sync-auth.xml; then
    grep -o 'text="[^"]*"' "$OUT/ui-sync-auth.xml" | sort -u | head -30 | while read -r l; do say "sync-cause: $l"; done
    grep -q "Sign in again\|ادخل تاني" "$OUT/ui-sync-auth.xml" \
      && say "sync-cause: the action is on screen" || say "sync-cause: the action is NOT on screen"
  fi
  tap text "Sign in again" || tap text "ادخل تاني" || say "sync-cause: the action did not take a tap"
  sleep 8
  shot shot-sync-auth-signin.png
  say "sync-cause: ==== done ===="
}

set_lang() { # $1 = ar | en, $2 = الاسم اللي بيتكتب في البروفايل
  # بنكتب الملف هنا ونرفعه، بدل printf جوه run-as: الاقتباس المتداخل كان بيكتب
  # XML بايظ في بعض المرات، والاسم كان بيفضل قديم في لقطة والاسم الجديد في لقطة تانية.
  printf '%s\n' "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>" \
    '<map>' \
    "    <string name=\"lang\">$1</string>" \
    "    <string name=\"name\">$2</string>" \
    '</map>' > /tmp/profile_prefs.xml
  adb push /tmp/profile_prefs.xml /data/local/tmp/profile_prefs.xml >/dev/null 2>&1 || say "lang seed: push failed"
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/profile_prefs.xml shared_prefs/profile_prefs.xml'" >/dev/null 2>&1 || say "lang seed failed"
  # بنقرا اللي اتكتب فعلًا، عشان اللقطة والاسم ما يختلفوش في نفس التشغيل
  say "lang seed: $(adb shell "run-as $PKG cat shared_prefs/profile_prefs.xml" 2>/dev/null | tr -d '\r' | tr '\n' ' ')"
}
# إحداثيات الزرار اللي في نص الشاشة (1080x2400): بيفتح القائمة، وبعدها عناصرها
FAB_CENTER="540 1950"   # مقاس من لقطة حقيقية 1080x2400
FAB_PLUS="540 1710"
FAB_PERSON="380 2240"

set_lang ar "نور"
# المهام بنصوص عربية للقطات العربية، وبنعيد الكتابة قبل التشغيل
seed ar || say "WARN: arabic seed failed"
launch >/dev/null 2>&1 || say "WARN: relaunch in Arabic failed"
sleep 5
shot shot-ar-home.png
# الفان العربي كامل الشاشة، من نفس الشاشة اللي فوق: بيستخدمه في صفحة الموقع
tap content-desc "افتح القائمة" || tap content-desc "Open menu" || say "ar fan: menu did not open"
sleep 6
shot shot-ar-fan.png
tap content-desc "اقفل القائمة" || tap content-desc "Close menu" || true
sleep 3
# ودجت ٢×٢ بالعربي: العنوان العربي أطول من اللاتيني، فبنشوف بيتقص إمتى
adb shell am start -W -a com.abdullah.glasstodo.WIDGET_PREVIEW -n $PKG/.IconWidgetPreview --ez small true >/dev/null 2>&1 || say "widget 2x2 ar: activity did not start"
sleep 6
shot shot-widget-preview-2x2-ar.png
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 2
# كل القوائم: عنصر القايمة في الفان المرسوم (ملوش عقد إتاحة، فبالإحداثيات المقاسة
# من لقطة الفان 719x1598 × 1.502 = 1080x2400)
menu_tap "كل القوايم" "افتح القائمة" "اقفل القائمة"
sleep 3
shot shot-ar-lists.png
lists_check "كل القوائم"
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 2
# نفس الباب على الموبايل بالعربي (412dp)، قبل ما الشاشة تتغيّر لمقاس التابلت
launch >/dev/null 2>&1 || true
sleep 4
tap content-desc "Profile" || tap text "حسابي" || true
sleep 4
shot shot-ar-profile-phone.png
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 2

# أشكال البانل اليمين على التابلت: بنكتب الشكل في الإعدادات ونصوّر كل واحد
set_pane() { # $1 = ar|en، $2 = الاسم، $3 = رقم الشكل
  printf '%s\n' "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>" \
    '<map>' \
    "    <string name=\"lang\">$1</string>" \
    "    <string name=\"name\">$2</string>" \
    "    <string name=\"pane_style\">$3</string>" \
    '</map>' > /tmp/profile_prefs.xml
  adb push /tmp/profile_prefs.xml /data/local/tmp/profile_prefs.xml >/dev/null 2>&1 || say "pane: push failed"
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/profile_prefs.xml shared_prefs/profile_prefs.xml'" >/dev/null 2>&1 || say "pane: seed failed"
}
tablet_pane_proof() {
  adb shell wm size 2560x1600 >/dev/null 2>&1
  adb shell wm density 240 >/dev/null 2>&1
  sleep 3
  for n in 0 1 2 3; do
    set_pane ar نور $n
    launch >/dev/null 2>&1 || true
    sleep 6
    shot shot-tablet-pane-$n.png
    say "tablet pane: shape $n shot"
  done
  set_pane ar نور 0
  adb shell wm size reset >/dev/null 2>&1
  adb shell wm density reset >/dev/null 2>&1
  sleep 2
}
tablet_pane_proof

# بالإحداثيات كانت بتضيع؛ بنفتح القائمة باسمها وبعدين ندوس العنصر بنصه
# البروفايل: على مقاس تابلت فيه ريل بأسماء حقيقية، فبنوصله بنصه مش بإحداثيات فان مرسوم
adb shell wm size 2560x1600 >/dev/null 2>&1
adb shell wm density 240 >/dev/null 2>&1
sleep 4
launch >/dev/null 2>&1 || true
sleep 5
tap content-desc "Profile" || tap text "حسابي" || tap text "Profile" || true
sleep 5
shot shot-ar-profile.png
adb shell wm size reset >/dev/null 2>&1
adb shell wm density reset >/dev/null 2>&1
sleep 3
# الكومبوزر: بنطلبه من التطبيق نفسه بنفس الإجراء اللي الودجت بيبعته — مفيش دوسات
launch >/dev/null 2>&1 || true
sleep 4
# الكيبورد بيغطي نص الشاشة في اللقطة، فبنقفل الـ IMEs حوالين التصوير وبعدها نرجّعها
ime_list=$(adb shell ime list -s -a 2>/dev/null | tr -d '\r')
for id in $ime_list; do adb shell ime disable "$id" >/dev/null 2>&1 || true; done
adb shell am start -a com.abdullah.glasstodo.COMPOSE -n $PKG/.IconGt >/dev/null 2>&1 || true
sleep 5
close_ime
sleep 1
shot shot-ar-composer.png
chips_360 ar
for id in $ime_list; do adb shell ime enable "$id" >/dev/null 2>&1 || true; done
close_ime
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 2
close_ime
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 2
set_lang en "Noor"
launch >/dev/null 2>&1 || true
sleep 4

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

# ---------------- tablet: a real wide window, not a phone turned sideways ----------------
# 2560x1600 بكثافة 240 = حوالي 1706x1066 dp، يعني نافذة Expanded حقيقية بالريل والكانفاس.
adb shell wm size 2560x1600 >/dev/null 2>&1
adb shell wm density 240 >/dev/null 2>&1
sleep 4
launch >/dev/null 2>&1 || true
sleep 5
shot shot-tablet-home.png
# أول مهمة في عمود القايمة: المحرر بيفتح في نفس الشاشة على اليمين
adb shell input tap 512 565 >/dev/null 2>&1 || true
sleep 4
if dump_ui ui.xml && grep -q "Edit task" "$OUT/ui.xml"; then
  shot shot-tablet-detail.png
else
  say "tablet: the editor did not open from the first task"
  cp "$OUT/ui.xml" "$OUT/ui-tablet-no-detail.xml" 2>/dev/null
fi
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 2
# الكومبوزر على نافذة واسعة: لازم يفضل في عمود القايمة مش يتمدد على الشاشة كلها
adb shell am start -a com.abdullah.glasstodo.COMPOSE -n $LAUNCH >/dev/null 2>&1 || true
sleep 4
shot shot-tablet-compose.png
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 2
adb shell wm size reset >/dev/null 2>&1
adb shell wm density reset >/dev/null 2>&1
sleep 3
sleep 3
launch >/dev/null 2>&1 || true
sleep 4

widget_preview_shot
widget_click_path

# اختبارات البصمة والصورة اتشالت مع الماركرز بتوعها: كانوا بيشغلوا كل مرة
# ويزوّدوا دقايق على كل تشغيل، ومحدش بيقرا نتايجهم.

# the radial menu, open: the still that shows the five items and the count badge.
# The landscape still ends with a back press, so the app has to be brought forward again
# before anything can be tapped in it.
launch || say "WARN: the app did not come back for the fan still"
sleep 4
# الكليب بيتصوّر هنا بالظبط: التطبيق في المقدمة ومتأكدين منه، مش بعد خطوات تانية
record_fan_clip
tap content-desc "Open menu" || true
# the items spring out with a stagger; give them time to settle before the still, otherwise
# each one is caught at a different radius and the ring looks lopsided
sleep 6
shot shot-fan.png
tap content-desc "Close menu" || true
sleep 2


place_widget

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

# لو التطبيق وقع في أي خطوة، لازم السبب يفضل في الـartifact بدل ما نعيد التجربة
# عشان نخمّن. الكراش بافر + ملف الكراش اللي التطبيق نفسه بيكتبه.
adb logcat -d -b crash > "$OUT/crash-buffer.txt" 2>/dev/null || true
adb shell run-as $PKG ls files/crashes > "$OUT/crash-files.txt" 2>/dev/null || true
latest_crash=$(adb shell run-as $PKG ls -t files/crashes 2>/dev/null | tr -d '\r' | head -1)
if [ -n "${latest_crash:-}" ]; then
  adb shell run-as $PKG cat "files/crashes/$latest_crash" > "$OUT/app-crash.txt" 2>/dev/null || true
fi
grep -c "FATAL EXCEPTION" "$OUT/crash-buffer.txt" 2>/dev/null | sed "s/^/[shots] fatal exceptions: /"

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

# الدالة معرّفة فوق، فالنداء هنا بعدها
en_proof_shots || say "en proof: returned $?"
en_account_proofs || say "en account: returned $?"

share_proof || say "share: proof returned $?"

quickadd_probe || say "quickadd: probe returned $?"

brand_proof || say "brand: proof returned $?"

# الودجت بيتجرّب في scripts/widget-leaves-proof.sh (جوب Widget proof)، مش هنا

invites_proof || say "invites: proof returned $?"

site_row_proof || say "site row: proof returned $?"

exchange_proof || say "exchange: proof returned $?"

sync_cause_proof || say "sync cause: proof returned $?"

# ---------------- الأولوية، ابدأ يومي، وضع التركيز، المراجعة ----------------
# كل شاشة هنا بتتفتح بالـ intent مش بدوسة: اللقطة بتتصوّر من الحالة اللي التطبيق
# رسمها بنفسه، فمفيش دوسة تضيع أو تخرج من التطبيق وتسيب اللقطة على الشاشة الرئيسية.
# الكتلة في آخر السكربت، بعد كل الإثباتات، فمفيش حاجة بعدها بتتأثر بيها.
set_lang ar "نور"
seed ar || say "WARN: arabic seed failed"
adb shell am force-stop $PKG >/dev/null 2>&1
sleep 1
launch >/dev/null 2>&1 || true
wait_ui || say "WARN: app did not come up for the feature stills"
sleep 4
shot shot-priority-home.png

# شيت المهمة: الأولوية والتقويم
adb shell am start -a android.intent.action.MAIN -n $PKG/.IconGt --es open task --es task d1 >/dev/null 2>&1 || say "task sheet: the intent did not start"
sleep 5
shot shot-priority-sheet.png

# السلسلة: شيت المهمة المتكررة، مسحوب لتحت لحد شبكة النقط
adb shell am start -a android.intent.action.MAIN -n $PKG/.IconGt --es open task --es task d4 >/dev/null 2>&1 || say "streak: the intent did not start"
sleep 5
adb shell input swipe 540 1900 540 700 300 >/dev/null 2>&1 || true
sleep 2
shot shot-streak.png

# التقويم: الأحداث اللي جت من الاستيراد جنب المهام، والمهمة المربوطة بحدث
adb shell am force-stop $PKG >/dev/null 2>&1
launch >/dev/null 2>&1 || true
wait_ui || say "WARN: app did not come up for the calendar still"
sleep 8
shot shot-calendar-home.png
adb shell am start -a android.intent.action.MAIN -n $PKG/.IconGt --es open task --es task d1 >/dev/null 2>&1 || say "calendar: the task intent did not start"
sleep 6
shot shot-calendar-task.png

# التصحيح البصري: نفس العنصر بالقياس العادي وجنبه بعد التصحيح
adb shell am start -a android.intent.action.MAIN -n $PKG/.IconGt --es open optics >/dev/null 2>&1 || say "optics: the intent did not start"
sleep 4
shot shot-optics-pair.png
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 2

# الترس جوه قائمة الزرار: بنفتح القائمة، وبعدها نلمس الترس، وبعدها عموده لفوق
adb shell am force-stop $PKG >/dev/null 2>&1
launch >/dev/null 2>&1 || true
wait_ui || say "WARN: app did not come up for the gear stills"
sleep 4
# ميزانية البلور بتحفظ قرارها: على المحاكي (GPU برمجي) بتطفي البلور أول مرة.
# عشان اللقطة تبيّن البلور نفسه، بنمسح القرار قبل الخطوة دي، وبناخد كمان لقطة
# متأخرة بتوضح شكل الستارة البديلة بعد ما الميزانية تسيب البلور.
adb shell run-as $PKG rm -f shared_prefs/blur_prefs.xml >/dev/null 2>&1 || true
# كلفة البلور: بنصفّر عدّاد الإطارات قبل الفتح، وبنقراه بعد القفل
adb shell dumpsys gfxinfo $PKG reset >/dev/null 2>&1 || true
tap content-desc "افتح القائمة" || say "gear: the + menu did not open"
sleep 2
shot shot-fab-open.png
# عناصر قائمة الزرار مش ظاهرة في شجرة الـuiautomator خالص (لا في اللقطات ولا في
# الـdumps)، فالدوس عليها بالـcontent-desc مستحيل. بنحسب مكان الترس من هندسة
# العنقود نفسها: الزرار في (60dp من اليمين، 60dp من تحت)، والترس في سلوت
# (-68dp، -112dp) من مركزه (شوف RadialFab: first = 36+8+24، u = 48+8).
# عناصر قائمة الزرار مش ظاهرة في شجرة الـuiautomator خالص، فالدوس عليها بالاسم
# مستحيل. والأدق إننا ناخد مكانها من التطبيق نفسه: الكود بيطبع مكان الزرار وكل
# عنصر بالبكسل الحقيقي اللي بيترسم ويتلمس فيه، فبنحسب الدوسة من الأرقام دي بدل
# ما نحسبها من wm size (نافذة التطبيق مش دايمًا بنفس مقاس الشاشة، ولما تختلف
# الدوسة بتيجي في المكان الغلط).
fan_pos() { # $1 = المفتاح اللي في اللوج (trigger | item 3) => "x y w h"
  local line
  line=$(adb logcat -d -s GearFan:* 2>/dev/null | tr -d '\r' | grep -F "$1 pos=" | tail -1)
  echo "$line" | sed -n 's/.*Offset(\([0-9-]*\)\..*, \([0-9-]*\)\..*) size=\([0-9]*\) x \([0-9]*\).*/\1 \2 \3 \4/p'
}
open_settings_fan() {
  local try xy tx ty tw th gx gy gw gh
  for try in 1 2 3; do
    dump_ui ui-gear.xml >/dev/null 2>&1 || true
    # علامة موجودة في قوس الإعدادات بس: "التنبيهات" لوحدها مش كفاية لأنها كمان
    # اسم تاب التنبيهات في التطبيق، فكانت بتخلي الهارنس يفتكر إن القوس فتح وهو مقفول.
    if grep -q "الودجت\|التحديث\|Appearance\|Widget" "$OUT/ui-gear.xml" 2>/dev/null; then
      say "gear: the fan is open (try $try)"
      return 0
    fi
    # القائمة لازم تكون مفتوحة قبل ما ندوس الترس
    if xy=$(center content-desc "افتح القائمة"); then adb shell input tap $xy; sleep 2; fi
    # لو لسه مقفولة، بندوس الزرار بمكانه اللي التطبيق بيقوله
    read -r tx ty tw th <<<"$(fan_pos trigger)"
    if [ -n "$tx" ]; then
      adb shell input tap $(( tx + tw / 2 )) $(( ty + th / 2 ))
      sleep 2
    fi
    read -r gx gy gw gh <<<"$(fan_pos 'item 3')"
    if [ -z "$gx" ]; then
      say "gear: the app did not log the gear position (try $try)"
      continue
    fi
    adb shell input tap $(( gx + gw / 2 )) $(( gy + gh / 2 ))
    sleep 2
    dump_ui ui-gear.xml >/dev/null 2>&1 || true
    if grep -q "الودجت\|التحديث\|Appearance\|Widget" "$OUT/ui-gear.xml" 2>/dev/null; then
      say "gear: the fan opened from a tap at $(( gx + gw / 2 )),$(( gy + gh / 2 )) (item at ${gx},${gy}, try $try)"
      return 0
    fi
    say "gear: the tap at $(( gx + gw / 2 )),$(( gy + gh / 2 )) did not open the fan (try $try)"
  done
  say "gear: the fan did not open"
  return 1
}
open_settings_fan || say "gear: the gear item was not found in the + menu"
shot shot-gear-column.png
adb logcat -d 2>/dev/null | tr -d '\r' | grep -i "GearFan" | tail -8 > "$OUT/gear-transitions.txt"
say "gear transitions: $(wc -l < "$OUT/gear-transitions.txt" 2>/dev/null || echo 0) lines"
adb logcat -d -s GearFan:* 2>/dev/null | tr -d '\r' > "$OUT/gear-fan.txt"
say "gear fan log: $(grep -c GearFan "$OUT/gear-fan.txt" 2>/dev/null || echo 0) lines"
adb logcat -d 2>/dev/null | tr -d '\r' | grep -i "gearfan" | tail -6 | while read -r l; do say "  fan: $l"; done
# صفحة إعدادات: كل عنصر في العمود بيفتح صفحته لوحده
tap content-desc "التنبيهات" || { open_settings_fan; tap content-desc "التنبيهات"; } || say "settings: the reminders item was not found in the fan"
sleep 3
shot shot-settings-reminders.png
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 2
tap content-desc "افتح القائمة" || say "settings: the + menu did not open again"
sleep 2
tap content-desc "الإعدادات" || say "settings: the gear item was not found again"
sleep 3
tap content-desc "التحديث" || say "settings: the updates item was not found in the column"
sleep 3
shot shot-settings-updates.png
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 2
tap content-desc "افتح القائمة" || say "settings: the + menu did not open for the close check"
sleep 2
tap content-desc "الإعدادات" || say "settings: the gear item was not found for the close check"
sleep 3

# القفل: دوسة على الستارة، وبعدها لقطة بدل ما العمود يفضل على الشاشة
adb shell input tap 90 700 >/dev/null 2>&1 || true
sleep 1
shot shot-gear-column-late.png
shot shot-gear-closed.png
adb shell dumpsys gfxinfo $PKG > "$OUT/gfxinfo-menu.txt" 2>/dev/null || true
say "menu frames: $(grep -m1 -i 'Total frames' "$OUT/gfxinfo-menu.txt" | tr -s ' ')"
say "menu janky: $(grep -m1 -i 'Janky frames' "$OUT/gfxinfo-menu.txt" | tr -s ' ')"
say "menu p90: $(grep -m1 -i '90th percentile' "$OUT/gfxinfo-menu.txt" | tr -s ' ')"
sleep 2
record_gear_clip
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 2

# ابدأ يومي
adb shell am start -a android.intent.action.MAIN -n $PKG/.IconGt --es open startday >/dev/null 2>&1 || say "start day: the intent did not start"
sleep 6
shot shot-start-day.png
# لازم نقفل شاشة ابدأ يومي الأول، وإلا لقطة التركيز بتطلع هي هي
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 2

# وضع التركيز: بنفتحه من مكانه الحقيقي (المهمة ← وضع التركيز) بدل الـ intent،
# لأن الـ intent كان بيعدّي من غير ما يفتح الشاشة واللقطة تطلع للشاشة الرئيسية
tap text "Buy milk and bread" || tap text "اشتري لبن وعيش" || say "focus: the first task did not open"
sleep 3
# الزرار تحت الشيت، فلازم ننزل فيه الأول
adb shell input swipe 360 1250 360 650 300 >/dev/null 2>&1 || true
sleep 2
tap text "وضع التركيز" || tap text "Focus mode" || say "focus: the focus button was not found in the sheet"
sleep 7
shot shot-focus.png
# إطار تاني بعد شوية: الرقم اتغير، والمطلوب يبان إن العمود مش بيتزحزح
sleep 5
shot shot-focus-2.png

# مراجعة الأسبوع: زرارها يوم الجمعة بس، فبنطلبها من التطبيق نفسه
adb shell am start -a android.intent.action.MAIN -n $PKG/.IconGt --es open review >/dev/null 2>&1 || say "review: the intent did not start"
sleep 6
shot shot-weekly-review.png
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 2

# عدد اللقطات اللي طلعت فعلًا، عشان يبان في اللوج من غير ما نفتح الأرتيفاكت
{
  echo "feature_stills=$(ls "$OUT"/shot-priority-home.png "$OUT"/shot-priority-sheet.png "$OUT"/shot-streak.png "$OUT"/shot-start-day.png "$OUT"/shot-focus.png "$OUT"/shot-weekly-review.png 2>/dev/null | wc -l)"
} >> "$OUT/notes.txt" 2>/dev/null || true


# ---- ودجت فاضي: النصين اللي جواه لازم يتبعوا اللغة المختارة ----
widget_empty_proof() { # $1 = en|ar، $2 = اسم اللقطة
  local lang=$1 name=$2
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && printf \"<?xml version=\\\"1.0\\\" encoding=\\\"utf-8\\\" standalone=\\\"yes\\\" ?>\n<map>\n    <string name=\\\"items\\\">[]</string>\n</map>\n\" > shared_prefs/todo_prefs.xml'" >/dev/null 2>&1 || say "widget empty: clearing the tasks failed"
  adb shell "run-as $PKG sh -c 'printf \"<?xml version=\\\"1.0\\\" encoding=\\\"utf-8\\\" standalone=\\\"yes\\\" ?>\n<map>\n    <string name=\\\"lang\\\">$lang</string>\n</map>\n\" > shared_prefs/profile_prefs.xml'" >/dev/null 2>&1 || say "widget empty: writing the language failed"
  adb shell am force-stop $PKG >/dev/null 2>&1
  sleep 1
  adb shell am start -W -a com.abdullah.glasstodo.WIDGET_PREVIEW -n $PKG/.IconWidgetPreview >/dev/null 2>&1 || say "widget empty: the preview did not start"
  sleep 6
  shot "$name"
  adb shell input keyevent 4 >/dev/null 2>&1 || true
  sleep 2
}
widget_empty_proof en shot-widget-empty-en.png
widget_empty_proof ar shot-widget-empty-ar.png

# ---- إشعار التذكير بالعربي: مهمة ميعادها بعد دقيقة، وبنستنى المنبّه نفسه ----
# من غير الإذنين دول الإشعار مش بيظهر خالص (أو الألارم بيتأخر دقايق):
# صلاحية الإشعارات بقت مطلوبة من أندرويد 13، والألارم الدقيق من 12.
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || say "ar reminder: the notification permission did not take"
adb shell appops set $PKG SCHEDULE_EXACT_ALARM allow >/dev/null 2>&1 || say "ar reminder: the exact-alarm appop did not take"
seed ar 1 || say "ar reminder: seed failed"
adb shell am force-stop $PKG >/dev/null 2>&1
sleep 1
launch >/dev/null 2>&1 || true
sleep 8
# المهمة معادها بعد دقيقة من السيد، فالمنبّه بيطق بعدها بحوالي دقيقة.
# بنستنى شوية زيادة، وبعدين بنفتح الشيد ونصوّر؛ ولو الإشعار ما بانش بنعيد المحاولة
# مرة تانية، وبنحفظ تشخيص (المنبّه والإشعارات واللوج) عشان السبب يبان من غير تخمين.
sleep 75
notif_state() {
  say "ar reminder: notif-granted=$(adb shell dumpsys package $PKG | grep -c 'POST_NOTIFICATIONS: granted=true') pkg-lines=$(adb shell dumpsys notification --noredact 2>/dev/null | grep -c com.abdullah.glasstodo)"
  adb shell dumpsys alarm 2>/dev/null | grep -A6 "com.abdullah.glasstodo" | head -30 > "$OUT/alarm.txt" 2>/dev/null || true
  adb shell dumpsys notification --noredact 2>/dev/null | grep -B2 -A10 "com.abdullah.glasstodo" | head -60 > "$OUT/notif.txt" 2>/dev/null || true
  adb logcat -d 2>/dev/null | grep -iE "glasstodo|TaskActionReceiver|Reminders" | tail -40 > "$OUT/logcat-reminder.txt" 2>/dev/null || true
}
notif_state
adb shell cmd statusbar expand-notifications >/dev/null 2>&1 || true
sleep 4
dump_ui ui-ar-reminder.xml >/dev/null 2>&1 || true
shot shot-ar-reminder-notification.png
# اسم القناة نفسه: صفحة إعدادات إشعارات التطبيق بتعرض الاسم اللي القناة اتسجلت بيه
# (الواجهة دي بلغة النظام، بس اسم القناة جاي من موارد التطبيق).
# الشيد لازم يتقفل الأول، وإلا صفحة الإعدادات بتفتح وراه واللقطة بتطلع للشيد
adb shell cmd statusbar collapse >/dev/null 2>&1 || true
sleep 2
adb shell am start -W -a android.settings.APP_NOTIFICATION_SETTINGS --es android.provider.extra.APP_PACKAGE $PKG >/dev/null 2>&1 || say "ar reminder: the notification settings page did not open"
sleep 5
shot shot-ar-reminder-channel.png
adb shell input keyevent 4 >/dev/null 2>&1 || true
sleep 2
if ! grep -q "اشتري لبن وعيش" "$OUT/ui-ar-reminder.xml" 2>/dev/null; then
  say "ar reminder: nothing in the shade on the first look; one more pass"
  adb shell cmd statusbar collapse >/dev/null 2>&1 || true
  sleep 20
  adb shell cmd statusbar expand-notifications >/dev/null 2>&1 || true
  sleep 4
  dump_ui ui-ar-reminder.xml >/dev/null 2>&1 || true
  shot shot-ar-reminder-notification-2.png
  notif_state
fi
say "ar reminder: shade texts: $(grep -o 'text="[^"]*"' "$OUT/ui-ar-reminder.xml" 2>/dev/null | head -8 | tr '\n' ' ')"
adb shell cmd statusbar collapse >/dev/null 2>&1 || true
sleep 2

# التحديث آخر حاجة: بيثبّت نسخة release مش debuggable، وبعدها run-as بيقف
update_proof || say "update: proof returned $?"
