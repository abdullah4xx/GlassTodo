/* GlassTodo — web app. Every string lives in STR (ar + en). */
(() => {
  "use strict";

  const $ = (id) => document.getElementById(id);
  const base = () => location.origin;
  const esc = (s) => String(s == null ? "" : s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  const dkey = (d) => d.getFullYear() + "-" + String(d.getMonth() + 1).padStart(2, "0") + "-" + String(d.getDate()).padStart(2, "0");
  const addDays = (n) => { const d = new Date(); d.setHours(12, 0, 0, 0); d.setDate(d.getDate() + n); return d; };
  const todayKey = () => dkey(new Date());
  const uuid = () => (crypto.randomUUID ? crypto.randomUUID()
    : "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, c => { const r = Math.random() * 16 | 0; return (c === "x" ? r : (r & 3 | 8)).toString(16); }));

  /* ---------------- strings ---------------- */
  const STR = {
    ar: {
      dir: "rtl", locale: "ar-EG-u-nu-latn",
      appName: "GlassTodo",
      signInTitle: "سجّل دخولك", signInSub: "ادخل باسم المستخدم وكلمة السر بتوعك.",
      signUpTitle: "اعمل حساب جديد", signUpSub: "اختار اسم مستخدم وكلمة سر، واكتب كود الدعوة. كل حساب ليه مهامه لوحده.",
      username: "اسم المستخدم", password: "كلمة السر", displayName: "الاسم (اختياري)", invite: "كود الدعوة",
      signIn: "دخول", signUp: "اعمل الحساب", toSignUp: "معنديش حساب — أعمل حساب جديد", toSignIn: "عندي حساب — دخول",
      errEmpty: "اكتب اسم المستخدم وكلمة السر", errWeak: "كلمة السر لازم ٨ حروف على الأقل",
      errInvite: "اكتب كود الدعوة", network: "مش قادر أوصل للسيرفر، اتأكد من النت",
      genericErr: "مش نافع، جرّب تاني", sessionEnded: "الجلسة انتهت، سجّل دخول تاني",
      username_taken: "الاسم ده محجوز، جرّب غيره",
      bad_username: "اسم المستخدم حروف إنجليزي أو أرقام أو . _ - من ٣ لـ ٣٢ حرف",
      weak_password: "كلمة السر لازم ٨ حروف على الأقل",
      invalid_credentials: "اسم المستخدم أو كلمة السر غلط",
      too_many_attempts: "محاولات كتير غلط — استنى ربع ساعة وجرّب تاني",
      invite_required: "اكتب كود الدعوة", invite_invalid: "كود الدعوة غلط", signup_closed: "التسجيل مقفول دلوقتي",
      today: "اليوم", all: "كل المهام", calendar: "التقويم", stats: "الإحصائيات", activity: "النشاط", profile: "حسابي",
      hello: "أهلاً", helloName: "أهلاً {n}",
      heroToday: "عندك {n} مهمة النهاردة", heroOne: "عندك مهمة واحدة النهاردة", heroNone: "مفيش مهام النهاردة",
      heroLate: "و{n} متأخرة", heroDone: "{n} خلصت النهاردة",
      tasks: "مهام", open: "مفتوحة", doneSection: "خلصت", showDone: "اعرض", hideDone: "اخفي",
      allTasks: "كل المهام", empty: "مفيش حجر هنا", emptyList: "مفيش مهام هنا — اضغط + وزوّد واحدة",
      search: "دوّر على مهمة", searchEmpty: "مفيش نتايج",
      addTask: "مهمة جديدة", editTask: "تعديل المهمة", save: "حفظ", cancel: "إلغاء", delete: "حذف المهمة",
      taskTitle: "اسم المهمة", notes: "ملاحظات (اختياري)",
      day: "اليوم", time: "الساعة", duration: "المدة", repeat: "التكرار", priority: "الأولوية", category: "التصنيف",
      durNone: "بدون", repOnce: "مرة واحدة", repDaily: "كل يوم", repWeekly: "كل أسبوع", repMonthly: "كل شهر",
      prio0: "عادية", prio1: "منخفضة", prio2: "مهمة", prio3: "عاجلة",
      noCat: "بدون تصنيف", allCats: "الكل",
      wroteTask: "اكتب اسم المهمة", added: "اتضافت", edited: "اتعدّلت", delFailed: "الحذف ماتمش، جرّب تاني",
      toggleFailed: "التعديل ماتحفظش، جرّب تاني", deleted: "اتحذفت", confirmDelete: "تحذف المهمة دي؟",
      todayShort: "النهاردة", tomorrow: "بكرة", yesterday: "امبارح", late: "متأخرة",
      language: "اللغة", arabic: "عربي", english: "English",
      account: "الحساب", changePassword: "غيّر كلمة السر", currentPass: "كلمة السر الحالية", newPass: "كلمة السر الجديدة",
      passHint: "تغيير كلمة السر بيلغي كل التوكنات، والتطبيق هيسألك تدخل تاني.",
      passChanged: "اتغيرت", passWrong: "كلمة السر الحالية غلط", passShort: "كلمة السر الجديدة لازم ٨ حروف",
      inviteNone: "مفيش كود دعوة دلوقتي. أي حد بيعمل حساب جديد محتاج كود، وبتحدده من هنا.",
      inviteSection: "كود الدعوة", inviteHint: "أي حد بيعمل حساب جديد لازم يكتب الكود ده. غيّره وقت ما تحب، والقديم بيبطل على طول.",
      newCode: "كود جديد", changeCode: "غيّر الكود", codeShort: "الكود ٦ حروف أو أكتر", codeChanged: "اتغير",
      notifications: "الإشعارات", pushHint: "إشعارات الويب بتوصل وأنت مش فاتح الصفحة. على الآيفون لازم تضيف الصفحة للشاشة الرئيسية الأول.",
      pushOn: "الإشعارات شغالة — اقفلها", pushOff: "شغّل الإشعارات", pushNo: "المتصفح ده مش بيدعم الإشعارات",
      pushDenied: "المتصفح رافض الإشعارات — فعّلها من إعدادات الموقع",
      tokens: "التوكنات الشخصية", tokHint: "توكن لحسابك انت بس، تقدر تلغيه في أي وقت. القيمة بتظهر مرة واحدة.",
      tokName: "اسم التوكن", tokCreate: "اعمل توكن", tokRevoke: "إلغاء", tokNone: "مفيش توكنات لسه.",
      tokMade: "التوكن: {t}", tokCopy: "انسخه دلوقتي — مش هيظهر تاني",
      signOut: "تسجيل الخروج",
      statsAll: "كل المهام", statsOpen: "مفتوحة", statsDone: "منجزة", statsStreak: "سلسلة إنجاز",
      days: "يوم", week7: "آخر ٧ أيام", byCat: "بالتصنيف", noData: "مفيش بيانات لسه",
      catNone: "مفيش تصنيفات لسه — اعمل واحد تحت.",
      actEmpty: "مفيش نشاط لسه.",
      actCreated: "أضاف مهمة", actUpdated: "عدّل مهمة", actCompleted: "خلّص مهمة", actDeleted: "مسح مهمة",
      subtasks: "خطوات", add: "إضافة", attachments: "المرفقات", upload: "ارفع ملف",
      del: "حذف", cats: "التصنيفات",
      select: "تحديد", selDone: "تم", selNone: "اختار مهمة واحدة على الأقل", selected: "محدد: {n}",
      bDone: "نجز", bUndo: "ارجع", bArchive: "أرشف", bDelete: "امسح", bMove: "نقل لتصنيف…", bNone: "بدون تصنيف", bCancel: "إلغاء",
      backup: "نسخة احتياطية", backupHint: "نزّل كل بياناتك، أو استورد ملف JSON. الاستيراد بيضيف الناقص ويحدّث الأحدث ومش بيمسح حاجة.",
      impLabel: "استيراد JSON", impOk: "اتضاف {t} مهمة و {c} تصنيف", impBad: "الملف مش صالح",
      hooks: "الويبهوكس", hooksHint: "لما مهمة تتضاف أو تتعدل أو تتنجز، السيرفر بيبعت POST للرابط بتوقيع HMAC في الهيدر X-GT-Signature.",
      hookUrl: "رابط الويبهوك", hookAdd: "ضيف ويبهوك", hookNone: "مفيش ويبهوكس.", hookLast: "آخر رد",
      hookSecret: "السر ده بيتوقّع بيه كل طلب (HMAC-SHA256 في X-GT-Signature).",
      catColor: "اللون", catIcon: "الأيقونة", catSaveAdd: "ضيف التصنيف", catSaveEdit: "احفظ التعديل",
      catDelQ: "تحذف تصنيف \"{n}\"؟ المهام بتاعته هتفضل موجودة من غير تصنيف.", catNameQ: "اكتب اسم التصنيف", catsHint: "التصنيفات بتظهر كشرايط فوق المهام. امسح تصنيف ومهامه بتفضل زي ما هي.", catName: "اسم التصنيف", catAdd: "أضف",
      attBig: "الملف أكبر من ١ ميجا", subEmpty: "مفيش خطوات",
      actCategory: "تصنيف", actToken: "توكن", actImport: "استورد بيانات", actAttach: "مرفق", actBulk: "تعديل جماعي",
      netLoad: "بيتم التحميل", netSave: "بيتحفظ", netSignIn: "بيتم الدخول", netSync: "بيتزامن",
      netUpload: "بيترفع", netImport: "بيتستورد", netSend: "بيبعت",
      netOffline: "مش قادر أوصل للسيرفر — هيعيد المحاولة", kb: "ك.ب",
      avatarAdd: "ضيف صورة", avatarChange: "غيّر الصورة", avatarRemove: "امسح الصورة",
      avatarBig: "الصورة كبيرة — جرّب صورة أصغر", avatarBad: "الملف ده مش صورة",
    },
    en: {
      dir: "ltr", locale: "en-GB",
      appName: "GlassTodo",
      signInTitle: "Sign in", signInSub: "Use your username and password.",
      signUpTitle: "Create an account", signUpSub: "Pick a username and password, and enter your invite code. Each account keeps its own tasks.",
      username: "Username", password: "Password", displayName: "Name (optional)", invite: "Invite code",
      signIn: "Sign in", signUp: "Create account", toSignUp: "No account — create one", toSignIn: "I have an account — sign in",
      errEmpty: "Enter your username and password", errWeak: "Password must be at least 8 characters",
      errInvite: "Enter the invite code", network: "Can't reach the server. Check your connection.",
      genericErr: "That didn't work. Try again.", sessionEnded: "Your session ended. Sign in again.",
      username_taken: "That username is taken", bad_username: "Use 3–32 letters, numbers, or . _ -",
      weak_password: "Password must be at least 8 characters", invalid_credentials: "Wrong username or password",
      too_many_attempts: "Too many tries. Wait 15 minutes.",
      invite_required: "Enter the invite code", invite_invalid: "That invite code is wrong", signup_closed: "Sign-ups are closed right now",
      today: "Today", all: "All tasks", calendar: "Calendar", stats: "Stats", activity: "Activity", profile: "Profile",
      hello: "Hello", helloName: "Hello, {n}",
      heroToday: "{n} tasks today", heroOne: "One task today", heroNone: "Nothing due today",
      heroLate: "{n} overdue", heroDone: "{n} done today",
      tasks: "Tasks", open: "open", doneSection: "Done", showDone: "Show", hideDone: "Hide",
      allTasks: "All tasks", empty: "Nothing here", emptyList: "No tasks here — tap + to add one",
      search: "Search tasks", searchEmpty: "No matches",
      addTask: "New task", editTask: "Edit task", save: "Save", cancel: "Cancel", delete: "Delete task",
      taskTitle: "Task name", notes: "Notes (optional)",
      day: "Day", time: "Time", duration: "Duration", repeat: "Repeat", priority: "Priority", category: "Category",
      durNone: "None", repOnce: "Once", repDaily: "Daily", repWeekly: "Weekly", repMonthly: "Monthly",
      prio0: "Normal", prio1: "Low", prio2: "Important", prio3: "Urgent",
      noCat: "No category", allCats: "All",
      wroteTask: "Name the task first", added: "Added", edited: "Saved", delFailed: "Delete failed. Try again.",
      toggleFailed: "Couldn't save. Try again.", deleted: "Deleted", confirmDelete: "Delete this task?",
      todayShort: "Today", tomorrow: "Tomorrow", yesterday: "Yesterday", late: "Overdue",
      language: "Language", arabic: "عربي", english: "English",
      account: "Account", changePassword: "Change password", currentPass: "Current password", newPass: "New password",
      passHint: "Changing your password signs out other sessions and revokes every token. The app will ask you to sign in again.",
      passChanged: "Changed", passWrong: "Current password is wrong", passShort: "New password must be at least 8 characters",
      inviteNone: "No invite code is set right now. Anyone creating an account needs one; set it here.",
      inviteSection: "Invite code", inviteHint: "Anyone creating an account needs this code. Change it whenever you like; the old one stops working immediately.",
      newCode: "New code", changeCode: "Change code", codeShort: "Use at least 6 characters", codeChanged: "Changed",
      notifications: "Notifications", pushHint: "Web notifications arrive while the page is closed. On iPhone, add the page to your home screen first.",
      pushOn: "Notifications are on — turn off", pushOff: "Turn on notifications", pushNo: "This browser doesn't support notifications",
      pushDenied: "Notifications are blocked — allow them in site settings",
      tokens: "Personal tokens", tokHint: "A token for your account only. Revoke it any time. The value shows once.",
      tokName: "Token name", tokCreate: "Create token", tokRevoke: "Revoke", tokNone: "No tokens yet.",
      tokMade: "Token: {t}", tokCopy: "Copy it now — it won't show again",
      signOut: "Sign out",
      statsAll: "All tasks", statsOpen: "Open", statsDone: "Done", statsStreak: "Streak",
      days: "days", week7: "Last 7 days", byCat: "By category", noData: "No data yet",
      catNone: "No categories yet — make one below.",
      actEmpty: "No activity yet.",
      actCreated: "added a task", actUpdated: "edited a task", actCompleted: "completed a task", actDeleted: "deleted a task",
      subtasks: "Steps", add: "Add", attachments: "Attachments", upload: "Upload file",
      del: "Delete", cats: "Categories",
      select: "Select", selDone: "Done", selNone: "Pick at least one task", selected: "{n} selected",
      bDone: "Done", bUndo: "Undo", bArchive: "Archive", bDelete: "Delete", bMove: "Move to…", bNone: "No category", bCancel: "Cancel",
      backup: "Backup", backupHint: "Download all your data, or import a JSON file. Import adds what is missing and updates what is newer; it never deletes.",
      impLabel: "Import JSON", impOk: "Imported {t} tasks and {c} categories", impBad: "That file is not valid",
      hooks: "Webhooks", hooksHint: "When a task is added, edited or completed, the server POSTs to this URL with an HMAC signature in X-GT-Signature.",
      hookUrl: "Webhook URL", hookAdd: "Add webhook", hookNone: "No webhooks yet.", hookLast: "last response",
      hookSecret: "Sign every request with this secret (HMAC-SHA256 in X-GT-Signature).",
      catColor: "Colour", catIcon: "Icon", catSaveAdd: "Add category", catSaveEdit: "Save changes",
      catDelQ: "Delete \"{n}\"? Its tasks stay, without a category.", catNameQ: "Name the category", catsHint: "Categories show up as chips above your tasks. Deleting one keeps its tasks.", catName: "Category name", catAdd: "Add",
      attBig: "That file is over 1 MB", subEmpty: "No steps yet",
      actCategory: "category", actToken: "token", actImport: "imported data", actAttach: "attachment", actBulk: "bulk edit",
      netLoad: "Loading", netSave: "Saving", netSignIn: "Signing in", netSync: "Syncing",
      netUpload: "Uploading", netImport: "Importing", netSend: "Sending",
      netOffline: "Can't reach the server — retrying", kb: "KB",
      avatarAdd: "Add photo", avatarChange: "Change photo", avatarRemove: "Remove photo",
      avatarBig: "That image is too big — try a smaller one", avatarBad: "That file isn't an image",
    },
  };

  let LANG = localStorage.getItem("gt_lang") === "en" ? "en" : "ar";
  const AR_DIGITS = ["٠", "١", "٢", "٣", "٤", "٥", "٦", "٧", "٨", "٩"];
  const num = (v) => LANG === "ar" ? String(v).replace(/[0-9]/g, (d) => AR_DIGITS[+d]) : String(v);
  const t = (k, vars) => {
    let s = (STR[LANG][k] != null ? STR[LANG][k] : STR.ar[k]) || k;
    if (vars) for (const kk in vars) s = s.replace("{" + kk + "}", vars[kk]);
    return s;
  };

  /* ---------------- state ---------------- */
  /* أيقونات التصنيفات: خطوط بس، زي التطبيق. المفتاح هو اللي بيتخزن في عمود icon. */
  const ICON_SVG = {
    briefcase: '<rect x="3" y="7" width="18" height="13" rx="2.5"/><path d="M9 7V5.2A2.2 2.2 0 0 1 11.2 3h1.6A2.2 2.2 0 0 1 15 5.2V7"/><path d="M3 12.5h18"/>',
    cart: '<path d="M6 8h12l-1.2 12H7.2L6 8z"/><path d="M9 8V6a3 3 0 0 1 6 0v2"/>',
    person: '<circle cx="12" cy="8" r="3.4"/><path d="M5 20c0-3.6 3.1-6 7-6s7 2.4 7 6"/>',
    basket: '<path d="M4 10h16l-1.7 8.2H5.7L4 10z"/><path d="M8.5 10 11 4M15.5 10 13 4"/>',
    book: '<path d="M4 5.6A2.6 2.6 0 0 1 6.6 3H19v14.4H6.6A2.6 2.6 0 0 0 4 20V5.6Z"/><path d="M4 18.4A2.6 2.6 0 0 1 6.6 16H19"/>',
    home: '<path d="M4 11.4 12 4l8 7.4"/><path d="M6.6 10.4V20h10.8v-9.6"/>',
    heart: '<path d="M12 20s-7-4.4-7-9a3.9 3.9 0 0 1 7-2.3A3.9 3.9 0 0 1 19 11c0 4.6-7 9-7 9Z"/>',
    star: '<path d="m12 4 2.5 5.2 5.5.7-4 3.9 1 5.5-5-2.7-5 2.7 1-5.5-4-3.9 5.5-.7L12 4Z"/>',
    flag: '<path d="M6 21V4"/><path d="M6 4h11l-2.2 4L17 12H6"/>',
  };
  // مفاتيح قديمة كانت بأسماء التصنيفات الافتراضية
  const ICON_ALIAS = { work: "briefcase", shopping: "cart", personal: "person" };
  const ICON_KEYS = ["briefcase", "cart", "person", "book", "home", "heart", "star", "flag"];
  const iconKey = (v) => {
    const k = String(v || "").trim().toLowerCase();
    const key = ICON_ALIAS[k] || k;
    return ICON_SVG[key] ? key : "basket";
  };
  const iconSvg = (v, cls) => '<svg viewBox="0 0 24 24" class="' + (cls || "ci") + '">' + ICON_SVG[iconKey(v)] + "</svg>";
  const catSvg = (v) => iconSvg(v, "ci");

  const S = {
    user: null, todos: [], cats: [], view: "today", selDay: todayKey(), tagF: "", q: "",
    editId: null, draft: null, timer: null, calMonth: new Date(), stats: null, tokens: [], pushSub: null,
    showDone: false, bulk: false, sel: new Set(), catEdit: null, catDraft: { color: "#7C9CF5", icon: "basket" },
  };

  /* ---------------- شبكة: تقدّم حقيقي ----------------
     رقم بالنسبة المئوية بس لما نكون عارفين الإجمالي فعلاً: Content-Length لرد مش مضغوط،
     أو بايتات الرفع. لو الإجمالي مش معروف بنقول بنعمل إيه من غير رقم مخترع. */
  const NET = (() => {
    const jobs = new Map();
    let seq = 0, hideT = null, failT = null, revealed = null;

    const root = () => document.getElementById("net");
    const fillEl = () => document.getElementById("netFill");
    const pillEl = () => document.getElementById("netPill");

    function hide() {
      clearTimeout(hideT);
      hideT = setTimeout(() => {
        if (jobs.size || failT) return;
        root().classList.remove("on");
        fillEl().style.width = "0";
        pillEl().classList.add("hidden");
      }, 380);
    }

    function paint() {
      const list = [...jobs.values()].filter((j) => !j.quiet || j.shown);
      if (!list.length) { hide(); return; }
      clearTimeout(hideT);
      root().classList.add("on");
      const known = list.every((j) => j.total > 0);
      const got = list.reduce((a, j) => a + j.got, 0);
      const total = list.reduce((a, j) => a + (j.total || 0), 0);
      const pct = known && total ? Math.max(0, Math.min(100, Math.round((got / total) * 100))) : null;
      const f = fillEl();
      f.classList.toggle("indet", pct === null);
      if (pct !== null) f.style.width = Math.max(3, pct) + "%";
      document.getElementById("netTxt").textContent = t(list[0].label);
      document.getElementById("netPct").textContent =
        pct !== null ? num(pct) + "%" : (got >= 1024 ? num(Math.round(got / 1024)) + " " + t("kb") : "");
      const p = pillEl();
      p.classList.remove("hidden", "err");
    }

    function begin(label, opts) {
      const id = ++seq;
      const j = { label: label || "netLoad", got: 0, total: 0, quiet: !!(opts && opts.quiet), shown: !(opts && opts.quiet) };
      jobs.set(id, j);
      if (j.quiet) {
        // البول الصامت مايظهرش إلا لو الطلب اتأخر فعلاً، عشان الشريط مايرمش كل ٣٠ ثانية
        j.timer = setTimeout(() => { if (jobs.has(id)) { j.shown = true; paint(); } }, 650);
      }
      paint();
      return id;
    }

    function bytes(id, got, total) {
      const j = jobs.get(id);
      if (!j) return;
      j.got = got;
      // لو الإجمالي أقل من اللي استلمناه فعلاً (رد مضغوط) نعتبره مجهول بدل ما نكدب
      j.total = total > 0 && got <= total ? total : 0;
      paint();
    }

    function end(id) {
      const j = jobs.get(id);
      if (!j) return;
      clearTimeout(j.timer);
      jobs.delete(id);
      paint();
    }

    function fail(label) {
      clearTimeout(failT);
      root().classList.add("on");
      const f = fillEl();
      f.classList.remove("indet");
      f.style.width = "0";
      const p = pillEl();
      p.classList.remove("hidden");
      p.classList.add("err");
      document.getElementById("netTxt").textContent = t(label || "netOffline");
      document.getElementById("netPct").textContent = "";
      failT = setTimeout(() => { failT = null; p.classList.remove("err"); hide(); }, 4000);
    }

    return { begin, bytes, end, fail };
  })();

  // رد بيقرا بالبايت، فالنسبة بتتحرك مع اللي وصل فعلاً
  async function readBody(res, id) {
    // الخادم بيقول طول الرد بعد فك الضغط؛ لو مش موجود نستخدم Content-Length لرد مش مضغوط
    const declared = Number(res.headers.get("x-gt-body-bytes")) || 0;
    const enc = res.headers.get("content-encoding");
    const total = declared || (enc ? 0 : (Number(res.headers.get("content-length")) || 0));
    if (!res.body || !res.body.getReader) return res.json();
    const reader = res.body.getReader();
    const chunks = [];
    let got = 0;
    for (;;) {
      const { done, value } = await reader.read();
      if (done) break;
      if (value && value.byteLength) {
        chunks.push(value);
        got += value.byteLength;
        NET.bytes(id, got, total);
      }
    }
    if (!got) return null;
    const buf = new Uint8Array(got);
    let off = 0;
    for (const c of chunks) { buf.set(c, off); off += c.byteLength; }
    const text = new TextDecoder().decode(buf);
    return text ? JSON.parse(text) : null;
  }

  async function api(method, path, body, opts) {
    const o = opts || {};
    const id = NET.begin(o.label || (method === "GET" ? "netLoad" : "netSave"), { quiet: o.quiet });
    try {
      const res = await fetch(base() + path, {
        method, credentials: "same-origin",
        headers: body ? { "Content-Type": "application/json" } : {},
        body: body ? JSON.stringify(body) : undefined,
      });
      if (res.status === 401) {
        // 401 بيجي كمان لما كلمة السر الحالية تكون غلط — مش معناها إن الجلسة خلصت
        let j = null;
        try { j = await res.json(); } catch {}
        const code = j && j.error;
        if (code && code !== "unauthorized" && STR[LANG][code]) throw new Error(code);
        logout(true);
        throw new Error("unauthorized");
      }
      if (!res.ok) {
        let msg = "HTTP " + res.status;
        try { const j = await res.json(); if (j && j.error) msg = j.error; } catch {}
        throw new Error(msg);
      }
      if (res.status === 204) return null;
      return await readBody(res, id);
    } finally { NET.end(id); }
  }

  // رفع: النسبة من بايتات اللي اتبعتت فعلاً (XMLHttpRequest بيقولها)
  function apiUpload(method, path, body, label) {
    return new Promise((resolve, reject) => {
      const id = NET.begin(label || "netUpload");
      const xhr = new XMLHttpRequest();
      xhr.open(method, base() + path, true);
      xhr.withCredentials = true;
      xhr.setRequestHeader("Content-Type", "application/json");
      const payload = JSON.stringify(body);
      xhr.upload.onprogress = (e) => { if (e.lengthComputable) NET.bytes(id, e.loaded, e.total); };
      xhr.onload = () => {
        NET.end(id);
        if (xhr.status === 401) { logout(true); return reject(new Error("unauthorized")); }
        if (xhr.status >= 200 && xhr.status < 300) {
          let j = null;
          try { j = JSON.parse(xhr.responseText || "null"); } catch {}
          return resolve(j);
        }
        let msg = "HTTP " + xhr.status;
        try { const j = JSON.parse(xhr.responseText); if (j && j.error) msg = j.error; } catch {}
        reject(new Error(msg));
      };
      xhr.onerror = () => { NET.end(id); reject(new Error("network")); };
      xhr.ontimeout = () => { NET.end(id); reject(new Error("network")); };
      xhr.send(payload);
    });
  }

  // زرار بيبان إنه شغال، ومن غير ما نكدب عليه رقم
  function busy(btn, on, label) {
    if (!btn) return;
    if (on) {
      if (btn.dataset.old == null) btn.dataset.old = btn.innerHTML;
      btn.setAttribute("aria-busy", "true");
      btn.disabled = true;
      if (label) btn.innerHTML = '<span class="bspin"></span>' + esc(label);
    } else {
      btn.removeAttribute("aria-busy");
      btn.disabled = false;
      if (btn.dataset.old != null) { btn.innerHTML = btn.dataset.old; delete btn.dataset.old; }
    }
  }

  function toast(msg) {
    const old = document.querySelector(".toast"); if (old) old.remove();
    const d = document.createElement("div");
    d.className = "toast"; d.textContent = msg;
    document.body.append(d);
    setTimeout(() => d.remove(), 2600);
  }

  /* ---------------- language ---------------- */
  function applyLang(l, rerender) {
    LANG = l === "en" ? "en" : "ar";
    localStorage.setItem("gt_lang", LANG);
    const html = document.documentElement;
    html.lang = LANG; html.dir = STR[LANG].dir;
    document.title = t("appName");
    document.querySelectorAll("[data-i]").forEach((el) => { el.textContent = t(el.dataset.i); });
    document.querySelectorAll("#langSeg button, #authLang button").forEach((b) => b.classList.toggle("on", b.dataset.lang === LANG));
    $("newText").placeholder = t("taskTitle");
    $("desc").placeholder = t("notes");
    $("tokName").placeholder = t("tokName");
    $("inviteNew").placeholder = t("newCode");
    $("curPass").placeholder = t("currentPass");
    $("newPass").placeholder = t("newPass");
    $("search").placeholder = t("search");
    $("subInput").placeholder = t("subtasks");
    $("subAdd").textContent = t("add");
    $("attAdd").textContent = t("upload");
    $("lblCats").textContent = t("cats");
    $("catsHint").textContent = t("catsHint");
    $("catName").placeholder = t("catName");
    $("selBtn").textContent = t("select");
    $("selBtnAll").textContent = t("select");
    $("allTitle").textContent = t("allTasks");
    $("lblBackup").textContent = t("backup");
    $("backupHint").textContent = t("backupHint");
    $("impLabel").textContent = t("impLabel");
    $("lblHooks").textContent = t("hooks");
    $("hooksHint").textContent = t("hooksHint");
    $("hookUrl").placeholder = t("hookUrl");
    $("hookAdd").textContent = t("hookAdd");
    $("catColorLbl").textContent = t("catColor");
    $("catIconLbl").textContent = t("catIcon");
    $("catCancel").textContent = t("cancel");
    drawCatEditor();
    if (S.user) paintAvatar();
    $("signOut").textContent = t("signOut");
    $("lblLanguage").textContent = t("language");
    $("lblAccount").textContent = t("account");
    $("lblInvite").textContent = t("inviteSection");
    $("lblNotify").textContent = t("notifications");
    $("lblTokens").textContent = t("tokens");
    $("passHint").textContent = t("passHint");
    $("inviteHint").textContent = t("inviteHint");
    $("pushHint").textContent = t("pushHint");
    $("tokHint").textContent = t("tokHint");
    if (S.user) { pushState(); if (S.view === "profile") loadTokens(); }
    $("sheetCancel").textContent = t("cancel");
    $("sheetSave").textContent = t("save");
    $("sheetDelete").textContent = t("delete");
    $("chPass").textContent = t("changePassword");
    $("inviteSave").textContent = t("changeCode");
    $("tokCreate").textContent = t("tokCreate");
    if (rerender !== false) {
      setAuthMode(authMode);
      if (S.user) {
        renderAll();
        if (S.view === "stats") loadStats();
        if (S.view === "activity") loadActivity();
        if (S.view === "profile") loadProfile();
      }
    }
  }
  document.querySelectorAll("#langSeg button, #authLang button").forEach((b) => {
    b.onclick = () => applyLang(b.dataset.lang);
  });

  /* ---------------- auth ---------------- */
  let authMode = "login";
  function setAuthMode(m) {
    authMode = m;
    $("authTitle").textContent = m === "signup" ? t("signUpTitle") : t("signInTitle");
    $("authSub").textContent = m === "signup" ? t("signUpSub") : t("signInSub");
    $("inviteWrap").classList.toggle("hidden", m !== "signup");
    $("nameWrap").classList.toggle("hidden", m !== "signup");
    $("authGo").textContent = m === "signup" ? t("signUp") : t("signIn");
    $("authSwitch").textContent = m === "signup" ? t("toSignIn") : t("toSignUp");
    $("password").setAttribute("autocomplete", m === "signup" ? "new-password" : "current-password");
    $("authErr").textContent = "";
  }

  function showApp(on) {
    $("auth").classList.toggle("hidden", on);
    $("app").classList.toggle("hidden", !on);
  }

  async function logout(expired) {
    try { await fetch(base() + "/auth/logout", { method: "POST", credentials: "same-origin" }); } catch {}
    S.user = null; S.todos = []; S.cats = []; clearInterval(S.timer);
    showApp(false); setAuthMode("login");
    if (expired) $("authErr").textContent = t("sessionEnded");
  }

  $("eye").onclick = () => {
    const p = $("password");
    p.type = p.type === "password" ? "text" : "password";
  };

  $("authSwitch").onclick = () => setAuthMode(authMode === "signup" ? "login" : "signup");

  $("authForm").onsubmit = async (e) => {
    e.preventDefault();
    const username = $("username").value.trim();
    const password = $("password").value;
    const err = $("authErr"); err.textContent = "";
    if (!username || !password) { err.textContent = t("errEmpty"); return; }
    if (authMode === "signup" && password.length < 8) { err.textContent = t("errWeak"); return; }
    const invite = $("invite").value.trim();
    if (authMode === "signup" && !invite) { err.textContent = t("errInvite"); return; }
    const btn = $("authGo"); busy(btn, true, t("netSignIn"));
    try {
      const body = { username, password, displayName: $("displayName").value.trim() };
      if (authMode === "signup") body.invite = invite;
      const j = await api("POST", "/auth/" + (authMode === "signup" ? "signup" : "login"), body, { label: "netSignIn" });
      S.user = j.user;
      $("password").value = ""; $("displayName").value = ""; $("invite").value = "";
      start();
    } catch (e) {
      const known = e && e.message && STR[LANG][e.message];
      err.textContent = known ? t(e.message) : (e && e.message === "unauthorized" ? "" : t("genericErr"));
      if (!known && e && e.message !== "unauthorized") err.textContent = t("network");
    }
    finally { busy(btn, false); }
  };

  /* ---------------- navigation ---------------- */
  const VIEWS = ["today", "all", "calendar", "stats", "activity", "profile"];
  function setView(v) {
    S.view = v;
    S.bulk = false; S.sel.clear(); renderBulkBar();
    VIEWS.forEach((x) => $("view-" + x).classList.toggle("hidden", x !== v));
    document.querySelectorAll(".navi").forEach((b) => b.classList.toggle("on", b.dataset.view === v));
    $("fab").classList.toggle("hidden", v === "profile");
    if (v === "stats") loadStats();
    if (v === "activity") loadActivity();
    if (v === "calendar") renderCalendar();
    if (v === "profile") loadProfile();
    if (v === "today" || v === "all") renderList();
  }
  document.querySelectorAll(".navi").forEach((b) => { b.onclick = () => setView(b.dataset.view); });
  $("profileBtn").onclick = () => setView("profile");
  $("avatarBtn").onclick = () => setView("profile");
  $("searchBtn").onclick = () => { setView("all"); setTimeout(() => $("search").focus(), 50); };

  /* ---------------- data ---------------- */
  let firstLoad = true;

  function showSkeleton() {
    const el = $("cards");
    if (!el || S.todos.length) return;
    el.dataset.skel = "1";
    el.innerHTML = '<div class="skel"></div><div class="skel"></div><div class="skel"></div>';
  }
  function hideSkeleton() {
    const el = $("cards");
    if (!el) return;
    delete el.dataset.skel;
    el.querySelectorAll(".skel").forEach((n) => n.remove());
  }

  async function load(opts) {
    const quiet = !!(opts && opts.quiet);
    if (firstLoad) showSkeleton();
    try {
      const [todos, cats] = await Promise.all([
        api("GET", "/todos?include_deleted=0&with=subtasks", null, { quiet, label: quiet ? "netSync" : "netLoad" }),
        api("GET", "/categories", null, { quiet, label: quiet ? "netSync" : "netLoad" }),
      ]);
      S.todos = Array.isArray(todos) ? todos : [];
      S.cats = Array.isArray(cats) ? cats : [];
      renderAll();
    } catch (e) {
      if (e.message !== "unauthorized") { toast(t("network")); if (quiet) NET.fail("netOffline"); }
    } finally {
      firstLoad = false;
      hideSkeleton();
    }
  }

  function renderAll() {
    renderHeader();
    renderList();
    if (S.view === "calendar") renderCalendar();
  }

  function renderHeader() {
    const name = (S.user && (S.user.displayName || S.user.username)) || "";
    const first = name.trim().split(/\s+/)[0] || "";
    $("greet").textContent = first ? t("helloName", { n: first }) : t("hello");
    const d = new Date();
    $("dateLine").textContent = d.toLocaleDateString(STR[LANG].locale, { weekday: "long", day: "numeric", month: "long" });
    const initials = first ? first.slice(0, 2).toUpperCase() : "GT";
    $("avatarBtn").textContent = initials;
    $("profAv").textContent = initials;
    paintAvatar();
    $("profName").textContent = name || "—";
    $("profUser").textContent = S.user ? "@" + S.user.username : "";
  }

  /* ---------- صورة البروفايل: نفس المكان اللي التطبيق بيقرا منه ---------- */
  const avatarUrl = () => base() + "/profile/avatar?v=" + ((S.user && S.user.avatarUpdatedAt) || 0);

  function paintAvatar() {
    const has = !!(S.user && S.user.avatarUpdatedAt);
    const url = has ? avatarUrl() : "";
    for (const el of [$("avatarBtn"), $("profAv")]) {
      if (!el) continue;
      el.classList.toggle("avImg", has);
      el.style.backgroundImage = has ? 'url("' + url + '")' : "";
      if (has) el.textContent = "";
    }
    if (has) {
      const name = (S.user && (S.user.displayName || S.user.username)) || "";
      const first = name.trim().split(/\s+/)[0] || "";
      $("avatarBtn").setAttribute("aria-label", first || "profile");
      $("profAv").setAttribute("aria-label", first || "profile");
    }
    const pick = $("avPick"), clear = $("avClear");
    if (pick) pick.textContent = t(has ? "avatarChange" : "avatarAdd");
    if (clear) { clear.textContent = t("avatarRemove"); clear.classList.toggle("hidden", !has); }
  }

  // نصغّر الصورة قبل الرفع: 512 بكسل أكبر ضلع، وتفضل صورة حقيقية
  function shrinkImage(file, max) {
    return new Promise((resolve, reject) => {
      const img = new Image();
      const url = URL.createObjectURL(file);
      img.onload = () => {
        URL.revokeObjectURL(url);
        let w = img.naturalWidth || 0, h = img.naturalHeight || 0;
        if (!w || !h) return reject(new Error("bad_image"));
        const sc = Math.min(1, max / Math.max(w, h));
        w = Math.max(1, Math.round(w * sc)); h = Math.max(1, Math.round(h * sc));
        const c = document.createElement("canvas");
        c.width = w; c.height = h;
        c.getContext("2d").drawImage(img, 0, 0, w, h);
        const png = file.type === "image/png";
        let out = c.toDataURL(png ? "image/png" : "image/jpeg", 0.86);
        if (out.length > 500000) out = c.toDataURL("image/jpeg", 0.72);
        if (out.length > 500000) return reject(new Error("image_too_large"));
        resolve(out);
      };
      img.onerror = () => { URL.revokeObjectURL(url); reject(new Error("bad_image")); };
      img.src = url;
    });
  }

  $("avPick").onclick = () => $("avFile").click();

  $("avFile").onchange = async () => {
    const f = $("avFile").files && $("avFile").files[0];
    if (!f) return;
    if (!/^image\//.test(f.type || "")) { toast(t("avatarBad")); $("avFile").value = ""; return; }
    const btn = $("avPick");
    busy(btn, true, t("netUpload"));
    try {
      const dataUrl = await shrinkImage(f, 512);
      const r = await apiUpload("PUT", "/profile/avatar", { data: dataUrl }, "netUpload");
      S.user.avatarUpdatedAt = (r && r.updatedAt) || Date.now();
      paintAvatar();
    } catch (e) {
      toast(e && e.message === "image_too_large" ? t("avatarBig") : t("genericErr"));
    } finally {
      busy(btn, false);
      $("avFile").value = "";
      paintAvatar();
    }
  };

  $("avClear").onclick = async () => {
    const btn = $("avClear");
    busy(btn, true);
    try {
      await api("DELETE", "/profile/avatar", null, { label: "netSave" });
      S.user.avatarUpdatedAt = 0;
      paintAvatar();
      renderHeader();
    } catch { toast(t("genericErr")); }
    finally { busy(btn, false); }
  };

  const isOpen = (x) => !x.done && x.status !== "done" && !x.deleted;
  const catName = (id) => { const c = S.cats.find((x) => x.id === id); return c ? c.name : ""; };
  const catIcon = (id) => { const c = S.cats.find((x) => x.id === id); return c && c.icon ? c.icon : ""; };
  const taskIcon = (x) => catIcon(x.tag) || "basket";

  function covers(x, day) {
    const start = x.dueDate || todayKey();
    return start === day || (!!x.endDate && start <= day && day <= x.endDate);
  }

  function dueLabel(x) {
    const k = x.dueDate || todayKey();
    const today = todayKey();
    const tomorrow = dkey(addDays(1));
    const yest = dkey(addDays(-1));
    let label = k === today ? t("todayShort") : k === tomorrow ? t("tomorrow") : k === yest ? t("yesterday")
      : new Date(k + "T12:00:00").toLocaleDateString(STR[LANG].locale, { day: "numeric", month: "short" });
    if (x.time) label += " · " + x.time;
    return label;
  }
  const isLate = (x) => isOpen(x) && (x.dueDate || todayKey()) < todayKey();

  function cardHtml(x) {
    const picked = S.bulk && S.sel.has(x.id);
    const tag = catName(x.tag);
    const meta = [tag, dueLabel(x)].filter(Boolean).join(" · ");
    return '<div class="card' + (x.done ? " done" : "") + (picked ? " sel" : "") + '" role="button" tabindex="0" aria-label="' + esc(x.text) + '" data-id="' + esc(x.id) + '">' +
      '<div class="tile">' + catSvg(taskIcon(x)) + "</div>" +
      '<div class="body"><div class="title">' + esc(x.text) + '</div><div class="meta"><div class="m">' + esc(meta) + "</div>" +
      (isLate(x) ? '<div class="cd late">' + esc(t("late")) + "</div>" : "") +
      '</div></div><button class="check' + (x.done ? " on" : "") + '" data-check="' + esc(x.id) + '" type="button">' +
      (x.done ? '<svg viewBox="0 0 24 24"><path d="m5 13 4 4L19 7"/></svg>' : "") + "</button></div>";
  }

  function wireCards(container) {
    container.querySelectorAll("[data-check]").forEach((b) => {
      b.onclick = (e) => {
        e.stopPropagation();
        const x = S.todos.find((y) => y.id === b.dataset.check);
        if (!x) return;
        if (S.bulk) { toggleSel(x.id); return; }
        toggleTodo(x);
      };
    });
    container.querySelectorAll(".card").forEach((c) => {
      const open = () => {
        const x = S.todos.find((y) => y.id === c.dataset.id);
        if (!x) return;
        if (S.bulk) { toggleSel(x.id); return; }
        openSheet(x);
      };
      c.onclick = open;
      c.onkeydown = (e) => { if (e.key === "Enter" || e.key === " ") { e.preventDefault(); open(); } };
    });
  }

  function toggleSel(id) {
    if (S.sel.has(id)) S.sel.delete(id); else S.sel.add(id);
    renderList();
    renderBulkBar();
  }

  function setBulk(on) {
    S.bulk = on;
    S.sel.clear();
    renderList();
    renderBulkBar();
  }

  function renderBulkBar() {
    const bar = $("bulkbar");
    if (!bar) return;
    bar.classList.toggle("hidden", !S.bulk);
    if (!S.bulk) { bar.innerHTML = ""; return; }
    bar.innerHTML = "";
    const label = document.createElement("b");
    label.textContent = S.sel.size ? t("selected", { n: num(S.sel.size) }) : t("selNone");
    const mk = (text, fn, cls) => {
      const b = document.createElement("button");
      b.type = "button";
      b.className = "btn sm " + (cls || "ghost");
      b.textContent = text;
      b.onclick = () => fn(b);
      bar.append(b);
    };
    mk(t("bDone"), (b) => bulk("complete", null, b), "");
    mk(t("bUndo"), (b) => bulk("uncomplete", null, b));
    mk(t("bArchive"), (b) => bulk("archive", null, b));
    mk(t("bDelete"), (b) => bulk("delete", null, b), "ghost");
    const sel = document.createElement("select");
    sel.innerHTML = '<option value="">' + esc(t("bMove")) + "</option>" +
      S.cats.map((c) => '<option value="' + esc(c.id) + '">' + esc(c.name) + "</option>").join("") +
      '<option value="__none">' + esc(t("bNone")) + "</option>";
    sel.onchange = () => { if (sel.value) bulk("move", { category: sel.value === "__none" ? "" : sel.value }); };
    mk(t("bCancel"), () => setBulk(false));
    bar.prepend(label);
    bar.append(sel);
  }

  async function bulk(action, extra, btn) {
    if (!S.sel.size) { toast(t("selNone")); return; }
    busy(btn, true);
    try {
      await api("POST", "/todos/bulk", { action, ids: [...S.sel], ...(extra || {}) }, { label: "netSave" });
      toast(t("selDone"));
      S.sel.clear();
      await load({ quiet: true });
      renderBulkBar();
    } catch { toast(t("genericErr")); }
    finally { busy(btn, false); }
  }

  function chipsHtml(el, onPick) {
    el.textContent = "";
    const mk = (id, label, iconFor) => {
      const b = document.createElement("button");
      b.type = "button"; b.className = "chip" + (S.tagF === id ? " on" : "");
      b.innerHTML = (iconFor ? catSvg(iconFor) : "") + '<span>' + esc(label) + "</span>";
      b.onclick = () => { S.tagF = S.tagF === id ? "" : id; onPick(); };
      el.append(b);
    };
    mk("", t("allCats"), "");
    for (const c of S.cats) mk(c.id, c.name, c.id);
  }

  function renderList() {
    renderHeader();
    const all = S.view === "all";
    const listEl = $(all ? "cardsAll" : "cards");
    const doneEl = $(all ? "doneWrapAll" : "doneWrap");
    chipsHtml($(all ? "chipsAll" : "chips"), renderList);

    const wk = $("week");
    if (wk) {
      wk.textContent = "";
      const wide = window.matchMedia("(min-width:980px)").matches;
      const from = wide ? -3 : -1, to = from + 7;
      for (let i = from; i < to; i++) {
        const d = addDays(i), k = dkey(d);
        const b = document.createElement("button");
        b.type = "button"; b.className = "day" + (!all && k === S.selDay ? " on" : "");
        const cnt = S.todos.filter((x) => isOpen(x) && covers(x, k)).length;
        b.innerHTML = '<div class="dow">' + d.toLocaleDateString(STR[LANG].locale, { weekday: "short" }) + '</div><div class="num">' + num(d.getDate()) + "</div>" +
          (cnt ? '<div class="pip"></div>' : "");
        b.onclick = () => { S.selDay = k; setView("today"); };
        wk.append(b);
      }
    }

    let items;
    if (all) {
      items = S.todos.filter((x) => !x.deleted && (!S.tagF || x.tag === S.tagF));
      if (S.q) items = items.filter((x) => (x.text || "").toLowerCase().includes(S.q.toLowerCase()));
      items.sort((a, b) => ((a.dueDate || "9999") + (a.time || "")).localeCompare((b.dueDate || "9999") + (b.time || "")));
    } else {
      items = S.todos.filter((x) => !x.deleted && covers(x, S.selDay) && (!S.tagF || x.tag === S.tagF));
    }
    const open = items.filter(isOpen);
    const done = items.filter((x) => x.done || x.status === "done");

    if (!all) {
      const late = open.filter(isLate).length;
      const doneToday = done.length;
      let hero = open.length === 0 ? t("heroNone") : open.length === 1 ? t("heroOne") : t("heroToday", { n: num(open.length) });
      $("hero").textContent = hero;
      $("todayTitle").textContent = t("tasks");
      const bits = [];
      if (late) bits.push(t("heroLate", { n: num(late) }));
      if (doneToday) bits.push(t("heroDone", { n: num(doneToday) }));
      $("todayCount").textContent = bits.join(" · ");
    } else {
      $("todayCount").textContent = "";
    }

    listEl.innerHTML = open.length ? open.map(cardHtml).join("")
      : '<div class="empty">' + esc(all ? t("searchEmpty") : t("emptyList")) + "</div>";
    wireCards(listEl);

    if (done.length) {
      doneEl.innerHTML = '<div class="donerow"><div class="t">' + esc(t("doneSection")) + " (" + num(done.length) + ')</div>' +
        '<button type="button" class="chip' + (S.showDone ? " on" : "") + '" id="doneToggle">' + esc(S.showDone ? t("hideDone") : t("showDone")) + "</button></div>" +
        (S.showDone ? '<div class="cards" id="doneCards">' + done.map(cardHtml).join("") + "</div>" : "");
      $("doneToggle").onclick = () => { S.showDone = !S.showDone; renderList(); };
      if (S.showDone) wireCards($("doneCards"));
    } else doneEl.innerHTML = "";
  }

  async function toggleTodo(x) {
    const next = !x.done;
    x.done = next; x.status = next ? "done" : "open";
    renderList();
    try { await api("PATCH", "/todos/" + encodeURIComponent(x.id), { done: next, status: x.status }); }
    catch { toast(t("toggleFailed")); await load(); }
  }

  /* ---------------- sheet ---------------- */
  function blankDraft() {
    return { id: null, text: "", description: "", tag: S.tagF || "", day: S.view === "all" ? todayKey() : S.selDay,
      end: null, time: null, dur: null, repeat: null, priority: 0, status: "open" };
  }

  function openSheet(x) {
    S.editId = x ? x.id : null;
    S.draft = x ? {
      id: x.id, text: x.text, description: x.description || "", tag: x.tag || "",
      day: x.dueDate || todayKey(), end: x.endDate || null, time: x.time || null,
      dur: x.durationMin || null, repeat: x.repeat || null, priority: x.priority || 0,
      status: x.status || (x.done ? "done" : "open"),
    } : blankDraft();
    $("sheetTitle").textContent = S.editId ? t("editTask") : t("addTask");
    $("newText").value = S.draft.text;
    $("desc").value = S.draft.description;
    $("dueDay").value = S.draft.day;
    $("dueTime").value = S.draft.time || "";
    $("sheetDelete").classList.toggle("hidden", !S.editId);
    $("subWrap").classList.toggle("hidden", !S.editId);
    $("attWrap").classList.toggle("hidden", !S.editId);
    if (S.editId) { drawSubtasks(); drawAttachments(); }
    drawSheetPicks();
    $("sheetWrap").classList.remove("hidden");
    setTimeout(() => { if (!S.editId) $("newText").focus(); }, 60);
  }

  function drawSheetPicks() {
    const d = S.draft;
    const cp = $("catPicks"); cp.textContent = "";
    const none = document.createElement("button");
    none.type = "button"; none.className = "pick" + (!d.tag ? " on" : "");
    none.textContent = t("noCat");
    none.onclick = () => { d.tag = ""; drawSheetPicks(); };
    cp.append(none);
    for (const c of S.cats) {
      const b = document.createElement("button");
      b.type = "button"; b.className = "pick" + (d.tag === c.id ? " on" : "");
      b.innerHTML = catSvg(c.id) + '<span>' + esc(c.name) + "</span>";
      b.onclick = () => { d.tag = c.id; drawSheetPicks(); };
      cp.append(b);
    }
    const ds = $("durSel");
    const DL = LANG === "ar" ? ["بدون", "١٥ د", "٣٠ د", "٤٥ د", "ساعة", "ساعة ونص", "ساعتين"] : ["None", "15m", "30m", "45m", "1h", "1h 30", "2h"];
    ds.innerHTML = [[null, DL[0]], [15, DL[1]], [30, DL[2]], [45, DL[3]], [60, DL[4]], [90, DL[5]], [120, DL[6]]]
      .map(([v, l]) => '<option value="' + (v == null ? "" : v) + '">' + esc(l) + "</option>").join("");
    ds.value = d.dur == null ? "" : String(d.dur);
    const rs = $("repSel");
    rs.innerHTML = [[null, t("repOnce")], ["daily", t("repDaily")], ["weekly:1,3,5", t("repWeekly")], ["monthly:1", t("repMonthly")]]
      .map(([v, l]) => '<option value="' + (v == null ? "" : v) + '">' + esc(l) + "</option>").join("");
    rs.value = d.repeat || "";
    const ps = $("prioSel");
    ps.innerHTML = [0, 1, 2, 3].map((p) => '<option value="' + p + '">' + esc(t("prio" + p)) + "</option>").join("");
    ps.value = String(d.priority || 0);
  }

  $("dueDay").onchange = () => { if (S.draft) S.draft.day = $("dueDay").value || todayKey(); };
  $("dueTime").onchange = () => { if (S.draft) S.draft.time = $("dueTime").value || null; };
  $("durSel").onchange = () => { if (S.draft) S.draft.dur = $("durSel").value ? Number($("durSel").value) : null; };
  $("repSel").onchange = () => { if (S.draft) S.draft.repeat = $("repSel").value || null; };
  $("prioSel").onchange = () => { if (S.draft) S.draft.priority = Number($("prioSel").value); };

  function closeSheet() { $("sheetWrap").classList.add("hidden"); S.draft = null; S.editId = null; }
  $("sheetCancel").onclick = closeSheet;
  $("sheetWrap").onclick = (e) => { if (e.target === $("sheetWrap")) closeSheet(); };

  $("sheetSave").onclick = async () => {
    const d = S.draft; if (!d) return;
    const text = $("newText").value.trim();
    if (!text) { toast(t("wroteTask")); return; }
    const body = {
      text, description: $("desc").value.trim(), category: d.tag || "",
      dueDate: d.day, endDate: d.end, time: d.time, durationMin: d.dur, allDay: false,
      repeat: d.repeat, priority: d.priority, status: d.status, done: d.status === "done",
    };
    const btn = $("sheetSave"); busy(btn, true, t("netSave"));
    try {
      if (S.editId) await api("PATCH", "/todos/" + encodeURIComponent(S.editId), body, { label: "netSave" });
      else await api("POST", "/todos", { ...body, id: uuid() }, { label: "netSave" });
      const wasEdit = !!S.editId;
      closeSheet(); await load({ quiet: true }); toast(wasEdit ? t("edited") : t("added"));
    } catch (e) { toast(t("genericErr")); }
    finally { busy(btn, false); }
  };

  async function drawSubtasks() {
    const box = $("subList");
    box.innerHTML = "";
    if (!S.editId) return;
    let rows = [];
    try { rows = await api("GET", "/todos/" + encodeURIComponent(S.editId) + "/subtasks"); } catch { rows = []; }
    if (!rows.length) { box.innerHTML = '<div class="hint" style="margin:6px 0">' + esc(t("subEmpty")) + "</div>"; return; }
    for (const s of rows) {
      const row = document.createElement("div");
      row.className = "subRow";
      const box2 = document.createElement("button");
      box2.type = "button";
      box2.className = "check" + (s.done ? " on" : "");
      box2.innerHTML = s.done ? '<svg viewBox="0 0 24 24"><path d="m5 13 4 4L19 7"/></svg>' : "";
      box2.onclick = async () => {
        try { await api("PATCH", "/subtasks/" + encodeURIComponent(s.id), { done: !s.done }); drawSubtasks(); } catch { toast(t("genericErr")); }
      };
      const label = document.createElement("div");
      label.className = "t";
      label.textContent = s.text;
      if (s.done) label.style.color = "var(--t2)";
      const del = document.createElement("button");
      del.type = "button";
      del.className = "iconbtn";
      del.innerHTML = '<svg viewBox="0 0 24 24"><path d="M6 7h12M9 7V5h6v2M8 7l1 13h6l1-13"/></svg>';
      del.onclick = async () => { try { await api("DELETE", "/subtasks/" + encodeURIComponent(s.id)); drawSubtasks(); } catch { toast(t("genericErr")); } };
      row.append(box2, label, del);
      box.append(row);
    }
  }

  $("subAdd").onclick = async () => {
    const v = $("subInput").value.trim();
    if (!v || !S.editId) return;
    try { await api("POST", "/todos/" + encodeURIComponent(S.editId) + "/subtasks", { text: v }); $("subInput").value = ""; drawSubtasks(); }
    catch { toast(t("genericErr")); }
  };

  async function drawAttachments() {
    const box = $("attList");
    box.innerHTML = "";
    if (!S.editId) return;
    let rows = [];
    try { rows = await api("GET", "/todos/" + encodeURIComponent(S.editId) + "/attachments"); } catch { rows = []; }
    for (const a of rows) {
      const row = document.createElement("div");
      row.className = "subRow";
      const link = document.createElement("a");
      link.href = "/attachments/" + encodeURIComponent(a.id);
      link.textContent = a.filename;
      link.className = "t";
      link.style.color = "var(--t1)";
      const size = document.createElement("span");
      size.className = "hint";
      size.textContent = Math.max(1, Math.round((a.size || 0) / 1024)) + " KB";
      const del = document.createElement("button");
      del.type = "button";
      del.className = "iconbtn";
      del.innerHTML = '<svg viewBox="0 0 24 24"><path d="M6 7h12M9 7V5h6v2M8 7l1 13h6l1-13"/></svg>';
      del.onclick = async () => { try { await api("DELETE", "/attachments/" + encodeURIComponent(a.id)); drawAttachments(); } catch { toast(t("genericErr")); } };
      row.append(link, size, del);
      box.append(row);
    }
  }

  $("attAdd").onclick = () => $("attFile").click();
  $("attFile").onchange = async () => {
    const f = $("attFile").files && $("attFile").files[0];
    if (!f || !S.editId) return;
    if (f.size > 1024 * 1024) { toast(t("attBig")); $("attFile").value = ""; return; }
    const buf = await f.arrayBuffer();
    let bin = "";
    const bytes = new Uint8Array(buf);
    for (let i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
    try {
      await apiUpload("POST", "/todos/" + encodeURIComponent(S.editId) + "/attachments", { filename: f.name, mime: f.type || "application/octet-stream", data: btoa(bin) }, "netUpload");
      $("attFile").value = "";
      drawAttachments();
    } catch { toast(t("genericErr")); }
  };

  $("sheetDelete").onclick = async () => {
    if (!S.editId) return;
    if (!confirm(t("confirmDelete"))) return;
    const id = S.editId;
    closeSheet();
    try { await api("DELETE", "/todos/" + encodeURIComponent(id)); await load(); toast(t("deleted")); }
    catch { toast(t("delFailed")); await load(); }
  };

  $("selBtn").onclick = () => setBulk(!S.bulk);
  $("selBtnAll").onclick = () => setBulk(!S.bulk);
  $("fab").onclick = () => openSheet(null);
  $("addRowToday").onclick = () => openSheet(null);
  $("addRowAll").onclick = () => openSheet(null);
  $("search").oninput = () => { S.q = $("search").value.trim(); renderList(); };

  /* ---------------- calendar ---------------- */
  function renderCalendar() {
    const m = S.calMonth;
    $("calMonth").textContent = m.toLocaleDateString(STR[LANG].locale, { month: "long", year: "numeric" });
    const grid = $("calGrid"); grid.textContent = "";
    const first = new Date(m.getFullYear(), m.getMonth(), 1);
    const startPad = first.getDay();
    const days = new Date(m.getFullYear(), m.getMonth() + 1, 0).getDate();
    const dows = [];
    for (let i = 0; i < 7; i++) {
      const d = new Date(2024, 0, 7 + i); // Sunday-first week, localised labels
      dows.push(d.toLocaleDateString(STR[LANG].locale, { weekday: "narrow" }));
    }
    for (const w of dows) {
      const c = document.createElement("div"); c.className = "calDow"; c.textContent = w; grid.append(c);
    }
    for (let i = 0; i < startPad; i++) { const c = document.createElement("div"); c.className = "calCell out"; grid.append(c); }
    for (let d = 1; d <= days; d++) {
      const key = dkey(new Date(m.getFullYear(), m.getMonth(), d));
      const cnt = S.todos.filter((x) => isOpen(x) && covers(x, key)).length;
      const b = document.createElement("button");
      b.type = "button";
      b.className = "calCell" + (key === S.selDay ? " on" : "") + (key === todayKey() ? " today" : "");
      b.innerHTML = num(d) + (cnt ? '<div class="d"></div>' : "");
      b.onclick = () => { S.selDay = key; renderCalendar(); };
      grid.append(b);
    }
    const dayTodos = S.todos.filter((x) => !x.deleted && covers(x, S.selDay));
    $("calDayTitle").textContent = new Date(S.selDay + "T12:00:00").toLocaleDateString(STR[LANG].locale, { weekday: "long", day: "numeric", month: "long" });
    $("calDayCount").textContent = num(dayTodos.filter(isOpen).length) + " " + t("tasks");
    const box = $("calCards");
    box.innerHTML = dayTodos.length ? dayTodos.map(cardHtml).join("") : '<div class="empty">' + esc(t("empty")) + "</div>";
    wireCards(box);
  }
  $("calPrev").onclick = () => { S.calMonth = new Date(S.calMonth.getFullYear(), S.calMonth.getMonth() - 1, 1); renderCalendar(); };
  $("calNext").onclick = () => { S.calMonth = new Date(S.calMonth.getFullYear(), S.calMonth.getMonth() + 1, 1); renderCalendar(); };

  /* ---------------- stats ---------------- */
  async function loadStats() {
    try {
      const s = await api("GET", "/stats?days=30");
      S.stats = s;
      $("statWeekLbl").textContent = t("week7");
      $("statCatLbl").textContent = t("byCat");
      const grid = $("statGrid"); grid.textContent = "";
      const stat = (v, label) => {
        const d = document.createElement("div"); d.className = "stat";
        d.innerHTML = "<b>" + esc(v) + "</b><small>" + esc(label) + "</small>";
        grid.append(d);
      };
      stat(num(s.total), t("statsAll"));
      stat(num(s.open), t("statsOpen"));
      stat(num(s.done), t("statsDone"));
      stat(num(s.streak) + " " + t("days"), t("statsStreak"));
      const bars = $("statBars"); bars.textContent = "";
      const max = Math.max(1, ...(s.week || []).map((w) => w.count));
      for (const w of s.week || []) {
        const b = document.createElement("div"); b.className = "b";
        const i = document.createElement("i");
        i.style.height = Math.max(4, Math.round((w.count / max) * 100)) + "%";
        const u = document.createElement("u");
        u.textContent = new Date(w.day + "T12:00:00").toLocaleDateString(STR[LANG].locale, { weekday: "narrow" });
        b.append(i, u); bars.append(b);
      }
      const cats = $("statCats"); cats.textContent = "";
      if (!(s.byCategory || []).length) cats.innerHTML = '<div class="empty">' + esc(t("noData")) + "</div>";
      for (const c of s.byCategory || []) {
        const pct = c.total ? Math.round((c.done / c.total) * 100) : 0;
        const row = document.createElement("div"); row.className = "catBar";
        row.innerHTML = '<span class="nm">' + esc(c.name) + '</span><div class="track"><div class="fill" style="width:' + pct + '%"></div></div>' +
          '<span class="v">' + num(c.done) + "/" + num(c.total) + "</span>";
        cats.append(row);
      }
    } catch { toast(t("genericErr")); }
  }

  /* ---------------- activity ---------------- */
  const ACT = { created: "actCreated", updated: "actUpdated", completed: "actCompleted", deleted: "actDeleted" };
  async function loadActivity() {
    try {
      const rows = await api("GET", "/activity?limit=80");
      const box = $("actList"); box.textContent = "";
      if (!rows.length) { box.innerHTML = '<div class="empty">' + esc(t("actEmpty")) + "</div>"; return; }
      for (const r of rows) {
        const a = String(r.action || "");
        let label = a;
        if (a.startsWith("task.")) label = t(ACT[a.slice(5)] || "actUpdated");
        else if (a.startsWith("category.")) label = t("actCategory");
        else if (a.startsWith("token.")) label = t("actToken");
        else if (a.startsWith("attachment.")) label = t("actAttach");
        else if (a.startsWith("data.")) label = t("actImport");
        const detail = r.detail && (r.detail.text || r.detail.name || "");
        const row = document.createElement("div"); row.className = "actRow";
        row.innerHTML = '<div class="ic"></div><div class="w"><div class="w1">' + esc(label) +
          (detail ? " — " + esc(String(detail).slice(0, 70)) : "") + '</div><div class="w2">' +
          new Date(r.ts).toLocaleString(STR[LANG].locale, { day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" }) +
          " · " + esc(r.actor || "") + "</div></div>";
        box.append(row);
      }
    } catch { toast(t("genericErr")); }
  }

  /* ---------------- profile ---------------- */
  function loadProfile() {
    renderHeader();
    $("passHint").textContent = t("passHint");
    $("inviteHint").textContent = t("inviteHint");
    $("pushHint").textContent = t("pushHint");
    $("tokHint").textContent = t("tokHint");
    pushState();
    loadTokens();
    loadInvite();
    drawCats();
    drawCatEditor();
    loadBackup();
    loadHooks();
  }

  $("chPass").onclick = async () => {
    const cur = $("curPass").value, nw = $("newPass").value;
    if (nw.length < 8) { toast(t("passShort")); return; }
    const btn = $("chPass"); busy(btn, true, t("netSave"));
    try {
      await api("POST", "/auth/password", { current: cur, new: nw }, { label: "netSave" });
      $("curPass").value = ""; $("newPass").value = ""; toast(t("passChanged"));
    } catch (e) { toast(e.message === "invalid_credentials" ? t("passWrong") : t("genericErr")); }
    finally { busy(btn, false); }
  };

  $("inviteSave").onclick = async () => {
    const v = $("inviteNew").value.trim();
    if (v.length < 6) { toast(t("codeShort")); return; }
    const btn = $("inviteSave"); busy(btn, true, t("netSave"));
    try { await api("POST", "/admin/invite", { invite: v }, { label: "netSave" }); $("inviteNew").value = ""; toast(t("codeChanged")); }
    catch (e) { toast(e.message === "admin_only" ? t("genericErr") : t("genericErr")); }
    finally { busy(btn, false); }
  };

  const CAT_COLORS = ["#7C9CF5", "#E0A458", "#A98BF0", "#7FC8A9", "#E07A7A", "#C4A87F", "#6FC3E0", "#D9A6C8", "#B5C77A", "#8FA0B8"];
  const CAT_ICONS_PICK = ICON_KEYS;

  function drawCats() {
    const box = $("catList");
    box.innerHTML = "";
    if (!S.cats.length) { box.innerHTML = '<div class="hint">' + esc(t("catNone")) + "</div>"; return; }
    S.cats.forEach((c, i) => {
      const row = document.createElement("div");
      row.className = "tokRow";
      const n = document.createElement("div");
      n.className = "n";
      n.innerHTML = '<i style="width:8px;height:8px;border-radius:50%;background:' + esc(c.color || "#5F5F5F") + ';flex:none"></i>' +
        catSvg(c.id) + "<span>" + esc(c.name) + "</span>";
      const ICONS = {
        up: '<path d="M12 19V6M6 12l6-6 6 6"/>',
        down: '<path d="M12 5v13M6 12l6 6 6-6"/>',
        edit: '<path d="M12 20h9"/><path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4L16.5 3.5z"/>',
        del: '<path d="M6 6l12 12M18 6 6 18"/>',
      };
      const mk = (ic, fn, title) => {
        const b = document.createElement("button");
        b.type = "button";
        b.className = "btn sm ghost";
        b.style.cssText = "padding:0 7px;width:34px;display:inline-flex;align-items:center;justify-content:center";
        b.innerHTML = '<svg viewBox="0 0 24 24" style="width:15px;height:15px">' + ICONS[ic] + "</svg>";
        b.title = title || "";
        b.onclick = () => fn(b);
        return b;
      };
      const tools = document.createElement("div");
      tools.style.cssText = "display:flex;gap:4px;flex:none";
      tools.append(
        mk("up", (b) => moveCat(i, -1, b)),
        mk("down", (b) => moveCat(i, 1, b)),
        mk("edit", () => startCatEdit(c)),
        mk("del", (b) => deleteCat(c, b))
      );
      row.append(n, tools);
      box.append(row);
    });
  }

  function drawCatEditor() {
    const box = $("catColors");
    box.innerHTML = "";
    for (const col of CAT_COLORS) {
      const b = document.createElement("button");
      b.type = "button";
      b.className = "pick" + (S.catDraft.color === col ? " on" : "");
      b.style.padding = "0 10px";
      b.innerHTML = '<i style="width:14px;height:14px;border-radius:50%;background:' + col + '"></i>';
      b.onclick = () => { S.catDraft.color = col; drawCatEditor(); };
      box.append(b);
    }
    const ib = $("catIcons");
    ib.innerHTML = "";
    for (const k of CAT_ICONS_PICK) {
      const b = document.createElement("button");
      b.type = "button";
      b.className = "pick" + (iconKey(S.catDraft.icon) === k ? " on" : "");
      b.style.padding = "0 11px";
      b.setAttribute("aria-label", k);
      b.innerHTML = iconSvg(k);
      b.onclick = () => { S.catDraft.icon = k; drawCatEditor(); };
      ib.append(b);
    }
    $("catSave").textContent = S.catEdit ? t("catSaveEdit") : t("catSaveAdd");
    $("catCancel").classList.toggle("hidden", !S.catEdit);
  }

  function startCatEdit(c) {
    S.catEdit = c.id;
    S.catDraft = { color: c.color || CAT_COLORS[0], icon: iconKey(c.icon) };
    $("catName").value = c.name;
    drawCatEditor();
    drawCats();
    $("catName").focus();
  }

  $("catCancel").onclick = () => {
    S.catEdit = null;
    S.catDraft = { color: CAT_COLORS[0], icon: "basket" };
    $("catName").value = "";
    drawCatEditor();
  };

  $("catSave").onclick = async () => {
    const name = $("catName").value.trim();
    if (!name) { toast(t("catNameQ")); return; }
    const btn = $("catSave"); busy(btn, true, t("netSave"));
    try {
      if (S.catEdit) await api("PATCH", "/categories/" + encodeURIComponent(S.catEdit), { name, color: S.catDraft.color, icon: S.catDraft.icon });
      else await api("POST", "/categories", { name, color: S.catDraft.color, icon: S.catDraft.icon });
      S.catEdit = null;
      S.catDraft = { color: CAT_COLORS[0], icon: "basket" };
      $("catName").value = "";
      await load();
      drawCats();
      drawCatEditor();
      toast(t("edited"));
    } catch { toast(t("genericErr")); }
    finally { busy(btn, false); }
  };

  async function deleteCat(c, btn) {
    if (!confirm(t("catDelQ", { n: c.name }))) return;
    busy(btn, true);
    try {
      await api("DELETE", "/categories/" + encodeURIComponent(c.id), null, { label: "netSave" });
      await load({ quiet: true });
      drawCats();
      toast(t("deleted"));
    } catch { toast(t("genericErr")); }
    finally { busy(btn, false); }
  }

  async function moveCat(i, dir, btn) {
    const j = i + dir;
    if (j < 0 || j >= S.cats.length) return;
    busy(btn, true);
    const order = S.cats.map((c) => c.id);
    const tmp = order[i];
    order[i] = order[j];
    order[j] = tmp;
    try {
      const rows = await api("POST", "/categories/reorder", { order });
      S.cats = Array.isArray(rows) ? rows : S.cats;
      await load({ quiet: true });
      drawCats();
    } catch { toast(t("genericErr")); }
    finally { busy(btn, false); }
  }

  /* ---------------- backup ---------------- */
  async function loadBackup() {
    $("expJson").href = base() + "/export?format=json";
    $("expCsv").href = base() + "/export?format=csv";
  }

  $("impFile").onchange = async () => {
    const f = $("impFile").files && $("impFile").files[0];
    if (!f) return;
    const inp = $("impFile"); inp.disabled = true;
    try {
      const data = JSON.parse(await f.text());
      const r = await apiUpload("POST", "/import", data, "netImport");
      toast(t("impOk", { t: num(r.createdTasks || 0), c: num(r.createdCategories || 0) }));
      await load({ quiet: true });
      drawCats();
    } catch { toast(t("impBad")); }
    finally { inp.disabled = false; }
    $("impFile").value = "";
  };

  /* ---------------- webhooks ---------------- */
  async function loadHooks() {
    const box = $("hookList");
    try {
      const rows = await api("GET", "/webhooks");
      box.innerHTML = "";
      if (!rows.length) { box.innerHTML = '<div class="hint">' + esc(t("hookNone")) + "</div>"; return; }
      for (const h of rows) {
        const row = document.createElement("div");
        row.className = "tokRow";
        const n = document.createElement("div");
        n.className = "n";
        n.style.direction = "ltr";
        n.textContent = h.url + (h.lastStatus != null ? " · " + t("hookLast") + " " + h.lastStatus : "");
        const b = document.createElement("button");
        b.type = "button";
        b.className = "btn sm ghost";
        b.textContent = t("del");
        b.onclick = async () => {
          busy(b, true);
          try { await api("DELETE", "/webhooks/" + encodeURIComponent(h.id), null, { label: "netSave" }); loadHooks(); }
          catch { toast(t("genericErr")); }
          finally { busy(b, false); }
        };
        row.append(n, b);
        box.append(row);
      }
    } catch { box.innerHTML = ""; }
  }

  $("hookAdd").onclick = async () => {
    const url = $("hookUrl").value.trim();
    if (!url) { toast(t("hookUrl")); return; }
    try {
      const h = await api("POST", "/webhooks", { url });
      $("hookUrl").value = "";
      if (h && h.secret) {
        $("hookReveal").innerHTML = '<div class="hint" style="margin-top:10px;word-break:break-all"><b style="direction:ltr;display:inline-block">' +
          esc(h.secret) + "</b><br>" + esc(t("hookSecret")) + "</div>";
      }
      loadHooks();
    } catch { toast(t("genericErr")); }
  };

  $("signOut").onclick = () => logout(false);

  // قسم كود الدعوة لصاحب الحساب بس: بنسأل السيرفر، ولو رفض بنشيل القسم كله
  async function loadInvite() {
    const lbl = $("lblInvite"), card = $("inviteCard");
    try {
      const r = await api("GET", "/admin/invite", null, { quiet: true });
      lbl.classList.remove("hidden");
      card.classList.remove("hidden");
      $("inviteHint").textContent = r && r.has_code ? t("inviteHint") : t("inviteNone");
    } catch (e) {
      lbl.classList.add("hidden");
      card.classList.add("hidden");
    }
  }

  async function loadTokens() {
    const box = $("tokenList");
    try {
      const rows = await api("GET", "/tokens");
      S.tokens = (Array.isArray(rows) ? rows : []).filter((x) => !x.revoked);
      if (!S.tokens.length) { box.innerHTML = '<div class="hint">' + esc(t("tokNone")) + "</div>"; return; }
      box.textContent = "";
      for (const tk of S.tokens) {
        const row = document.createElement("div"); row.className = "tokRow";
        const n = document.createElement("div"); n.className = "n";
        n.textContent = tk.name + (tk.lastUsedAt ? " · " + new Date(tk.lastUsedAt).toLocaleDateString(STR[LANG].locale) : "");
        const b = document.createElement("button"); b.type = "button"; b.className = "btn sm ghost"; b.textContent = t("tokRevoke");
        b.onclick = async () => { try { await api("DELETE", "/tokens/" + encodeURIComponent(tk.id)); loadTokens(); } catch { toast(t("genericErr")); } };
        row.append(n, b); box.append(row);
      }
    } catch { box.innerHTML = ""; }
  }

  $("tokCreate").onclick = async () => {
    const name = $("tokName").value.trim() || "web";
    try {
      const r = await api("POST", "/tokens", { name, scopes: ["read", "write"] });
      $("tokName").value = "";
      if (r && r.token) {
        try { await navigator.clipboard.writeText(r.token); toast(t("tokMade", { t: r.token.slice(0, 10) + "…" }) + " · " + t("tokCopy")); }
        catch { toast(t("tokMade", { t: r.token })); }
      }
      loadTokens();
    } catch { toast(t("genericErr")); }
  };

  /* ---------------- push ---------------- */
  async function pushState() {
    const btn = $("pushBtn");
    if (!("serviceWorker" in navigator) || !("PushManager" in window)) { btn.textContent = t("pushNo"); btn.disabled = true; return; }
    try {
      const reg = await navigator.serviceWorker.getRegistration();
      const sub = reg ? await reg.pushManager.getSubscription() : null;
      S.pushSub = sub;
      const denied = Notification.permission === "denied";
      btn.textContent = denied ? t("pushDenied") : sub ? t("pushOn") : t("pushOff");
      btn.disabled = denied;
    } catch { btn.textContent = t("pushOff"); }
  }

  $("pushBtn").onclick = async () => {
    const btn = $("pushBtn");
    try {
      if (S.pushSub) {
        const ep = S.pushSub.endpoint;
        await S.pushSub.unsubscribe();
        await api("POST", "/push/unsubscribe", { endpoint: ep });
        S.pushSub = null; pushState(); return;
      }
      const perm = await Notification.requestPermission();
      if (perm !== "granted") { pushState(); return; }
      const key = await api("GET", "/push/key");
      if (!key || !key.key) { toast(t("genericErr")); return; }
      const reg = await navigator.serviceWorker.register("/sw.js");
      const sub = await reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: urlB64(key.key) });
      await api("POST", "/push/subscribe", { subscription: sub.toJSON() });
      S.pushSub = sub; pushState();
    } catch { toast(t("genericErr")); btn.disabled = false; }
  };

  function urlB64(s) {
    const pad = "=".repeat((4 - (s.length % 4)) % 4);
    const b = atob((s + pad).replace(/-/g, "+").replace(/_/g, "/"));
    return Uint8Array.from([...b].map((c) => c.charCodeAt(0)));
  }

  /* ---------------- boot ---------------- */
  function start() {
    showApp(true);
    renderHeader();
    setView(S.view);
    load();
    clearInterval(S.timer);
    S.timer = setInterval(() => { if (!document.hidden) load({ quiet: true }); }, 30000);
    document.addEventListener("visibilitychange", () => { if (!document.hidden) load({ quiet: true }); });
  }

  applyLang(LANG, false);
  setAuthMode("login");

  (async () => {
    const id = NET.begin("netLoad", { quiet: true });
    try {
      const r = await fetch(base() + "/auth/me", { credentials: "same-origin" });
      if (r.ok) { const j = await r.json(); S.user = j.user; NET.end(id); start(); return; }
    } catch {}
    NET.end(id);
    showApp(false);
  })();
})();
