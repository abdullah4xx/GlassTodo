#!/usr/bin/env bash
# Seeds the emulator with a known task list and a placeholder sync config.
#
# Sourced by scripts/record-demo.sh and scripts/verify-bugs.sh so the stills and the bug
# checks always start from the same state. Since the accounts work, the app opens on the
# sign-in screen until it is configured, so the placeholder config is what lets a CI device
# reach the home screen without putting his real password anywhere near the repo.
#
# Call seed after the app has created its prefs dir at least once, with $PKG and $OUT set.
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
      createdAt=now-3000, dueDate=today, tag="work", emoji="\U0001F4E6", time=soon, durationMin=30, repeat=None),
 dict(id="d4", text="Read the Compose docs", done=False, updatedAt=now-2000, deleted=False,
      createdAt=now-2000, dueDate=today, tag="personal", emoji="\U0001F4DA", time=None, durationMin=None, repeat="dow:1,3,5"),
 dict(id="d5", text="Review the sync errors", done=True, updatedAt=now-1000, deleted=False,
      createdAt=now-1000, dueDate=today, tag="work", emoji="\u2705", time=None, durationMin=None, repeat=None),
]
xml = '<?xml version=\'1.0\' encoding=\'utf-8\' standalone=\'yes\' ?>\n<map>\n    <string name="items">%s</string>\n</map>\n' % html.escape(json.dumps(items, ensure_ascii=False), quote=True)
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
