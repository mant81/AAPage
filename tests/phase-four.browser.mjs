import assert from "node:assert/strict";
import { fixture, submit } from "./browser-fixture.mjs";
const f = await fixture("phase-four");
const failures = [];
try {
  const context = await f.browser.newContext();
  const p = await context.newPage();
  p.on("pageerror", (e) => failures.push(e.message));
  await f.account(p, "phase-four@example.test");
  await p.evaluate(async () => {
    await navigator.serviceWorker.ready;
  });
  await p.reload();
  await p.waitForFunction(() => !!navigator.serviceWorker.controller);
  const manifest = await (
    await context.request.get(f.base + "/manifest.webmanifest")
  ).json();
  assert.equal(manifest.name, "DIMPage");
  assert.equal(manifest.display, "standalone");
  await p.locator(".nav-item[data-view=settings]").click();
  assert.equal(
    (await (await context.request.get(f.base + "/api/push/config")).json())
      .configured,
    false,
  );
  await p.evaluate(() => {
    window.pushPermissionCalls = 0;
    Notification.requestPermission = async () => {
      window.pushPermissionCalls++;
      return "denied";
    };
  });
  await p.locator("[data-action=connect-push]").click();
  await p.locator("#toast").filter({ hasText: "설정 후 연결" }).waitFor();
  assert.equal(await p.evaluate(() => window.pushPermissionCalls), 0);
  await p.locator("[data-action=templates]").click();
  await p.locator("[data-template-use=builtin-meeting]").click();
  await submit(p);
  await p.locator("#page-title").waitFor();
  assert.equal(await p.locator("#page-title").inputValue(), "회의록");
  const originalId = new URL(p.url()).searchParams.get("page");
  await p.locator("[data-action=page-options]").click();
  await p.locator("[data-action=save-template]").click();
  await p.locator("#modal [name=name]").fill("검증용 나의 회의록");
  await p.locator("#modal [name=description]").fill("개인 사본");
  await submit(p);
  await p.getByText("검증용 나의 회의록", { exact: true }).waitFor();
  const templates = await (
    await context.request.get(f.base + "/api/templates")
  ).json();
  const own = templates.find((t) => !t.builtin);
  assert.equal(own.name, "검증용 나의 회의록");
  await p.locator('[data-template-use="' + own.id + '"]').click();
  await submit(p);
  await p.locator("#page-title").waitFor();
  await p.waitForURL(
    (url) =>
      !!url.searchParams.get("page") &&
      url.searchParams.get("page") !== originalId,
  );
  const copyId = new URL(p.url()).searchParams.get("page");
  assert.notEqual(copyId, originalId);
  const original = await (
      await context.request.get(f.base + "/api/pages/" + originalId)
    ).json(),
    copy = await (
      await context.request.get(f.base + "/api/pages/" + copyId)
    ).json();
  const itemId = (content) => {
    const queue = [content];
    while (queue.length) {
      const node = queue.shift();
      if (node.type === "taskItem") return node.attrs.itemId;
      queue.push(...(node.content || []));
    }
  };
  assert.ok(itemId(original.content));
  assert.ok(itemId(copy.content));
  assert.notEqual(itemId(original.content), itemId(copy.content));
  await p.locator(".nav-item[data-view=settings]").click();
  await p.locator("[data-action=templates]").click();
  await p.locator('[data-template-delete="' + own.id + '"]').click();
  await submit(p);
  await p.getByText("페이지 템플릿", { exact: true }).waitFor();
  assert.equal(
    await p.locator('[data-template-use="' + own.id + '"]').count(),
    0,
  );
  assert.equal(
    (await context.request.get(f.base + "/api/pages/" + copyId)).status(),
    200,
  );
  await p.locator("#modal [data-action=close-modal]").click();
  const cacheRequests = await p.evaluate(async () => {
    const paths = [];
    for (const name of await caches.keys())
      for (const req of await (await caches.open(name)).keys())
        paths.push(new URL(req.url).pathname);
    return paths;
  });
  assert.ok(cacheRequests.includes("/offline.html"));
  assert.equal(
    cacheRequests.some((path) => path === "/" || path.startsWith("/api/")),
    false,
  );
  await context.setOffline(true);
  await p.goto(f.base + "/");
  await p
    .getByRole("heading", { name: "인터넷 연결을 확인해 주세요" })
    .waitFor();
  assert.equal(
    (await p.textContent("body")).includes("검증용 나의 회의록"),
    false,
  );
  await context.setOffline(false);
  await p.goto(f.base + "/");
  await p.locator(".nav-item[data-view=settings]").click();
  const second = await f.browser.newContext({
    storageState: await context.storageState(),
  });
  assert.equal((await second.request.get(f.base + "/api/me")).status(), 200);
  await p.locator("[data-action=delete-account]").click();
  await p.locator("#modal [name=password]").fill("wrong-password");
  await p.locator("#modal [name=confirmation]").fill("탈퇴");
  await submit(p);
  await p.getByText("현재 비밀번호를 확인하세요.", { exact: true }).waitFor();
  assert.equal((await second.request.get(f.base + "/api/me")).status(), 200);
  await p.locator("#modal [name=password]").fill(f.password);
  await submit(p);
  await p.getByText("탈퇴 접수 완료", { exact: true }).waitFor();
  assert.equal((await second.request.get(f.base + "/api/me")).status(), 401);
  assert.equal(
    (await context.request.get(f.base + "/api/templates")).status(),
    401,
  );
  assert.equal(await p.locator(".nav-item[data-view=admin]").count(), 0);
  assert.deepEqual(failures, []);
  console.log(
    "PASS Phase 4 browser: PWA registration/manifest, static-only cache, offline privacy, builtin/personal template creation and deletion, independent checklist IDs, retention notice/password failure/deletion and other-session revocation",
  );
} finally {
  await f.close();
}
