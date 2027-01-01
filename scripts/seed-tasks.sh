#!/usr/bin/env bash
# Seeds the emulator with a known task list and a placeholder sync config.
#
# Sourced by scripts/record-demo.sh and scripts/verify-bugs.sh so the stills and the bug
# checks always start from the same state. Since the accounts work, the app opens on the
# sign-in screen until it is configured, so the placeholder config is what lets a CI device
# reach the home screen without putting his real password anywhere near the repo.
#
# Call seed after the app has created its prefs dir at least once, with $PKG and $OUT set.
seed() { # $1 = en | ar : لغة نصوص المهام في اللقطات، $2 = بعد كام دقيقة (٩ افتراضيًا)
  local TODAY DEV_HHMM NOW_MS SOON LATE SEED_LANG=${1:-en} SOON_MIN=${2:-9}
  TODAY=$(adb shell date +%F | tr -d '\r')
  DEV_HHMM=$(adb shell date +%H:%M | tr -d '\r')
  NOW_MS=$(($(date +%s) * 1000))
  # Times come from the device's own clock, so no timezone guessing is involved.
  # soon = 9 min out (its countdown reads 0:09 and drops to 0:08 while the stills run),
  # late = 12 min ago (the red "متأخر" state and the "Due now" banner).
  SOON=$(python3 -c "import datetime,sys; print((datetime.datetime.strptime(sys.argv[1],'%H:%M')+datetime.timedelta(minutes=int(sys.argv[2]))).strftime('%H:%M'))" "$DEV_HHMM" "$SOON_MIN")
  LATE=$(python3 -c "import datetime,sys; print((datetime.datetime.strptime(sys.argv[1],'%H:%M')-datetime.timedelta(minutes=12)).strftime('%H:%M'))" "$DEV_HHMM")
  say "device time $DEV_HHMM -> soon=$SOON late=$LATE"
  python3 - "$TODAY" "$NOW_MS" "$SOON" "$LATE" "$SEED_LANG" <<'PY'
import json, sys, html
today, now, soon, late, lang = sys.argv[1], int(sys.argv[2]), sys.argv[3], sys.argv[4], sys.argv[5]
# مهام يومية عادية، مش مهام شغل على مشروع: اللي بيشوف صفحة تطبيق مهام لازم
# يشوف يومه هو، وكلها في تصنيف واحد عشان الودجت يبقى هادي
EN = {
 "d1": "Buy milk and bread", "d2": "Call mom",
 "d3": "Book a dentist appointment", "d4": "Gym at seven", "d5": "Pay the electricity bill",
}
AR = {
 "d1": "اشتري لبن وعيش", "d2": "أكلّم ماما",
 "d3": "أحجز عند الدكتور", "d4": "الجيم الساعة ٧", "d5": "أدفع فاتورة الكهربا",
}
T = AR if lang == "ar" else EN
items = [
 dict(id="d1", text=T["d1"], done=False, updatedAt=now-5000, deleted=False,
      createdAt=now-5000, dueDate=today, tag="home", emoji="\U0001F6E0", time=soon, durationMin=45, repeat=None, priority=1),
 dict(id="d2", text=T["d2"], done=False, updatedAt=now-4000, deleted=False,
      createdAt=now-4000, dueDate=today, tag="home", emoji="\U0001F95B", time=None, durationMin=None, repeat=None),
 dict(id="d3", text=T["d3"], done=False, updatedAt=now-3000, deleted=False,
      createdAt=now-3000, dueDate=today, tag="home", emoji="\U0001F4E6", time=soon, durationMin=30, repeat=None, priority=2),
 dict(id="d4", text=T["d4"], done=False, updatedAt=now-2000, deleted=False,
      createdAt=now-2000, dueDate=today, tag="home", emoji="\U0001F4DA", time=None, durationMin=None, repeat="dow:1,3,5"),
 dict(id="d5", text=T["d5"], done=True, updatedAt=now-1000, deleted=False,
      createdAt=now-1000, dueDate=today, tag="home", emoji="\u2705", time=None, durationMin=90, repeat=None,
      doneAt=now-60000),
]
# المهمة المتكررة: خمس مرات ورا بعض خلصت، عشان شبكة النقط تبان منوّرة في اللقطة
_d4 = items[3]
# التواريخ بتتحسب من أيام التكرار نفسها (اتنين/أربع/جمعة) مش من "قبل كام يوم":
# لو كتبنا تواريخ مش من أيام المهمة، شبكة النقط ما بتلاقي حاجة تنوّرها.
import datetime as _dt
_days, _d = [], _dt.date.today()
while len(_days) < 9:
    if _d.weekday() in (0, 2, 4):   # الاتنين، الأربع، الجمعة
        _days.append(_d)
    _d -= _dt.timedelta(days=1)
# آخر تلات مرات خلصت، اللي قبلهم فاتت (عشان "فات مرة" يبان)، واللي قبلهم خلصت تاني
_d4["doneOn"] = ",".join(sorted(d.isoformat() for i, d in enumerate(_days) if i < 3 or i in (4, 5)))
# المهمة المتكررة لازم تكون بدأت قبل النهاردة، وإلا نافذة السلسلة بتبدأ النهاردة
# ومالهاش أي يوم فات تنوّره (occursOn بترفض أي يوم قبل dueDate).
_d4["dueDate"] = (_dt.date.today() - _dt.timedelta(days=24)).isoformat()
# ومهمة اتأجلت تلات مرات، عشان مراجعة الأسبوع تلاقي حاجة تقولها
items[1]["postponed"] = 4
cats = [{"id": "home", "name": ("بيت" if lang == "ar" else "Home"),
         "color": "#7F9BC4", "icon": "home", "position": 0}]
xml = ('<?xml version=\'1.0\' encoding=\'utf-8\' standalone=\'yes\' ?>\n<map>\n'
       '    <string name="items">%s</string>\n    <string name="categories">%s</string>\n</map>\n'
       % (html.escape(json.dumps(items, ensure_ascii=False), quote=True),
          html.escape(json.dumps(cats, ensure_ascii=False), quote=True)))
open("/tmp/todo_prefs.xml", "w", encoding="utf-8").write(xml)
PY
  # سيرفر المزامنة في الـ CI هو stub محلي (scripts/stub-sync.py) بيرد ردود سليمة،
  # فالتطبيق بيوصل حالة "متزامن" من غير حساب حقيقي ومن غير توكن حقيقي.
  cat > /tmp/sync_prefs.xml <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="url">http://10.0.2.2:${STUB_PORT:-8765}</string>
    <string name="token">stub-token</string>
    <string name="user">demo.noor</string>
    <!-- تقويم للقراءة بس: ملف iCal حقيقي على https، مش سيرفر وهمي، عشان اللقطة
         تبيّن نتيجة الاستيراد فعلًا. SecurePrefs بتقرا من العادي لو المشفّر فاضي. -->
    <string name="ics_url">https://abdullah4xx.github.io/GlassTodo/qa-calendar.ics</string>
</map>
XML
  # الاسم في التحية: مش اسمه في اللقطات، ولغة الواجهة من نفس الوسيط
  local NAME
  if [ "$SEED_LANG" = "ar" ]; then NAME="نور"; else NAME="Noor"; fi
  printf '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map>\n    <string name="lang">%s</string>\n    <string name="name">%s</string>\n</map>\n' "$SEED_LANG" "$NAME" > /tmp/profile_prefs.xml
  adb push /tmp/profile_prefs.xml /data/local/tmp/profile_prefs.xml >/dev/null 2>&1
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/profile_prefs.xml shared_prefs/profile_prefs.xml'" >/dev/null 2>&1 \
    || say "WARN: seeding the display name failed"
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
  # مهمة مربوطة بحدث من التقويم: الربط نفسه بيتحفظ في prefs عادي، فبيتكتب هنا
  cat > /tmp/calendar_prefs.xml <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
    <string name="links">d1|qa-timed-1</string>
</map>
XML
  adb push /tmp/calendar_prefs.xml /data/local/tmp/calendar_prefs.xml >/dev/null 2>&1
  adb shell "run-as $PKG sh -c 'mkdir -p shared_prefs && cp /data/local/tmp/calendar_prefs.xml shared_prefs/calendar_prefs.xml'" \
    || say "WARN: seeding the calendar link failed"
}
