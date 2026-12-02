"use strict";
const CACHE = "dimpage-public-v5";
const PUBLIC = [
  "/offline.html",
  "/app.css",
  "/reference.css",
  "/icons/dimpage.svg",
  "/manifest.webmanifest",
];
self.addEventListener("install", (event) => {
  event.waitUntil(caches.open(CACHE).then((cache) => cache.addAll(PUBLIC)));
});
self.addEventListener("activate", (event) => {
  event.waitUntil(
    (async () => {
      for (const key of await caches.keys())
        if (key.startsWith("dimpage-public-") && key !== CACHE)
          await caches.delete(key);
      await self.clients.claim();
    })(),
  );
});
self.addEventListener("fetch", (event) => {
  const url = new URL(event.request.url);
  if (url.origin !== self.location.origin || event.request.method !== "GET")
    return;
  // Never persist API responses, personalized HTML, files, tokens, or page bodies.
  if (event.request.mode === "navigate") {
    event.respondWith(
      fetch(event.request).catch(() => caches.match("/offline.html")),
    );
    return;
  }
  if (PUBLIC.includes(url.pathname) && !url.search)
    event.respondWith(
      caches
        .match(url.pathname)
        .then((cached) => cached || fetch(event.request)),
    );
});

self.addEventListener("push", (event) => {
  event.waitUntil(
    self.registration.showNotification("DIMPage 알림", {
      body: "앱에서 새 알림을 확인하세요.",
      icon: "/icons/dimpage.svg",
      tag: "dimpage-reminder",
      data: { url: "/" },
    }),
  );
});
self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  event.waitUntil(
    (async () => {
      const windows = await self.clients.matchAll({
        type: "window",
        includeUncontrolled: true,
      });
      for (const client of windows)
        if (new URL(client.url).origin === self.location.origin)
          return client.focus();
      return self.clients.openWindow("/");
    })(),
  );
});
