// البصمة: اختبار محلي على الـWorker نفسه بقاعدة بيانات في الذاكرة.
//   node --experimental-sqlite test/passkey.local.mjs
// بيغطي: تسجيل بصمة بجلسة، دخول بتوقيع حقيقي، ورفض التوقيع الغلط والتحدي المتكرر.
import { DatabaseSync } from "node:sqlite";
import { readFileSync, readdirSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";
import worker from "../src/index.js";

const here = dirname(fileURLToPath(import.meta.url));
const db = new DatabaseSync(":memory:");
for (const f of readdirSync(join(here, "../migrations")).sort()) {
  db.exec(readFileSync(join(here, "../migrations", f), "utf8"));
}

function d1(handle) {
  const stmt = (sql, params = []) => ({
    bind(...args) { return stmt(sql, args); },
    async first() { return handle.prepare(sql).get(...params) ?? null; },
    async all() { return { results: handle.prepare(sql).all(...params) }; },
    async run() { handle.prepare(sql).run(...params); return { success: true }; },
  });
  return { prepare: (sql) => stmt(sql) };
}

const env = { DB: d1(db), PASS_PEPPER: "test-pepper", API_TOKEN: "legacy-sync-password" };
const ctx = { waitUntil() {}, passThroughOnException() {} };
const BASE = "https://glasstodo.example";
const call = (path, init = {}) => worker.fetch(new Request(BASE + path, init), env, ctx);
const post = (path, body, cookie) =>
  call(path, {
    method: "POST",
    headers: { "content-type": "application/json", origin: BASE, ...(cookie ? { cookie } : {}) },
    body: JSON.stringify(body || {}),
  });

let pass = 0, fail = 0;
const ok = (name, cond, extra = "") => {
  if (cond) { pass++; console.log("  ok   " + name); }
  else { fail++; console.log("  FAIL " + name + (extra ? " — " + extra : "")); }
};

const enc = new TextEncoder();
const b64u = (b) => Buffer.from(new Uint8Array(b)).toString("base64").replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const sha = async (b) => new Uint8Array(await crypto.subtle.digest("SHA-256", b));
const cat = (...parts) => {
  const out = new Uint8Array(parts.reduce((n, p) => n + p.length, 0));
  let at = 0;
  for (const p of parts) { out.set(p, at); at += p.length; }
  return out;
};
const authData = async (flags, credId = new Uint8Array(0)) => {
  const head = new Uint8Array(37);
  head.set(await sha(enc.encode(new URL(BASE).hostname)), 0);
  head[32] = flags;
  if (!(flags & 0x40)) return head;
  const len = new Uint8Array(2);
  new DataView(len.buffer).setUint16(0, credId.length);
  return cat(head, new Uint8Array(16), len, new Uint8Array(credId));
};
const rawToDer = (raw) => {
  const int = (b) => {
    let i = 0;
    while (i < b.length - 1 && b[i] === 0) i++;
    let body = b.slice(i);
    if (body[0] & 0x80) body = cat(new Uint8Array([0]), body);
    return cat(new Uint8Array([0x02, body.length]), body);
  };
  const body = cat(int(raw.slice(0, 32)), int(raw.slice(32)));
  return cat(new Uint8Array([0x30, body.length]), body);
};

const tag = Math.random().toString(36).slice(2, 8);
const user = { username: "passkey-" + tag, password: "pw-" + tag + "-long" };

const signup = await post("/auth/signup", user);
ok("حساب جديد بيتعمل", signup.status === 201, "status " + signup.status);
const cookie = /gt_session=([^;]+)/.exec(signup.headers.get("set-cookie") || "");
const session = cookie ? "gt_session=" + cookie[1] : "";
ok("جلسة الويب بتتفتح", !!session);

ok("تسجيل بصمة من غير جلسة مرفوض", (await post("/auth/passkey/register/options", {})).status === 401);
ok("قايمة البصمات من غير جلسة مرفوضة", (await call("/auth/passkey")).status === 401);

const opts = await post("/auth/passkey/register/options", {}, session);
const options = await opts.json();
ok("خيارات التسجيل بتيجي", opts.status === 200 && typeof options.publicKey?.challenge === "string");
ok("الـrp هو الموقع نفسه", options.publicKey?.rp?.id === new URL(BASE).hostname);

const kp = await crypto.subtle.generateKey({ name: "ECDSA", namedCurve: "P-256" }, true, ["sign", "verify"]);
const spki = await crypto.subtle.exportKey("spki", kp.publicKey);
const credId = new Uint8Array(16).map((_, i) => i + 33);

const regClient = JSON.stringify({ type: "webauthn.create", challenge: options.publicKey.challenge, origin: BASE });
const reg = await post("/auth/passkey/register/verify", {
  challengeId: options.challengeId,
  credentialId: b64u(credId),
  clientDataJSON: b64u(enc.encode(regClient)),
  authenticatorData: b64u(await authData(0x45, credId)),
  publicKey: b64u(spki),
  alg: -7,
  label: "جهاز الاختبار",
}, session);
ok("البصمة بتتسجل", reg.status === 201, "status " + reg.status);

const listed = await (await call("/auth/passkey", { headers: { cookie: session } })).json();
ok("البصمة بتظهر في الحساب", (listed.passkeys || []).length === 1);

const loginOpts = await (await post("/auth/passkey/login/options", {})).json();
ok("خيارات الدخول بتيجي من غير جلسة", typeof loginOpts.publicKey?.challenge === "string");

async function assertion(challenge, { origin = BASE, mutate = false } = {}) {
  const client = JSON.stringify({ type: "webauthn.get", challenge, origin });
  const auth = await authData(0x05);
  let raw = new Uint8Array(await crypto.subtle.sign({ name: "ECDSA", hash: "SHA-256" }, kp.privateKey, cat(auth, await sha(enc.encode(client)))));
  if (mutate) raw = raw.map((b, i) => (i === 0 ? b ^ 0xff : b));
  return {
    clientDataJSON: b64u(enc.encode(client)),
    authenticatorData: b64u(auth),
    signature: b64u(rawToDer(raw)),
  };
}

const good = await post("/auth/passkey/login/verify", {
  challengeId: loginOpts.challengeId,
  credentialId: b64u(credId),
  ...(await assertion(loginOpts.publicKey.challenge)),
});
ok("دخول بتوقيع حقيقي", good.status === 200, "status " + good.status);
ok("ودا بيرجّع جلسة", /gt_session=/.test(good.headers.get("set-cookie") || ""));

const replay = await post("/auth/passkey/login/verify", {
  challengeId: loginOpts.challengeId,
  credentialId: b64u(credId),
  ...(await assertion(loginOpts.publicKey.challenge)),
});
ok("نفس التحدي مش بيتقبل مرتين", replay.status === 400, "status " + replay.status);

const opts2 = await (await post("/auth/passkey/login/options", {})).json();
const bad = await post("/auth/passkey/login/verify", {
  challengeId: opts2.challengeId,
  credentialId: b64u(credId),
  ...(await assertion(opts2.publicKey.challenge, { mutate: true })),
});
ok("توقيع غلط مرفوض", bad.status === 401, "status " + bad.status);

const opts3 = await (await post("/auth/passkey/login/options", {})).json();
const wrongSite = await post("/auth/passkey/login/verify", {
  challengeId: opts3.challengeId,
  credentialId: b64u(credId),
  ...(await assertion(opts3.publicKey.challenge, { origin: "https://evil.example" })),
});
ok("توقيع من موقع تاني مرفوض", wrongSite.status === 401, "status " + wrongSite.status);

const opts4 = await (await post("/auth/passkey/login/options", {})).json();
const unknown = await post("/auth/passkey/login/verify", {
  challengeId: opts4.challengeId,
  credentialId: b64u(new Uint8Array(16).map((_, i) => i + 99)),
  ...(await assertion(opts4.publicKey.challenge)),
});
ok("بصمة مش مسجلة مرفوضة", unknown.status === 401, "status " + unknown.status);

const removed = await post("/auth/passkey/remove", {}, session);
ok("مسح البصمات بالجلسة", removed.status === 200);
const after = await (await call("/auth/passkey", { headers: { cookie: session } })).json();
ok("ومفيش بصمة بعد المسح", (after.passkeys || []).length === 0);

console.log(fail ? `${fail} failed, ${pass} passed` : `all ${pass} checks passed`);
process.exit(fail ? 1 : 0);
