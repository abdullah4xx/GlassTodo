/* GlassTodo service worker: بيستقبل إشعار الويب بوش ويعرض تذكيرات المهام. */
self.addEventListener("install", () => self.skipWaiting());
self.addEventListener("activate", (event) => event.waitUntil(self.clients.claim()));

self.addEventListener("push", (event) => {
  event.waitUntil((async () => {
    let items = [];
    try {
      const r = await fetch("/reminders/recent", { credentials: "same-origin" });
      if (r.ok) items = await r.json();
    } catch (_) {}
    if (!Array.isArray(items) || !items.length) {
      await self.registration.showNotification("GlassTodo", {
        body: "فيه مهمة معادها جه",
        tag: "gt-generic",
        icon: "/icon.svg",
      });
      return;
    }
    for (const it of items) {
      await self.registration.showNotification("GlassTodo", {
        body: it.text + (it.time ? " · " + it.time : ""),
        tag: it.key || it.id,
        data: { id: it.id },
        icon: "/icon.svg",
        badge: "/icon.svg",
      });
    }
  })());
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  event.waitUntil((async () => {
    const list = await self.clients.matchAll({ type: "window", includeUncontrolled: true });
    for (const c of list) {
      if (c.url.startsWith(self.location.origin)) return c.focus();
    }
    return self.clients.openWindow("/");
  })());
});
