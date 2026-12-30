#!/usr/bin/env python3
"""سيرفر مزامنة وهمي للقطات الـ CI.

التطبيق حقيقي والمهام حقيقية؛ الوحيد اللي مش حقيقي هو السيرفر: بيرد على نفس
الإندبوينتس اللي التطبيق بينده عليها بردود سليمة، فمفيش شريط خطأ في اللقطة
ومفيش حساب حقيقي أو توكن حقيقي في الـ CI.

بيشتغل على 0.0.0.0:$PORT، والإنيميوليتور بيوصله على http://10.0.2.2:$PORT
"""
import json
import os
import sys
import time
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

PORT = int(os.environ.get("STUB_PORT", "8765"))
TASKS = {}
# الباسورد اللي الستب بيقبله في /auth/login؛ التطبيق بيحوله لتوكن ويحفظه
DEMO_PASSWORD = "demo-password"
# مفاتيح تعطيل عشان اللقطات اللي بتورّي رسالة خطأ: بيتفعّلوا من السكربت بس
FAIL = {"avatar": False, "todos": False}
LOCK = threading.Lock()


class H(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):  # سجل مختصر يبان في لوج الـ CI
        sys.stderr.write("[stub] %s %s\n" % (self.command, self.path))
        sys.stderr.flush()

    def _send(self, code, body=b"", ctype="application/json; charset=utf-8", extra=None):
        if isinstance(body, str):
            body = body.encode("utf-8")
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(body)))
        for k, v in (extra or {}).items():
            self.send_header(k, v)
        self.end_headers()
        if body:
            self.wfile.write(body)

    def _json(self, code, obj):
        self._send(code, json.dumps(obj, ensure_ascii=False))

    def _body(self):
        n = int(self.headers.get("Content-Length") or 0)
        return self.rfile.read(n) if n else b""

    def do_GET(self):
        p = self.path.split("?")[0].rstrip("/") or "/"
        if p == "/admin/invites":
            # بيانات وهمية للقطات بس: كود متستخدمش وكود اتستخدم
            now = int(time.time() * 1000)
            return self._json(200, {"invites": [
                {"id": "inv_demo_1", "hint": "TD-7K3Q-****", "note": "", "maxUses": 1, "uses": 0,
                 "usedBy": None, "usedAt": None, "createdAt": now - 3600000,
                 "expiresAt": now + 30 * 86400000, "revokedAt": None},
                {"id": "inv_demo_2", "hint": "TD-9WXD-****", "note": "", "maxUses": 1, "uses": 1,
                 "usedBy": "u_demo", "usedAt": now - 7200000, "createdAt": now - 86400000,
                 "expiresAt": now + 20 * 86400000, "revokedAt": None},
            ], "count": 2})
        if p == "/health":
            return self._json(200, {"ok": True})
        if p == "/todos" and FAIL["todos"]:
            # المفتاح ده بيخلّي المزامنة تفشل بجد، عشان رسالة الخطأ تبان في التطبيق
            sys.stderr.write("[stub] GET /todos -> 500 (fail switch)\n")
            sys.stderr.flush()
            return self._json(500, {"error": "server_down"})
        if p == "/todos":
            # بنسجّل شكل الهيدر بس (أول 3 حروف وطوله)، عشان اللوج يثبت إن اللي راح
            # للسيرفر توكن حقيقي مش باسورد، من غير ما يتكتب التوكن نفسه
            auth = self.headers.get("Authorization") or ""
            sys.stderr.write("[stub] GET /todos auth=%s len=%d\n" % (auth[:10], len(auth)))
            sys.stderr.flush()
            with LOCK:
                return self._json(200, list(TASKS.values()))
        if p == "/categories":
            # التصنيف بييجي من الـ seed بلغة الواجهة، والسيرفر مابيرجّعش تصنيفات
            # عشان ما يكتبش اسم عربي فوق واجهة إنجليزية
            return self._json(200, [])
        if p == "/auth/me":
            return self._json(200, {"user": {"username": "demo.noor", "displayName": "Noor"}})
        if p == "/profile/avatar":
            return self._send(404, b"", extra={})
        return self._json(200, {})

    def do_POST(self):
        p = self.path.split("?")[0].rstrip("/") or "/"
        raw = self._body()
        if p == "/todos":
            try:
                t = json.loads(raw.decode("utf-8"))
            except Exception:
                return self._json(400, {"error": "bad_json"})
            with LOCK:
                cur = TASKS.get(t.get("id"), {})
                cur.update(t)
                TASKS[t["id"]] = cur
                return self._json(200, cur)
        if p == "/todos/bulk":
            try:
                items = json.loads(raw.decode("utf-8"))
            except Exception:
                return self._json(400, {"error": "bad_json"})
            if isinstance(items, dict):
                items = items.get("items", [])
            with LOCK:
                for t in items:
                    cur = TASKS.get(t.get("id"), {})
                    cur.update(t)
                    TASKS[t["id"]] = cur
            return self._json(200, {"ok": True})
        if p == "/admin/invites":
            now = int(time.time() * 1000)
            return self._json(201, {"invites": [
                {"id": "inv_demo_3", "code": "TD-HPC3-0N4E", "note": "", "expiresAt": now + 30 * 86400000}
            ]})
        if p == "/admin/fail":
            try:
                b = json.loads(raw.decode("utf-8")) if raw else {}
            except Exception:
                b = {}
            for k in ("avatar", "todos"):
                if k in b:
                    FAIL[k] = bool(b[k])
            sys.stderr.write("[stub] fail switches: %s\n" % FAIL)
            sys.stderr.flush()
            return self._json(200, FAIL)
        if p == "/auth/login":
            try:
                b = json.loads(raw.decode("utf-8")) if raw else {}
            except Exception:
                b = {}
            user = str((b or {}).get("username") or "")
            pw = str((b or {}).get("password") or "")
            sys.stderr.write("[stub] POST /auth/login user=%s password_len=%d\n" % (user, len(pw)))
            sys.stderr.flush()
            # باسورد الـ demo معروف للستب بس؛ أي باسورد تاني بيترفض زي السيرفر الحقيقي
            if user and pw in (DEMO_PASSWORD, "demo"):
                return self._json(200, {"user": {"username": user}, "token": "gt_" + "c" * 48})
            return self._json(401, {"error": "invalid_credentials"})
        return self._json(200, {})

    def do_PUT(self):
        p = self.path.split("?")[0].rstrip("/") or "/"
        self._body()
        if p == "/profile/avatar" and FAIL["avatar"]:
            return self._json(500, {"error": "avatar_rejected"})
        return self._json(200, {"ok": True})

    def do_DELETE(self):
        p = self.path.split("?")[0].rstrip("/") or "/"
        if p.startswith("/admin/invites/"):
            return self._json(200, {"ok": True})
        if p == "/profile/avatar":
            return self._send(204, b"")
        return self._json(200, {"ok": True})


if __name__ == "__main__":
    srv = ThreadingHTTPServer(("0.0.0.0", PORT), H)
    sys.stderr.write("[stub] listening on %d\n" % PORT)
    sys.stderr.flush()
    srv.serve_forever()
