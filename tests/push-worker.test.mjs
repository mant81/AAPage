import { test } from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import vm from "node:vm";
const code = await readFile(
  new URL("../src/main/resources/static/service-worker.js", import.meta.url),
  "utf8",
);
test("push notification ignores private/untrusted payload and clicks only the own app", async () => {
  const listeners = {},
    shown = [],
    opened = [];
  const self = {
    location: { origin: "https://dimpage.example.test" },
    addEventListener: (name, handler) => (listeners[name] = handler),
    registration: { showNotification: async (...args) => shown.push(args) },
    clients: {
      matchAll: async () => [],
      openWindow: async (path) => opened.push(path),
    },
  };
  vm.runInNewContext(code, { self, URL });
  let pending;
  listeners.push({
    data: {
      json: () => ({
        title: "private secret",
        url: "https://attacker.invalid",
      }),
    },
    waitUntil: (p) => (pending = p),
  });
  await pending;
  assert.equal(shown[0][0], "DIMPage 알림");
  assert.equal(JSON.stringify(shown).includes("private secret"), false);
  listeners.notificationclick({
    notification: {
      data: { url: "https://attacker.invalid" },
      close: () => {},
    },
    waitUntil: (p) => (pending = p),
  });
  await pending;
  assert.deepEqual(opened, ["/"]);
});
