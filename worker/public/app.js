/* Tend web app */
(() => {
  const $ = (id) => document.getElementById(id);
  const LS = { theme: "gt_theme" };
  const EMOJIS = ["📘","💼","🛒","🥛","📞","🛠","📚","🏃","💡","✉️","🎯","🧪","🎬","🧹","💊","🍳"];
  const CAT_COLORS = ["#7C9CF5","#E0A458","#A98BF0","#7FC8A9","#E07A7A","#C4A87F","#6FC3E0","#D9A6C8","#B5C77A","#8FA0B8"];
  const DURS = [[null,"بدون"],[15,"15 د"],[30,"30 د"],[45,"45 د"],[60,"ساعة"],[90,"ساعة ونص"],[120,"ساعتين"]];
  const REPEATS = [[null,"مرة واحدة"],["daily","كل يوم"],["weekly:1,3,5","أيام محددة"],["weekly:6","كل أسبوع"],["monthly:1","كل شهر"]];
  const PRIO_LABEL = ["في أي وقت","النهاردة","بكرة","في أي وقت"];

  const S = {
    user: null,
    todos: [], cats: [], view: "today", selDay: dkey(new Date()), tagF: "", q: "",
    bulk: false, sel: new Set(), editId: null, draft: null, timer: null,
    calMonth: new Date(), stats: null, tokens: [], hooks: [], catEdit: null, catDraft: { color: CAT_COLORS[0], icon: "📚" },
  };

  const base = () => location.origin;
  const uuid = () => (crypto.randomUUID ? crypto.randomUUID()
    : "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, c => { const r = Math.random()*16|0; return (c==="x"?r:(r&3|8)).toString(16); }));
  const icon = (d) => '<svg viewBox="0 0 24 24"><path d="' + d + '"/></svg>';
  const esc = (s) => String(s == null ? "" : s).replace(/[&<>"']/g, (c) => ({ "&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;" }[c]));
  const durLabel = (m) => !m || m <= 0 ? "" : (m < 60 ? m + " د" : (m % 60 ? (m / 60 | 0) + " س " + (m % 60) + " د" : (m / 60) + " س"));
  const fmtDay = (k) => new Date(k + "T12:00:00").toLocaleDateString("ar-EG-u-nu-latn", { day: "numeric", month: "short", year: "numeric" });
  function dkey(d) { return d.getFullYear() + "-" + String(d.getMonth()+1).padStart(2,"0") + "-" + String(d.getDate()).padStart(2,"0"); }
  const addDays = (n) => { const d = new Date(); d.setHours(12); d.setDate(d.getDate() + n); return d; };
  const todayKey = () => dkey(new Date());
  const cat = (id) => S.cats.find(c => c.id === id) || null;
  const catName = (id) => (cat(id) || {}).name || "";
  const catColor = (id) => (cat(id) || {}).color || "#8E8B84";

  function toast(msg) {
    const t = $("toast"); t.firstElementChild.textContent = msg; t.classList.remove("hidden");
    clearTimeout(toast._t); toast._t = setTimeout(() => t.classList.add("hidden"), 2400);
  }
  function setStatus(msg, bad) { const s = $("status"); s.textContent = msg || ""; s.className = "status" + (bad ? " err" : ""); }

  async function api(method, path, body) {
    const res = await fetch(base() + path, {
      method,
      credentials: "same-origin",
      headers: body ? { "Content-Type": "application/json" } : {},
      body: body ? JSON.stringify(body) : undefined,
    });
    if (res.status === 401) { logout(true); throw new Error("unauthorized"); }
    if (!res.ok) {
      let msg = "HTTP " + res.status;
      try { const j = await res.json(); if (j && j.error) msg = j.error; } catch {}
      throw new Error(msg);
    }
    if (res.status === 204) return null;
    return res.json();
  }

  function show(on) {
    $("login").classList.toggle("hidden", on);
    $("shell").classList.toggle("hidden", !on);
    $("fab").classList.toggle("hidden", !on);
  }
  async function logout(expired) {
    try { await fetch(base() + "/auth/logout", { method: "POST", credentials: "same-origin" }); } catch {}
    S.user = null; S.todos = []; S.cats = []; clearInterval(S.timer);
    show(false); setAuthMode("login");
    setStatus(expired ? "الجلسة انتهت، سجّل دخول تاني" : "", !!expired);
  }

  /* ---------- التنقل بين الصفحات ---------- */

  const VIEWS = ["today","all","calendar","stats","activity","settings"];
  function setView(v) {
    S.view = v; S.bulk = false; S.sel.clear();
    for (const id of ["vToday","vCalendar","vStats","vActivity","vSettings"]) {
      const el = $(id);
      if (el) el.classList.toggle("hidden", id !== "v" + v.charAt(0).toUpperCase() + v.slice(1));
    }
    $("vToday").classList.toggle("hidden", v !== "today" && v !== "all");
    document.querySelectorAll(".navbtn").forEach(b => b.classList.toggle("on", b.dataset.view === v));
    document.querySelectorAll(".sideLink").forEach(b => b.classList.toggle("on", b.dataset.view === v));
    if (v === "stats") loadStats();
    if (v === "activity") loadActivity();
    if (v === "settings") loadSettings();
    if (v === "calendar") renderCalendar();
    if (v === "today" || v === "all") renderList();
  }

  /* ---------- تحميل البيانات ---------- */

  async function load() {
    try {
      const [todos, cats] = await Promise.all([api("GET", "/todos?include_deleted=0&with=subtasks"), api("GET", "/categories")]);
      S.todos = Array.isArray(todos) ? todos : [];
      S.cats = Array.isArray(cats) ? cats : [];
      setStatus("");
      renderAll();
    } catch (e) {
      if (e.message !== "unauthorized") setStatus("مش قادر أوصل للسيرفر، اتأكد من النت والرابط", true);
    }
  }

  function renderAll() { renderList(); renderSideCats(); if (S.view === "calendar") renderCalendar(); }

  /* ---------- قائمة المهام (اليوم / الكل) ---------- */

  function chipsHtml(el, sel, onPick) {
    el.textContent = "";
    const all = document.createElement("button"); all.type = "button";
    all.className = "chip" + (sel === "" ? " s" : ""); all.textContent = "الكل";
    all.onclick = () => onPick(""); el.append(all);
    for (const c of S.cats) {
      const b = document.createElement("button"); b.type = "button"; b.className = "chip" + (sel === c.id ? " s" : "");
      b.innerHTML = '<i class="dot" style="background:' + esc(c.color) + '"></i>' + (c.icon ? esc(c.icon) + " " : "") + esc(c.name);
      b.onclick = () => onPick(sel === c.id ? "" : c.id); el.append(b);
    }
  }

  function covers(t, day) {
    const start = t.dueDate || todayKey();
    return start === day || (!!t.endDate && start <= day && day <= t.endDate);
  }

  function renderSideCats() {
    const st = $("sideTags"); if (!st) return;
    st.textContent = "";
    const live = S.todos.filter(t => !t.deleted && !t.done);
    const counts = {};
    for (const t of live) if (t.tag) counts[t.tag] = (counts[t.tag] || 0) + 1;
    const rows = [["", "كل التصنيفات", "#8E8B84", ""], ...S.cats.map(c => [c.id, c.name, c.color, c.icon])];
    for (const [k, label, color, ic] of rows) {
      const b = document.createElement("button"); b.type = "button"; b.className = "tagbtn" + (S.tagF === k ? " on" : "");
      b.innerHTML = '<i class="dot" style="background:' + esc(color) + '"></i><span>' + esc(label) + '</span><i>' + (k ? (counts[k] || 0) : live.length) + '</i>';
      b.onclick = () => { S.tagF = k; if (S.view !== "today" && S.view !== "all") setView("all"); else renderList(); };
      st.append(b);
    }
  }

  function renderList() {
    const all = S.view === "all";
    const wk = $("week");
    if (wk) {
      wk.textContent = "";
      const wide = window.matchMedia("(min-width:980px)").matches;
      const from = wide ? -3 : -2, to = wide ? 4 : 12;
      for (let i = from; i < to; i++) {
        const d = addDays(i), k = dkey(d);
        const b = document.createElement("button"); b.type = "button"; b.className = "day" + (!all && k === S.selDay ? " a" : "");
        b.innerHTML = "<small>" + d.toLocaleDateString("ar-EG", { weekday: "short" }) + "</small><b>" + String(d.getDate()).padStart(2, "0") + "</b>";
        b.onclick = () => { S.selDay = k; setView("today"); };
        wk.append(b);
      }
    }
    const today = todayKey();
    const live = S.todos.filter(t => !t.deleted);
    const dayItems = all ? live : live.filter(t => covers(t, S.selDay));
    const q = S.q.toLowerCase();
    const shown = dayItems
      .filter(t => (!S.tagF || t.tag === S.tagF) && (!q || (t.text + " " + (t.description || "")).toLowerCase().includes(q)))
      .sort((a, b) => (a.done - b.done) || (b.priority - a.priority) || (b.createdAt - a.createdAt));

    $("secTitle").textContent = all ? "كل المهام" : "مهامي";
    $("viewAll").textContent = all ? "اليوم بس" : "عرض الكل";
    chipsHtml($("chips"), S.tagF, (k) => { S.tagF = k; renderList(); renderSideCats(); });

    const ul = $("list"); ul.textContent = "";
    for (const t of shown) {
      const li = document.createElement("li"); li.className = (t.done ? "done" : "") + (S.sel.has(t.id) ? " sel" : "");
      if (S.bulk) {
        const pick = document.createElement("div"); pick.className = "pick" + (S.sel.has(t.id) ? " on" : ""); pick.textContent = S.sel.has(t.id) ? "✓" : "";
        pick.onclick = (e) => { e.stopPropagation(); S.sel.has(t.id) ? S.sel.delete(t.id) : S.sel.add(t.id); renderList(); renderBulk(); };
        li.append(pick);
      }
      const tile = document.createElement("div"); tile.className = "tile"; tile.textContent = t.emoji || "📝";
      const ct = document.createElement("div"); ct.className = "ct";
      const title = document.createElement("span"); title.textContent = t.text; ct.append(title);
      if (t.priority > 0) {
        const p = document.createElement("span"); p.className = "prioTag";
        p.textContent = PRIO_LABEL[t.priority]; ct.append(p);
      }
      if (t.tag && cat(t.tag)) {
        const d = document.createElement("i"); d.className = "dot"; d.style.background = catColor(t.tag); d.style.display = "inline-block"; d.style.marginInlineStart = "6px"; ct.append(d);
      }
      if (t.description) {
        const dd = document.createElement("div"); dd.className = "muted"; dd.style.marginTop = "2px";
        dd.textContent = t.description.length > 80 ? t.description.slice(0, 80) + "…" : t.description; ct.append(dd);
      }
      const dt = document.createElement("div"); dt.className = "dt";
      const showDate = all || !covers(t, S.selDay) || !!t.endDate;
      if (showDate) {
        dt.innerHTML = '<svg viewBox="0 0 24 24"><rect x="3" y="5" width="18" height="16" rx="2"/><path d="M3 10h18M8 3v4M16 3v4"/></svg>';
        dt.append(fmtDay(t.dueDate || today));
        if (t.endDate && t.endDate > (t.dueDate || today)) dt.append(" - " + fmtDay(t.endDate));
      }
      if (t.time) { const s = document.createElement("span"); s.className = "dur"; s.textContent = t.time; dt.append(s); }
      if (t.allDay) { const s = document.createElement("span"); s.className = "dur"; s.textContent = "اليوم كله"; dt.append(s); }
      else if (t.durationMin) {
        const s = document.createElement("span"); s.className = "dur";
        s.innerHTML = '<svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/></svg>';
        s.append(durLabel(t.durationMin)); dt.append(s);
      }
      if (t.subtasks && t.subtasks.length) {
        const s = document.createElement("span"); s.className = "dur";
        s.textContent = "☑ " + t.subtasks.filter(x => x.done).length + "/" + t.subtasks.length; dt.append(s);
      }
      if (t.link) {
        const a = document.createElement("a"); a.className = "dur"; a.href = t.link; a.target = "_blank"; a.rel = "noopener";
        a.textContent = "🔗"; a.onclick = (e) => e.stopPropagation(); dt.append(a);
      }
      const del = document.createElement("button"); del.className = "del"; del.type = "button"; del.setAttribute("aria-label", "امسح"); del.textContent = "✕";
      del.onclick = (e) => { e.stopPropagation(); removeTodo(t); };
      tile.onclick = (e) => { e.stopPropagation(); if (!S.bulk) toggleTodo(t); };
      li.append(tile, ct, dt, del);
      li.onclick = () => { if (S.bulk) { S.sel.has(t.id) ? S.sel.delete(t.id) : S.sel.add(t.id); renderList(); renderBulk(); } else openSheet(t); };
      ul.append(li);
    }
    $("empty").classList.toggle("hidden", shown.length > 0);
    renderBulk();

    const done = dayItems.filter(t => t.done).length, total = dayItems.length, pct = total ? Math.round(done / total * 100) : 0;
    const dash = (188.5 * pct / 100).toFixed(1) + " 188.5";
    if ($("pct")) {
      $("pct").textContent = pct + "%"; $("arc").setAttribute("stroke-dasharray", dash);
      const label = total ? done + " من " + total + " اتعملت" : "مفيش مهام";
      const sub = total && done < total ? "فاضل " + (total - done) : (total ? "خلّصت كل حاجة" : "");
      $("pt").textContent = label; $("ps").textContent = sub;
      $("pctSide").textContent = pct + "%"; $("arcSide").setAttribute("stroke-dasharray", dash);
      $("ptSide").textContent = label; $("psSide").textContent = sub;
    }
  }

  function renderBulk() {
    const bar = $("bulkbar"); if (!bar) return;
    const on = S.bulk;
    bar.classList.toggle("hidden", !on || S.view === "calendar" || S.view === "stats");
    if (!on) return;
    bar.innerHTML = "";
    const b = document.createElement("b"); b.textContent = S.sel.size ? S.sel.size + " متحددين" : "اختار مهام"; bar.append(b);
    const mk = (label, fn, cls) => { const x = document.createElement("button"); x.type = "button"; x.className = "btn sm " + (cls || ""); x.textContent = label; x.onclick = fn; bar.append(x); return x; };
    mk("نجز", () => bulk("complete"), "solid");
    mk("ارجع", () => bulk("uncomplete"));
    mk("أرشف", () => bulk("archive"));
    mk("امسح", () => bulk("delete"), "danger");
    const sel = document.createElement("select");
    sel.innerHTML = '<option value="">نقل لتصنيف…</option>' + S.cats.map(c => '<option value="' + esc(c.id) + '">' + esc(c.name) + '</option>').join("") + '<option value="">بدون تصنيف</option>';
    sel.style.cssText = "height:34px;border-radius:9px;background:var(--card);color:var(--t1);border:1px solid var(--line2);font:inherit;font-size:12px;padding:0 8px";
    sel.onchange = () => { if (sel.value !== null && sel.value !== "") bulk("move", { category: sel.value }); };
    bar.append(sel);
    mk("إلغاء", () => { S.bulk = false; S.sel.clear(); renderList(); });
  }

  async function bulk(action, extra) {
    if (!S.sel.size) { toast("اختار مهمة واحدة على الأقل"); return; }
    try {
      await api("POST", "/todos/bulk", { action, ids: [...S.sel], ...(extra || {}) });
      toast("اتعمل"); S.sel.clear(); await load();
    } catch (e) { toast("مش نافع: " + e.message); }
  }

  /* ---------- شيت المهمة ---------- */

  function blankDraft() {
    return {
      id: null, text: "", emoji: EMOJIS[0], description: "", tag: S.tagF || "",
      day: S.view === "all" ? todayKey() : S.selDay, end: null, time: null, tz: "",
      dur: null, allDay: false, repeat: null, repeatUntil: null, priority: 0, status: "open", reminderMin: null,
      link: "", subtasks: [],
    };
  }

  function openSheet(todo) {
    S.editId = todo ? todo.id : null;
    if (todo) {
      S.draft = {
        id: todo.id, text: todo.text, emoji: todo.emoji || "📝", description: todo.description || "",
        tag: todo.tag || "", day: todo.dueDate || todayKey(), end: todo.endDate || null,
        time: todo.time || null, tz: todo.tz || "", dur: todo.durationMin || null, allDay: !!todo.allDay,
        repeat: todo.repeat || null, repeatUntil: todo.repeatUntil || null, priority: todo.priority || 0,
        reminderMin: todo.reminderMin == null ? null : todo.reminderMin,
        status: todo.status || (todo.done ? "done" : "open"), link: todo.link || "", subtasks: todo.subtasks || [],
      };
      $("sheetTitle").textContent = "تعديل المهمة";
      if (!todo.subtasks) api("GET", "/todos/" + encodeURIComponent(todo.id) + "/subtasks").then(s => { S.draft.subtasks = s || []; drawSubtasks(); }).catch(() => {});
    } else {
      S.draft = blankDraft();
      $("sheetTitle").textContent = "مهمة جديدة";
    }
    $("newText").value = S.draft.text;
    $("desc").value = S.draft.description;
    $("dueTime").value = S.draft.time || "";
    $("tzInput").value = S.draft.tz || "";
    $("link").value = S.draft.link || "";
    $("repeatUntil").value = S.draft.repeatUntil || "";
    $("sheetDelete").style.display = S.editId ? "" : "none";
    drawAttachments();
    $("sheetWrap").classList.remove("hidden");
    drawSheet();
    setTimeout(() => { if (!S.editId) $("newText").focus(); }, 60);
  }

  function drawSheet() {
    const d = S.draft;
    $("pickedEmoji").textContent = d.emoji;
    const em = $("emojis"); em.textContent = "";
    for (const e of EMOJIS) {
      const b = document.createElement("button"); b.type = "button"; b.textContent = e; b.className = e === d.emoji ? "s" : "";
      b.onclick = () => { d.emoji = e; drawSheet(); }; em.append(b);
    }
    chipsHtml($("sheetChips"), d.tag, (k) => { d.tag = k; drawSheet(); });
    const sd = $("sheetDays"); sd.textContent = "";
    [["اليوم", 0], ["بكرة", 1], ["بعد بكرة", 2]].forEach(([l, n]) => {
      const k = dkey(addDays(n)); const b = document.createElement("button"); b.type = "button";
      b.className = "chip" + (d.day === k ? " s" : ""); b.textContent = l;
      b.onclick = () => { d.day = k; drawSheet(); }; sd.append(b);
    });
    $("startDay").value = d.day;
    $("endDay").value = d.end || "";
    const du = $("sheetDur"); du.textContent = "";
    const allChip = document.createElement("button"); allChip.type = "button";
    allChip.className = "chip" + (d.allDay ? " s" : ""); allChip.textContent = "اليوم كله";
    allChip.onclick = () => { d.allDay = !d.allDay; if (d.allDay) d.dur = null; drawSheet(); }; du.append(allChip);
    for (const [m, label] of DURS) {
      const b = document.createElement("button"); b.type = "button";
      b.className = "chip" + (!d.allDay && d.dur === m ? " s" : ""); b.textContent = label;
      b.onclick = () => { d.dur = d.dur === m ? null : m; if (d.dur != null) d.allDay = false; drawSheet(); }; du.append(b);
    }
    const rm = $("sheetRemind"); rm.textContent = "";
    [[null, "بدون تذكير"], [10, "قبلها 10 د"], [30, "قبلها 30 د"], [60, "قبلها ساعة"], [1440, "قبلها يوم"]].forEach(([v, label]) => {
      const b = document.createElement("button"); b.type = "button";
      b.className = "chip" + (d.reminderMin === v ? " s" : ""); b.textContent = label;
      b.onclick = () => { d.reminderMin = v; drawSheet(); }; rm.append(b);
    });
    const rp = $("sheetRepeat"); rp.textContent = "";
    for (const [v, label] of REPEATS) {
      const b = document.createElement("button"); b.type = "button";
      b.className = "chip" + (d.repeat === v ? " s" : ""); b.textContent = label;
      b.onclick = () => { d.repeat = d.repeat === v ? null : v; drawSheet(); }; rp.append(b);
    }
    $("repeatUntilRow").style.display = d.repeat ? "" : "none";
    document.querySelectorAll("#prio button").forEach(b => b.classList.toggle("on", Number(b.dataset.p) === Number(d.priority)));
    document.querySelectorAll("#statusPick button").forEach(b => b.classList.toggle("on", b.dataset.s === d.status));
    drawSubtasks();
  }

  function drawSubtasks() {
    const list = $("subList"); if (!list) return;
    list.textContent = "";
    for (const s of S.draft.subtasks) {
      const row = document.createElement("div"); row.className = "subItem" + (s.done ? " done" : "");
      const cb = document.createElement("input"); cb.type = "checkbox"; cb.checked = !!s.done;
      cb.onchange = async () => {
        s.done = cb.checked;
        if (s.id) { try { await api("PATCH", "/subtasks/" + s.id, { done: s.done }); } catch { toast("مش نافع"); } }
        drawSubtasks();
      };
      const sp = document.createElement("span"); sp.textContent = s.text;
      const x = document.createElement("button"); x.type = "button"; x.className = "x"; x.textContent = "✕";
      x.onclick = async () => {
        if (s.id) { try { await api("DELETE", "/subtasks/" + s.id); } catch {} }
        S.draft.subtasks = S.draft.subtasks.filter(z => z !== s); drawSubtasks();
      };
      row.append(cb, sp, x); list.append(row);
    }
  }

  async function drawAttachments() {
    const box = $("attList"); if (!box) return;
    box.textContent = "";
    if (!S.editId) { $("attField").style.display = "none"; return; }
    $("attField").style.display = "";
    try {
      const list = await api("GET", "/todos/" + encodeURIComponent(S.editId) + "/attachments");
      if (!list.length) { const p = document.createElement("div"); p.className = "muted"; p.textContent = "مفيش مرفقات."; box.append(p); return; }
      for (const a of list) {
        const row = document.createElement("div"); row.className = "subItem";
        const link = document.createElement("a");
        link.href = base() + "/attachments/" + a.id;
        link.target = "_blank"; link.rel = "noopener";
        link.textContent = "📎 " + a.filename + " (" + Math.round(a.size / 1024) + " ك)";
        link.style.cssText = "flex:1;color:var(--t1);text-decoration:none;font-size:12px";
        const x = document.createElement("button"); x.type = "button"; x.className = "x"; x.textContent = "✕";
        x.onclick = async () => { try { await api("DELETE", "/attachments/" + a.id); drawAttachments(); } catch { toast("مش نافع"); } };
        row.append(link, x); box.append(row);
      }
    } catch { box.innerHTML = '<span class="muted">مش قادر أجيب المرفقات</span>'; }
  }

  async function uploadAttachment(file) {
    if (!S.editId || !file) return;
    if (file.size > 512 * 1024) { toast("الملف أكبر من 512 كيلو"); return; }
    const data = await new Promise((res, rej) => {
      const r = new FileReader(); r.onload = () => res(String(r.result).split(",")[1] || ""); r.onerror = rej; r.readAsDataURL(file);
    });
    try {
      await api("POST", "/todos/" + encodeURIComponent(S.editId) + "/attachments", { filename: file.name, mime: file.type || "application/octet-stream", data });
      toast("اترفع"); drawAttachments();
    } catch (e) { toast("مش نافع: " + e.message); }
  }

  async function saveSheet() {
    const d = S.draft;
    const text = $("newText").value.trim();
    if (!text) { toast("اكتب اسم المهمة"); return; }
    d.text = text;
    d.description = $("desc").value.trim();
    d.time = $("dueTime").value || null;
    d.tz = $("tzInput").value.trim() || null;
    d.link = $("link").value.trim() || null;
    d.repeatUntil = $("repeatUntil").value || null;
    if (d.end && d.end <= d.day) d.end = null;

    const body = {
      text: d.text, description: d.description, emoji: d.emoji, category: d.tag || "",
      dueDate: d.day, endDate: d.end, time: d.time, tz: d.tz, durationMin: d.allDay ? null : d.dur,
      allDay: d.allDay, repeat: d.repeat, repeatUntil: d.repeat ? d.repeatUntil : null,
      priority: d.priority, status: d.status, done: d.status === "done", link: d.link, reminderMin: d.reminderMin,
    };
    try {
      let id = S.editId;
      if (S.editId) await api("PATCH", "/todos/" + encodeURIComponent(S.editId), body);
      else {
        const created = await api("POST", "/todos", { ...body, id: uuid() });
        id = created && created.id;
      }
      if (id) {
        for (const s of d.subtasks) if (!s.id) { try { await api("POST", "/todos/" + encodeURIComponent(id) + "/subtasks", { text: s.text }); } catch {} }
      }
      closeSheet(); await load(); toast(S.editId ? "اتعدّلت" : "اتضافت");
    } catch (e) { toast("مش نافع: " + e.message); }
  }

  const closeSheet = () => $("sheetWrap").classList.add("hidden");

  async function removeTodo(t) {
    t.deleted = true; renderList();
    try { await api("DELETE", "/todos/" + encodeURIComponent(t.id)); await load(); }
    catch { setStatus("الحذف ماتمش، جرّب تاني", true); await load(); }
  }

  async function toggleTodo(t) {
    const next = !t.done;
    t.done = next; t.status = next ? "done" : "open"; renderList();
    try { await api("PATCH", "/todos/" + encodeURIComponent(t.id), { done: next, status: t.status }); }
    catch { setStatus("التعديل ماتحفظش، جرّب تاني", true); await load(); }
  }

  /* ---------- إدارة التصنيفات ---------- */

  function openCats() { $("catWrap").classList.remove("hidden"); drawCats(); }
  const closeCats = () => $("catWrap").classList.add("hidden");

  function drawCats() {
    const list = $("catList"); list.textContent = "";
    if (!S.cats.length) { const p = document.createElement("div"); p.className = "muted"; p.textContent = "مفيش تصنيفات لسه."; list.append(p); }
    S.cats.forEach((c, i) => {
      const row = document.createElement("div"); row.className = "catRow";
      const dot = document.createElement("i"); dot.className = "dot"; dot.style.background = c.color;
      const ic = document.createElement("div"); ic.className = "ic"; ic.textContent = c.icon || "•";
      const b = document.createElement("b"); b.textContent = c.name;
      const tools = document.createElement("div"); tools.className = "tools";
      const mk = (label, fn, title) => { const x = document.createElement("button"); x.type = "button"; x.textContent = label; x.title = title || label; x.onclick = fn; tools.append(x); return x; };
      mk("↑", () => moveCat(i, -1), "فوق");
      mk("↓", () => moveCat(i, 1), "تحت");
      mk("✎", () => startCatEdit(c), "تعديل");
      mk("✕", () => deleteCat(c), "حذف");
      row.append(dot, ic, b, tools); list.append(row);
    });
    const colors = $("catColors"); colors.textContent = "";
    for (const col of CAT_COLORS) {
      const b = document.createElement("button"); b.type = "button"; b.style.background = col;
      b.className = S.catDraft.color === col ? "on" : ""; b.onclick = () => { S.catDraft.color = col; drawCats(); };
      colors.append(b);
    }
    const icons = $("catIcons"); icons.textContent = "";
    for (const e of EMOJIS.concat(["🧠","🏫","🧾","🎧","🚀","🧘","🐧","☕"])) {
      const b = document.createElement("button"); b.type = "button"; b.textContent = e;
      b.className = S.catDraft.icon === e ? "on" : ""; b.onclick = () => { S.catDraft.icon = e; drawCats(); };
      icons.append(b);
    }
    $("catSave").textContent = S.catEdit ? "احفظ التعديل" : "ضيف التصنيف";
    $("catCancelEdit").classList.toggle("hidden", !S.catEdit);
  }

  function startCatEdit(c) {
    S.catEdit = c.id; S.catDraft = { color: c.color, icon: c.icon || "•" };
    $("catName").value = c.name; drawCats(); $("catName").focus();
  }

  async function saveCat() {
    const name = $("catName").value.trim();
    if (!name) { toast("اكتب اسم التصنيف"); return; }
    try {
      if (S.catEdit) await api("PATCH", "/categories/" + encodeURIComponent(S.catEdit), { name, color: S.catDraft.color, icon: S.catDraft.icon });
      else await api("POST", "/categories", { name, color: S.catDraft.color, icon: S.catDraft.icon });
      S.catEdit = null; S.catDraft = { color: CAT_COLORS[0], icon: "📚" }; $("catName").value = "";
      await load(); drawCats(); toast("اتحفظ");
    } catch (e) { toast("مش نافع: " + e.message); }
  }

  async function deleteCat(c) {
    if (!confirm('تحذف تصنيف "' + c.name + '"؟ المهام بتاعته هتفضل موجودة من غير تصنيف.')) return;
    try { await api("DELETE", "/categories/" + encodeURIComponent(c.id)); await load(); drawCats(); toast("اتحذف"); }
    catch (e) { toast("مش نافع: " + e.message); }
  }

  async function moveCat(i, dir) {
    const j = i + dir;
    if (j < 0 || j >= S.cats.length) return;
    const order = S.cats.map(c => c.id);
    [order[i], order[j]] = [order[j], order[i]];
    try { S.cats = await api("POST", "/categories/reorder", { order }); renderAll(); drawCats(); }
    catch (e) { toast("مش نافع: " + e.message); }
  }

  /* ---------- التقويم ---------- */

  function renderCalendar() {
    const m = S.calMonth;
    const first = new Date(m.getFullYear(), m.getMonth(), 1);
    const startDow = (first.getDay() + 6) % 7; // الاتنين = 0
    const days = new Date(m.getFullYear(), m.getMonth() + 1, 0).getDate();
    $("calTitle").textContent = first.toLocaleDateString("ar-EG-u-nu-latn", { month: "long", year: "numeric" });
    const grid = $("calGrid"); grid.textContent = "";
    const today = todayKey();
    const live = S.todos.filter(t => !t.deleted && !t.done);
    for (let i = 0; i < startDow; i++) {
      const c = document.createElement("div"); c.className = "calCell out"; grid.append(c);
    }
    for (let d = 1; d <= days; d++) {
      const dt = new Date(m.getFullYear(), m.getMonth(), d);
      const k = dkey(dt);
      const cell = document.createElement("div"); cell.className = "calCell" + (k === today ? " today" : "");
      const num = document.createElement("div"); num.className = "d"; num.textContent = d; cell.append(num);
      const items = live.filter(t => covers(t, k)).slice(0, 3);
      for (const t of items) {
        const pill = document.createElement("div"); pill.className = "pill";
        pill.style.borderInlineStart = "3px solid " + catColor(t.tag);
        pill.textContent = (t.time ? t.time + " " : "") + t.text;
        pill.onclick = (e) => { e.stopPropagation(); openSheet(t); };
        cell.append(pill);
      }
      const more = live.filter(t => covers(t, k)).length - items.length;
      if (more > 0) { const s = document.createElement("div"); s.className = "pill"; s.textContent = "+" + more; cell.append(s); }
      cell.onclick = () => { S.selDay = k; setView("today"); };
      grid.append(cell);
    }
  }

  /* ---------- الإحصائيات ---------- */

  async function loadStats() {
    try {
      const s = await api("GET", "/stats?days=30");
      S.stats = s;
      const grid = $("statGrid"); grid.textContent = "";
      const stat = (v, label) => { const d = document.createElement("div"); d.className = "stat"; d.innerHTML = "<b>" + esc(v) + "</b><small>" + esc(label) + "</small>"; grid.append(d); };
      stat(s.total, "كل المهام");
      stat(s.open, "مفتوحة");
      stat(s.done, "منجزة");
      stat(s.streak + " يوم", "سلسلة إنجاز");
      const bars = $("statBars"); bars.textContent = "";
      const max = Math.max(1, ...s.week.map(w => w.count));
      for (const w of s.week) {
        const b = document.createElement("div"); b.className = "bar";
        const i = document.createElement("i"); i.style.height = Math.max(4, Math.round((w.count / max) * 92)) + "%";
        const u = document.createElement("u"); u.textContent = new Date(w.day + "T12:00:00").toLocaleDateString("ar-EG", { weekday: "short" });
        b.append(i, u); bars.append(b);
      }
      const cats = $("statCats"); cats.textContent = "";
      for (const c of s.byCategory) {
        const row = document.createElement("div"); row.className = "catBar";
        const pct = c.total ? Math.round((c.done / c.total) * 100) : 0;
        row.innerHTML = '<span style="min-width:74px">' + esc(c.name) + '</span><div class="track"><div class="fill" style="width:' + pct + '%;background:' + esc(c.color) + '"></div></div><span class="muted">' + c.done + "/" + c.total + "</span>";
        cats.append(row);
      }
    } catch (e) { toast("مش قادر أجيب الإحصائيات"); }
  }

  /* ---------- النشاط ---------- */

  const ACT_LABEL = {
    "task.created": "أضاف مهمة", "task.updated": "عدّل مهمة", "task.completed": "خلّص مهمة",
    "task.deleted": "مسح مهمة", "task.bulk": "تعديل جماعي", "task.archived": "أرشف مهمة", "task.reopened": "رجّع مهمة",
    "category.created": "أضاف تصنيف", "category.updated": "عدّل تصنيف", "category.deleted": "مسح تصنيف",
    "category.reordered": "رتّب التصنيفات", "subtask.created": "أضاف خطوة", "token.created": "عمل توكن",
    "token.revoked": "ألغى توكن", "webhook.created": "ضاف ويبهوك", "webhook.deleted": "مسح ويبهوك",
    "data.imported": "استورد بيانات", "attachment.added": "ضاف مرفق",
  };

  async function loadActivity() {
    try {
      const rows = await api("GET", "/activity?limit=80");
      const box = $("actList"); box.textContent = "";
      if (!rows.length) { box.innerHTML = '<span class="muted">مفيش نشاط لسه.</span>'; return; }
      for (const r of rows) {
        const row = document.createElement("div"); row.className = "actRow";
        const ic = document.createElement("div"); ic.className = "ic"; ic.textContent = "•";
        const body = document.createElement("div"); body.className = "grow";
        const what = (ACT_LABEL[r.action] || r.action);
        const detail = r.detail && (r.detail.text || r.detail.name || r.detail.action || "");
        body.innerHTML = "<div>" + esc(what) + (detail ? " — " + esc(String(detail).slice(0, 70)) : "") + "</div>" +
          '<div class="t">' + new Date(r.ts).toLocaleString("ar-EG-u-nu-latn", { day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" }) + " · " + esc(r.actor) + "</div>";
        row.append(ic, body); box.append(row);
      }
    } catch { toast("مش قادر أجيب النشاط"); }
  }

  /* ---------- الإعدادات ---------- */

  async function loadSettings() {
    $("apiBase").textContent = base() + "/openapi.json";
    pushState();
    loadPasskeys();
    try {
      S.tokens = await api("GET", "/tokens");
      const box = $("tokenList"); box.textContent = "";
      if (!S.tokens.length) box.innerHTML = '<span class="muted">مفيش توكنات لسه. التوكن ده لدخول التطبيق أو أي أداة تانية على حسابك.</span>';
      for (const t of S.tokens) {
        const row = document.createElement("div"); row.className = "setRow";
        const g = document.createElement("div"); g.className = "grow";
        g.innerHTML = "<b>" + esc(t.name) + (t.revoked ? " (ملغي)" : "") + "</b><small>" + esc(t.scopes.join(" + ")) +
          " · اتعمل " + new Date(t.createdAt).toLocaleDateString("ar-EG-u-nu-latn") +
          (t.lastUsedAt ? " · آخر استخدام " + new Date(t.lastUsedAt).toLocaleDateString("ar-EG-u-nu-latn") : "") +
          (t.expiresAt ? " · بينتهي " + new Date(t.expiresAt).toLocaleDateString("ar-EG-u-nu-latn") : "") + "</small>";
        row.append(g);
        if (!t.revoked) {
          const b = document.createElement("button"); b.type = "button"; b.className = "btn sm danger"; b.textContent = "إلغاء";
          b.onclick = async () => { try { await api("DELETE", "/tokens/" + t.id); toast("اتلغى"); loadSettings(); } catch (e) { toast("مش نافع"); } };
          row.append(b);
        }
        box.append(row);
      }
    } catch (e) { /* التوكن نفسه مش admin */ }

    try {
      S.hooks = await api("GET", "/webhooks");
      const box = $("hookList"); box.textContent = "";
      if (!S.hooks.length) box.innerHTML = '<span class="muted">مفيش ويبهوكس.</span>';
      for (const h of S.hooks) {
        const row = document.createElement("div"); row.className = "setRow";
        const g = document.createElement("div"); g.className = "grow";
        g.innerHTML = "<b dir=\"ltr\" style=\"text-align:start;overflow-wrap:anywhere\">" + esc(h.url) + "</b><small>" + esc(h.events.join(", ")) +
          (h.lastStatus != null ? " · آخر رد " + h.lastStatus : "") + "</small>";
        const b = document.createElement("button"); b.type = "button"; b.className = "btn sm danger"; b.textContent = "امسح";
        b.onclick = async () => { try { await api("DELETE", "/webhooks/" + h.id); toast("اتمسح"); loadSettings(); } catch { toast("مش نافع"); } };
        row.append(g, b); box.append(row);
      }
    } catch {}
    $("expJson").href = base() + "/export?format=json";
    $("expCsv").href = base() + "/export?format=csv";
    if (S.user) $("acctName").textContent = "@" + S.user.username;
  }

  async function createToken() {
    const name = $("tokName").value.trim() || "Token";
    const scopes = [];
    if ($("scopeRead").checked) scopes.push("read");
    if ($("scopeWrite").checked) scopes.push("write");
    if (!scopes.length) { toast("اختار قراءة أو كتابة"); return; }
    try {
      const t = await api("POST", "/tokens", { name, scopes });
      $("tokenReveal").innerHTML = '<div class="tokenBox">' + esc(t.token) + '</div><div class="hint">انسخ التوكن ده دلوقتي — مش هيتعرض تاني.</div>';
      $("tokName").value = ""; loadSettings(); toast("التوكن جاهز");
    } catch (e) { toast("مش نافع: " + e.message); }
  }

  async function createHook() {
    const url = $("hookUrl").value.trim();
    if (!url) { toast("اكتب الرابط"); return; }
    try {
      const h = await api("POST", "/webhooks", { url });
      $("hookUrl").value = "";
      loadSettings();
      $("tokenReveal").innerHTML = '<div class="tokenBox">secret: ' + esc(h.secret) + '</div><div class="hint">ده السر اللي بيتوقّع بيه كل طلب (HMAC-SHA256 في X-GT-Signature).</div>';
      toast("اتضاف");
    } catch (e) { toast("مش نافع: " + e.message); }
  }

  function applyTheme(t) {
    document.body.dataset.theme = t === "light" ? "light" : "dark";
    localStorage.setItem(LS.theme, t);
  }

  /* ---------- التذكيرات (الصفحة مفتوحة) ---------- */

  function checkReminders() {
    if (!("Notification" in window) || Notification.permission !== "granted") return;
    const now = new Date();
    const key = todayKey();
    for (const t of S.todos) {
      if (t.deleted || t.done || !t.time || t.reminderMin == null) continue;
      if ((t.dueDate || key) !== key) continue;
      const [h, m] = t.time.split(":").map(Number);
      const due = new Date(); due.setHours(h, m, 0, 0);
      const remind = new Date(due.getTime() - t.reminderMin * 60000);
      const diff = now - remind;
      if (diff >= 0 && diff < 60000 && !t._notified) {
        t._notified = true;
        try { new Notification("Tend", { body: t.text, tag: t.id }); } catch {}
      }
    }
  }

  /* ---------- ربط الأحداث ---------- */

  let authMode = "login";
  function setAuthMode(m) {
    authMode = m;
    $("loginTitle").textContent = m === "signup" ? "اعمل حساب جديد" : "سجّل دخولك";
    $("loginSub").textContent = m === "signup"
      ? "اختار اسم مستخدم وكلمة سر. كل حساب ليه مهامه لوحده، ومحدش بيشوف مهام التاني."
      : "ادخل باسم المستخدم وكلمة السر بتوعك.";
    $("signupNameField").classList.toggle("hidden", m !== "signup");
    $("loginGo").textContent = m === "signup" ? "اعمل الحساب" : "دخول";
    $("toSignup").textContent = m === "signup" ? "عندي حساب — دخول" : "معنديش حساب — أعمل حساب جديد";
    $("password").setAttribute("autocomplete", m === "signup" ? "new-password" : "current-password");
    $("loginErr").textContent = "";
  }

  const AUTH_ERRORS = {
    username_taken: "الاسم ده محجوز، جرّب غيره",
    bad_username: "اسم المستخدم حروف إنجليزي أو أرقام أو . _ - من ٣ لـ ٣٢ حرف",
    weak_password: "كلمة السر لازم ٨ حروف على الأقل",
    invalid_credentials: "اسم المستخدم أو كلمة السر غلط",
    too_many_attempts: "محاولات كتير غلط — استنى ربع ساعة وجرّب تاني",
  };

  $("toSignup").onclick = () => setAuthMode(authMode === "signup" ? "login" : "signup");

  $("loginForm").onsubmit = async (e) => {
    e.preventDefault();
    const username = $("username").value.trim();
    const password = $("password").value;
    const errBox = $("loginErr"); errBox.textContent = "";
    if (!username || !password) { errBox.textContent = "اكتب اسم المستخدم وكلمة السر"; return; }
    if (authMode === "signup" && password.length < 8) { errBox.textContent = AUTH_ERRORS.weak_password; return; }
    const btn = $("loginGo"); btn.disabled = true;
    try {
      const res = await fetch(base() + "/auth/" + (authMode === "signup" ? "signup" : "login"), {
        method: "POST", credentials: "same-origin",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ username, password, displayName: $("displayName").value.trim() }),
      });
      const j = await res.json().catch(() => ({}));
      if (!res.ok) { errBox.textContent = AUTH_ERRORS[j.error] || "مش نافع، جرّب تاني"; return; }
      S.user = j.user; $("password").value = ""; $("displayName").value = "";
      setStatus(""); start();
    } catch { errBox.textContent = "مش قادر أوصل للسيرفر، اتأكد من النت"; }
    finally { btn.disabled = false; }
  };

  /* ---------- البصمة (passkey) ---------- */

  const pkSupported = !!(window.PublicKeyCredential && navigator.credentials && navigator.credentials.create && navigator.credentials.get);
  const pkB64 = (buf) => {
    const b = new Uint8Array(buf); let s = "";
    for (let i = 0; i < b.length; i++) s += String.fromCharCode(b[i]);
    return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
  };
  const pkUnb64 = (v) => {
    const s = String(v).replace(/-/g, "+").replace(/_/g, "/");
    const p = s.length % 4 ? s + "=".repeat(4 - (s.length % 4)) : s;
    const bin = atob(p); const out = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
    return out;
  };

  if (pkSupported) $("passkeyGo").classList.remove("hidden");

  $("passkeyGo").onclick = async () => {
    const errBox = $("loginErr"); errBox.textContent = "";
    const btn = $("passkeyGo"); btn.disabled = true;
    try {
      const r = await fetch(base() + "/auth/passkey/login/options", {
        method: "POST", credentials: "same-origin",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ username: $("username").value.trim() }),
      });
      const opt = await r.json().catch(() => ({}));
      if (!r.ok) { errBox.textContent = "مفيش بصمة متسجلة. ادخل بكلمة السر وأضف بصمة من الإعدادات."; return; }
      const pk = opt.publicKey;
      pk.challenge = pkUnb64(pk.challenge);
      pk.allowCredentials = (pk.allowCredentials || []).map((c) => ({ type: c.type, id: pkUnb64(c.id) }));
      const assertion = await navigator.credentials.get({ publicKey: pk });
      const res = assertion.response;
      const v = await fetch(base() + "/auth/passkey/login/verify", {
        method: "POST", credentials: "same-origin",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          challengeId: opt.challengeId,
          credentialId: pkB64(assertion.rawId),
          clientDataJSON: pkB64(res.clientDataJSON),
          authenticatorData: pkB64(res.authenticatorData),
          signature: pkB64(res.signature),
        }),
      });
      const j = await v.json().catch(() => ({}));
      if (!v.ok) { errBox.textContent = "البصمة مش مقبولة، ادخل بكلمة السر"; return; }
      S.user = j.user; setStatus(""); start();
    } catch (e) {
      errBox.textContent = "البصمة ما تمتش، جرّب تاني أو ادخل بكلمة السر";
    } finally { btn.disabled = false; }
  };

  async function loadPasskeys() {
    const box = $("passkeyList");
    if (!box) return;
    try {
      const r = await api("GET", "/auth/passkey");
      const list = r.passkeys || [];
      box.textContent = "";
      if (!list.length) { box.innerHTML = '<span class="muted">مفيش بصمة على الحساب ده لسه.</span>'; return; }
      for (const k of list) {
        const row = document.createElement("div"); row.className = "setRow";
        const g = document.createElement("div"); g.className = "grow";
        g.innerHTML = "<b>" + esc(k.label || "بصمة") + "</b><small>اتضافت " +
          new Date(k.createdAt || 0).toLocaleDateString("ar-EG-u-nu-latn") +
          (k.lastUsedAt ? " · آخر استخدام " + new Date(k.lastUsedAt).toLocaleDateString("ar-EG-u-nu-latn") : "") + "</small>";
        const b = document.createElement("button"); b.className = "btn sm ghost"; b.type = "button"; b.textContent = "امسح";
        b.onclick = async () => {
          if (!confirm("تمسح البصمة دي؟")) return;
          try { await api("POST", "/auth/passkey/remove", { id: k.id }); loadPasskeys(); toast("اتمسحت"); } catch { toast("مش نافع"); }
        };
        row.appendChild(g); row.appendChild(b); box.appendChild(row);
      }
    } catch { box.innerHTML = '<span class="muted">مش قادر أقرأ البصمات.</span>'; }
  }

  $("addPasskey").onclick = async () => {
    const btn = $("addPasskey");
    if (!pkSupported) { toast("المتصفح ده مش بيدعم البصمة"); return; }
    btn.disabled = true;
    try {
      const r = await api("POST", "/auth/passkey/register/options", {});
      const pk = r.publicKey;
      pk.challenge = pkUnb64(pk.challenge);
      pk.user = { id: pkUnb64(pk.user.id), name: pk.user.name, displayName: pk.user.displayName };
      pk.excludeCredentials = (pk.excludeCredentials || []).map((c) => ({ type: c.type, id: pkUnb64(c.id) }));
      const cred = await navigator.credentials.create({ publicKey: pk });
      const res = cred.response;
      const spki = res.getPublicKey ? res.getPublicKey() : null;
      if (!spki) { toast("المتصفح مش راضي يشارك المفتاح"); return; }
      await api("POST", "/auth/passkey/register/verify", {
        challengeId: r.challengeId,
        credentialId: pkB64(cred.rawId),
        clientDataJSON: pkB64(res.clientDataJSON),
        authenticatorData: pkB64(res.getAuthenticatorData ? res.getAuthenticatorData() : res.authenticatorData),
        publicKey: pkB64(spki),
        alg: res.getPublicKeyAlgorithm ? res.getPublicKeyAlgorithm() : -7,
        label: (navigator.platform || "الجهاز").slice(0, 40),
      });
      toast("البصمة اتضافت ✓");
      loadPasskeys();
    } catch (e) {
      toast("البصمة ما تمتش");
    } finally { btn.disabled = false; }
  };

  $("logout3").onclick = () => logout(false);
  $("chPass").onclick = async () => {
    const cur = $("curPass").value, nw = $("newPass").value;
    if (nw.length < 8) { toast("كلمة السر الجديدة لازم ٨ حروف"); return; }
    try {
      await api("POST", "/auth/password", { current: cur, new: nw });
      $("curPass").value = ""; $("newPass").value = ""; toast("اتغيرت ✓");
    } catch (e) { toast(e.message === "invalid_credentials" ? "كلمة السر الحالية غلط" : "مش نافع"); }
  };

  $("taskForm").onsubmit = (e) => { e.preventDefault(); saveSheet(); };
  $("fab").onclick = () => openSheet(null);
  $("newBtn").onclick = () => openSheet(null);
  $("scrim").onclick = closeSheet;
  $("cancel").onclick = closeSheet;
  $("sheetClose").onclick = closeSheet;
  $("sheetDelete").onclick = async () => {
    if (!S.editId) return;
    const t = S.todos.find(x => x.id === S.editId);
    if (!confirm("تحذف المهمة دي؟")) return;
    closeSheet();
    if (t) removeTodo(t);
  };
  $("startDay").onchange = (e) => {
    const v = e.target.value; if (!/^\d{4}-\d{2}-\d{2}$/.test(v)) return;
    S.draft.day = v; if (S.draft.end && S.draft.end <= v) S.draft.end = null; drawSheet();
  };
  $("endDay").onchange = (e) => {
    const v = e.target.value;
    S.draft.end = /^\d{4}-\d{2}-\d{2}$/.test(v) && v > S.draft.day ? v : null; drawSheet();
  };
  $("repeatUntil").onchange = (e) => { S.draft.repeatUntil = e.target.value || null; };
  document.querySelectorAll("#prio button").forEach(b => b.onclick = () => { S.draft.priority = Number(b.dataset.p); drawSheet(); });
  document.querySelectorAll("#statusPick button").forEach(b => b.onclick = () => { S.draft.status = b.dataset.s; drawSheet(); });
  $("attFile").onchange = (e) => { const f = e.target.files && e.target.files[0]; if (f) uploadAttachment(f); e.target.value = ""; };
  $("subAdd").onclick = () => {
    const v = $("subText").value.trim(); if (!v) return;
    S.draft.subtasks.push({ id: null, text: v, done: false }); $("subText").value = ""; drawSubtasks();
  };
  $("subText").addEventListener("keydown", (e) => { if (e.key === "Enter") { e.preventDefault(); $("subAdd").click(); } });

  $("viewAll").onclick = () => setView(S.view === "all" ? "today" : "all");
  document.querySelectorAll("[data-view]").forEach(b => b.onclick = () => setView(b.dataset.view));
  $("searchBtn").onclick = () => { const s = $("search"); s.classList.toggle("hidden"); if (s.classList.contains("hidden")) { S.q = ""; s.value = ""; renderList(); } else s.focus(); };
  $("search").oninput = (e) => { S.q = e.target.value.trim(); renderList(); };
  $("logout").onclick = () => logout(false);
  $("logout2").onclick = () => logout(false);
  $("aboutBtn").onclick = () => $("aboutWrap").classList.remove("hidden");
  $("aboutBtn2").onclick = () => $("aboutWrap").classList.remove("hidden");
  $("aboutClose").onclick = () => $("aboutWrap").classList.add("hidden");
  $("aboutScrim").onclick = () => $("aboutWrap").classList.add("hidden");
  $("manageCats").onclick = openCats;
  $("catClose").onclick = closeCats;
  $("catScrim").onclick = closeCats;
  $("catSave").onclick = saveCat;
  $("catCancelEdit").onclick = () => { S.catEdit = null; $("catName").value = ""; drawCats(); };
  $("calPrev").onclick = () => { S.calMonth = new Date(S.calMonth.getFullYear(), S.calMonth.getMonth() - 1, 1); renderCalendar(); };
  $("calNext").onclick = () => { S.calMonth = new Date(S.calMonth.getFullYear(), S.calMonth.getMonth() + 1, 1); renderCalendar(); };
  $("calToday").onclick = () => { S.calMonth = new Date(); renderCalendar(); };
  /* ---------- إشعارات الويب بوش ---------- */
  const urlB64ToUint8 = (s) => {
    const pad = "=".repeat((4 - (s.length % 4)) % 4);
    const b = atob((s + pad).replace(/-/g, "+").replace(/_/g, "/"));
    const out = new Uint8Array(b.length);
    for (let i = 0; i < b.length; i++) out[i] = b.charCodeAt(i);
    return out;
  };

  async function pushState() {
    const btn = $("notifBtn");
    if (!("serviceWorker" in navigator) || !("PushManager" in window)) {
      btn.textContent = "مش مدعوم";
      btn.disabled = true;
      return;
    }
    try {
      const reg = await navigator.serviceWorker.getRegistration("/");
      const sub = reg && (await reg.pushManager.getSubscription());
      btn.textContent = sub ? "اتفعّلت ✓ (اقفلها)" : "فعّل";
    } catch { btn.textContent = "فعّل"; }
  }

  async function togglePush() {
    if (!("serviceWorker" in navigator) || !("PushManager" in window)) { toast("المتصفح ده مش بيدعم الإشعارات"); return; }
    const btn = $("notifBtn");
    btn.disabled = true;
    try {
      const reg = await navigator.serviceWorker.register("/sw.js", { scope: "/" });
      await navigator.serviceWorker.ready;
      const existing = await reg.pushManager.getSubscription();
      if (existing) {
        await api("POST", "/push/unsubscribe", { endpoint: existing.endpoint });
        await existing.unsubscribe();
        toast("الإشعارات اتقفلت");
      } else {
        const perm = await Notification.requestPermission();
        if (perm !== "granted") { toast("المتصفح رافض الإشعارات — فعّلها من إعدادات الموقع"); return; }
        const { key } = await api("GET", "/push/key");
        if (!key) { toast("الإشعارات مش متظبطة على السيرفر"); return; }
        const sub = await reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: urlB64ToUint8(key) });
        await api("POST", "/push/subscribe", { subscription: sub.toJSON() });
        toast("الإشعارات اتفعّلت ✓");
      }
    } catch (e) {
      toast("مش نافع، جرب تاني");
    } finally {
      btn.disabled = false;
      pushState();
    }
  }

  $("notifBtn").onclick = togglePush;
  $("themeBtn").onclick = () => { applyTheme(document.body.dataset.theme === "light" ? "dark" : "light"); };
  $("newToken").onclick = createToken;
  $("newHook").onclick = createHook;
  $("impFile").onchange = async (e) => {
    const f = e.target.files && e.target.files[0]; if (!f) return;
    try {
      const data = JSON.parse(await f.text());
      const r = await api("POST", "/import", data);
      toast("اتضاف " + (r.createdTasks || 0) + " مهمة و " + (r.createdCategories || 0) + " تصنيف");
      await load();
    } catch (err) { toast("الملف مش صالح"); }
  };

  document.addEventListener("keydown", (e) => {
    const tag = (e.target.tagName || "").toLowerCase();
    if (tag === "input" || tag === "textarea" || tag === "select") return;
    if (e.key === "Escape") { closeSheet(); closeCats(); $("aboutWrap").classList.add("hidden"); }
    else if (e.key === "n" || e.key === "N") { e.preventDefault(); openSheet(null); }
    else if (e.key === "/") { e.preventDefault(); $("search").classList.remove("hidden"); $("search").focus(); }
    else if (/^[1-5]$/.test(e.key)) setView(VIEWS[Number(e.key) - 1]);
  });

  document.addEventListener("visibilitychange", () => { if (!document.hidden && S.user) load(); });

  function start() {
    show(true); setView(S.view); load();
    clearInterval(S.timer); S.timer = setInterval(() => { if (!document.hidden) { load(); checkReminders(); } }, 20000);
  }

  applyTheme(localStorage.getItem(LS.theme) || "dark");

  // أول حاجة: هل فيه جلسة شغالة؟ لو مفيش، شاشة الدخول.
  (async () => {
    try {
      const r = await fetch(base() + "/auth/me", { credentials: "same-origin" });
      if (r.ok) { const j = await r.json(); S.user = j.user; start(); return; }
    } catch {}
    show(false);
  })();
  if ("Notification" in window && Notification.permission === "default") {
    document.addEventListener("click", function once() {
      try { Notification.requestPermission(); } catch {}
      document.removeEventListener("click", once);
    }, { once: true });
  }
})();
