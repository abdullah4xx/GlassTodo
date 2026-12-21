// اختبار العزل بين الحسابات — بيشتغل على الـWorker الحقيقي.
//   GT_BASE=https://glasstodo.abdullah684u.workers.dev node test/isolation.mjs
// GT_LEGACY (اختياري): كلمة سر المزامنة القديمة، لاختبار إنها بتفتح حساب صاحب النسخة القديمة بس.
const BASE = (process.env.GT_BASE || "https://glasstodo.abdullah684u.workers.dev").replace(/\/+$/, "");
const LEGACY = process.env.GT_LEGACY || "";

let pass = 0, fail = 0;
const ok = (name, cond, extra = "") => {
  if (cond) { pass++; console.log("  ✓ " + name); }
  else { fail++; console.log("  ✗ " + name + (extra ? " — " + extra : "")); }
};

const jar = () => ({ cookie: "" });

async function call(method, path, { body, cookie, token, origin } = {}) {
  const headers = {};
  if (body !== undefined) headers["Content-Type"] = "application/json";
  if (cookie) headers["Cookie"] = cookie;
  if (token) headers["Authorization"] = "Bearer " + token;
  if (origin) headers["Origin"] = origin;
  const res = await fetch(BASE + path, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
    redirect: "manual",
  });
  const setCookie = res.headers.get("set-cookie") || "";
  const m = /gt_session=([^;]+)/.exec(setCookie);
  let data = null;
  const text = await res.text();
  try { data = text ? JSON.parse(text) : null; } catch { data = text; }
  return { status: res.status, data, cookie: m ? "gt_session=" + m[1] : "", setCookie };
}

const rnd = () => Math.random().toString(36).slice(2, 8);

(async () => {
  const tag = rnd();
  const A = { username: "test-a-" + tag, password: "pass-" + tag + "-A" };
  const B = { username: "test-b-" + tag, password: "pass-" + tag + "-B" };
  console.log("Base: " + BASE + "\nAccounts: " + A.username + " / " + B.username + "\n");

  console.log("signup");
  const sa = await call("POST", "/auth/signup", { body: { ...A, displayName: "A" }, origin: BASE });
  ok("A signup 201", sa.status === 201, JSON.stringify(sa.data));
  ok("A got a session cookie", !!sa.cookie);
  const sb = await call("POST", "/auth/signup", { body: { ...B, displayName: "B" }, origin: BASE });
  ok("B signup 201", sb.status === 201, JSON.stringify(sb.data));
  ok("ids differ", sa.data.user.id !== sb.data.user.id);

  const dup = await call("POST", "/auth/signup", { body: { ...A }, origin: BASE });
  ok("duplicate username rejected (409)", dup.status === 409, String(dup.status));

  console.log("\nisolation: tasks");
  const aTaskId = "iso-a-" + tag;
  const created = await call("POST", "/todos", { cookie: sa.cookie, origin: BASE, body: { id: aTaskId, text: "سر A", dueDate: "2026-12-24" } });
  ok("A creates a task", created.status === 201, JSON.stringify(created.data));

  const bList = await call("GET", "/todos", { cookie: sb.cookie });
  ok("B's list is empty", Array.isArray(bList.data) && bList.data.length === 0, JSON.stringify(bList.data).slice(0, 120));

  const bGet = await call("GET", "/todos/" + aTaskId, { cookie: sb.cookie });
  ok("B cannot read A's task (404)", bGet.status === 404, String(bGet.status));

  const bPatch = await call("PATCH", "/todos/" + aTaskId, { cookie: sb.cookie, origin: BASE, body: { text: "اتعدلت" } });
  ok("B cannot patch A's task (404)", bPatch.status === 404, String(bPatch.status));

  const bDel = await call("DELETE", "/todos/" + aTaskId, { cookie: sb.cookie, origin: BASE });
  ok("B cannot delete A's task (404)", bDel.status === 404, String(bDel.status));

  const bUpsert = await call("POST", "/todos", { cookie: sb.cookie, origin: BASE, body: { id: aTaskId, text: "خطف", updatedAt: Date.now() + 60000 } });
  ok("B cannot upsert over A's id (409)", bUpsert.status === 409, String(bUpsert.status));

  const aAfter = await call("GET", "/todos/" + aTaskId, { cookie: sa.cookie });
  ok("A's task text untouched", aAfter.data && aAfter.data.text === "سر A", aAfter.data && aAfter.data.text);

  console.log("\nisolation: idempotency key");
  const key = "ext-" + tag;
  const aExt = await call("POST", "/todos", { cookie: sa.cookie, origin: BASE, body: { text: "بمفتاح", externalId: key } });
  const bExt = await call("POST", "/todos", { cookie: sb.cookie, origin: BASE, body: { text: "بمفتاح B", externalId: key } });
  ok("A externalId create 201", aExt.status === 201, String(aExt.status));
  ok("B with same externalId gets its own row", bExt.status === 201 && bExt.data.id !== aExt.data.id, JSON.stringify(bExt.data).slice(0, 120));
  ok("B's row text is B's", bExt.data && bExt.data.text === "بمفتاح B");

  console.log("\nisolation: categories, subtasks, attachments, stats, activity");
  const bCats = await call("GET", "/categories", { cookie: sb.cookie });
  ok("B has its own seeded categories", Array.isArray(bCats.data) && bCats.data.length === 4, JSON.stringify(bCats.data && bCats.data.length));
  const bCatPatch = await call("PATCH", "/categories/work", { cookie: sb.cookie, origin: BASE, body: { name: "B work" } });
  ok("B can rename its own 'work'", bCatPatch.status === 200, String(bCatPatch.status));
  const aCats = await call("GET", "/categories", { cookie: sa.cookie });
  const aWork = (aCats.data || []).find((c) => c.id === "work");
  ok("A's 'work' untouched by B", aWork && aWork.name === "Work", aWork && aWork.name);

  const bSub = await call("POST", "/todos/" + aTaskId + "/subtasks", { cookie: sb.cookie, origin: BASE, body: { text: "خطوة" } });
  ok("B cannot add a subtask to A's task (404)", bSub.status === 404, String(bSub.status));

  const aSub = await call("POST", "/todos/" + aTaskId + "/subtasks", { cookie: sa.cookie, origin: BASE, body: { text: "خطوة A" } });
  ok("A adds a subtask", aSub.status === 201, String(aSub.status));
  const bSubPatch = await call("PATCH", "/subtasks/" + (aSub.data && aSub.data.id), { cookie: sb.cookie, origin: BASE, body: { done: true } });
  ok("B cannot patch A's subtask (404)", bSubPatch.status === 404, String(bSubPatch.status));

  const aAtt = await call("POST", "/todos/" + aTaskId + "/attachments", { cookie: sa.cookie, origin: BASE, body: { filename: "x.txt", mime: "text/html", data: "PGI+aGk8L2I+" } });
  ok("A adds an attachment", aAtt.status === 201, String(aAtt.status));
  const bAtt = await call("GET", "/attachments/" + (aAtt.data && aAtt.data.id), { cookie: sb.cookie });
  ok("B cannot read A's attachment (404)", bAtt.status === 404, String(bAtt.status));
  const aAttGet = await fetch(BASE + "/attachments/" + (aAtt.data && aAtt.data.id), { headers: { Cookie: sa.cookie } });
  const cd = aAttGet.headers.get("content-disposition") || "";
  ok("attachment is a download, not inline", cd.startsWith("attachment"), cd);
  ok("uploaded text/html is served as octet-stream", (aAttGet.headers.get("content-type") || "").includes("octet-stream"), aAttGet.headers.get("content-type"));
  ok("attachment has nosniff", (aAttGet.headers.get("x-content-type-options") || "") === "nosniff");

  const bStats = await call("GET", "/stats", { cookie: sb.cookie });
  ok("B's stats count only B", bStats.data && bStats.data.total === 1, JSON.stringify(bStats.data && bStats.data.total));
  const bAct = await call("GET", "/activity", { cookie: sb.cookie });
  const bActHasA = JSON.stringify(bAct.data || []).includes("سر A");
  ok("B's activity has nothing from A", !bActHasA);

  console.log("\ntokens");
  const aTok = await call("POST", "/tokens", { cookie: sa.cookie, origin: BASE, body: { name: "test", scopes: ["read", "write"] } });
  ok("A mints a token", aTok.status === 201 && !!aTok.data.token, String(aTok.status));
  const tokList = await call("GET", "/todos", { token: aTok.data.token });
  ok("A's token reads A's tasks", Array.isArray(tokList.data) && tokList.data.length >= 1);
  const tokGetB = await call("GET", "/todos/" + (bExt.data && bExt.data.id), { token: aTok.data.token });
  ok("A's token cannot read B's task (404)", tokGetB.status === 404, String(tokGetB.status));
  const bTok = await call("POST", "/tokens", { cookie: sb.cookie, origin: BASE, body: { name: "b", scopes: ["read"] } });
  const bTokWrite = await call("POST", "/todos", { token: bTok.data.token, body: { text: "بالقراءة بس" } });
  ok("read-only token cannot write (403)", bTokWrite.status === 403, String(bTokWrite.status));
  const bTokMint = await call("POST", "/tokens", { token: bTok.data.token, body: { name: "x" } });
  ok("a token cannot mint tokens (403)", bTokMint.status === 403, String(bTokMint.status));

  console.log("\nCSRF + auth edges");
  const noOrigin = await call("POST", "/todos", { cookie: sa.cookie, body: { text: "من غير Origin" } });
  ok("cookie write without Origin is refused (403)", noOrigin.status === 403, String(noOrigin.status));
  const badOrigin = await call("POST", "/todos", { cookie: sa.cookie, origin: "https://evil.example", body: { text: "x" } });
  ok("cookie write from another origin is refused (403)", badOrigin.status === 403, String(badOrigin.status));
  const noAuth = await call("GET", "/todos");
  ok("no auth is 401", noAuth.status === 401, String(noAuth.status));

  console.log("\nlogin throttle");
  let throttled = 0, codes = [];
  for (let i = 0; i < 12; i++) {
    const r = await call("POST", "/auth/login", { body: { username: A.username, password: "wrong-" + i }, origin: BASE });
    codes.push(r.status);
    if (r.status === 429) { throttled = i + 1; break; }
  }
  ok("repeated wrong passwords get throttled (429)", throttled > 0, codes.join(","));
  const stillBlocked = await call("POST", "/auth/login", { body: { username: A.username, password: A.password }, origin: BASE });
  ok("throttle also blocks the right password for a while", stillBlocked.status === 429, String(stillBlocked.status));

  console.log("\npassword change revokes tokens");
  const sa2 = await call("POST", "/auth/login", { body: { username: B.username, password: B.password }, origin: BASE });
  ok("B can log in again (throttle was per account A)", sa2.status === 200, String(sa2.status));
  const chg = await call("POST", "/auth/password", { cookie: sa2.cookie, origin: BASE, body: { current: B.password, new: B.password + "-2" } });
  ok("B changes password", chg.status === 200, JSON.stringify(chg.data));
  const oldTok = await call("GET", "/todos", { token: bTok.data.token });
  ok("B's old token is dead after the change (401)", oldTok.status === 401, String(oldTok.status));
  const oldLogin = await call("POST", "/auth/login", { body: { username: B.username, password: B.password }, origin: BASE });
  ok("old password no longer works (401)", oldLogin.status === 401, String(oldLogin.status));

  if (LEGACY) {
    console.log("\nlegacy sync password");
    const lg = await call("GET", "/todos", { token: LEGACY });
    ok("legacy password opens the owner account", lg.status === 200 && Array.isArray(lg.data) && lg.data.length > 0, String(lg.status));
    const lgA = await call("GET", "/todos/" + aTaskId, { token: LEGACY });
    ok("legacy password does not open A's data (404)", lgA.status === 404, String(lgA.status));
  }

  console.log("\n" + (fail ? "FAILED " + fail + " / " + (pass + fail) : "ALL " + pass + " CHECKS PASSED"));
  console.log("cleanup: users " + A.username + ", " + B.username);
  process.exit(fail ? 1 : 0);
})();
