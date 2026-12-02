import AxeBuilder from "@axe-core/playwright";
import { chromium } from "playwright";
import assert from "node:assert/strict";
import * as fs from "node:fs/promises";
import { existsSync } from "node:fs";
import path from "node:path";
import os from "node:os";
import { fileURLToPath } from "node:url";
import { spawn } from "node:child_process";

const root = fileURLToPath(new URL("../", import.meta.url));
const temporary = await fs.mkdtemp(path.join(os.tmpdir(), "dimpage-quality-"));
const java = process.env.JAVA_HOME
  ? path.join(process.env.JAVA_HOME, "bin", "java")
  : "java";
const child = spawn(
  java,
  [
    "-jar",
    path.join(root, "build/libs/DIMPage-0.1.0.jar"),
    "--server.port=0",
    "--spring.profiles.active=dev",
    "--server.servlet.session.cookie.secure=false",
    "--dimpage.mail.mode=file",
    "--dimpage.base-url=https://dimpage.fixture.invalid",
    "--dimpage.mail.directory=" + path.join(temporary, "outbox"),
    "--spring.datasource.url=jdbc:h2:file:" +
      path.join(temporary, "db") +
      ";MODE=MariaDB;DB_CLOSE_ON_EXIT=FALSE",
  ],
  { cwd: root, stdio: ["ignore", "pipe", "pipe"] },
);
const logs = [];
let browser;
let base;
const failures = [];
const email = "browser-" + Date.now() + "@example.test";
const loginPassword = "Browser-auth-password-2026";
const masterPassword = "Vault-master-password-2026";
const recoveredMaster = "Recovered-master-password-2026";
function safe(message) {
  return String(message).replace(
    /([?&](?:verify|reset)=)[A-Za-z0-9_-]+/g,
    "$1[redacted]",
  );
}
async function emailLink(purpose) {
  const directory = path.join(temporary, "outbox");
  for (const name of await fs.readdir(directory)) {
    const message = await fs.readFile(path.join(directory, name), "utf8");
    if (!message.startsWith("To: " + email + "\n")) continue;
    const match = message.match(
      new RegExp(
        "https://dimpage.fixture.invalid/\\?" + purpose + "=([A-Za-z0-9_-]+)",
      ),
    );
    if (match) return base + "/?" + purpose + "=" + match[1];
  }
  throw new Error("Expected owned development email not found");
}
async function submit(page) {
  await page.locator("#modal button[type=submit]").click();
}
async function login(page, password) {
  await page.goto(base + "/login");
  await page.locator("#modal [name=email]").fill(email);
  await page.locator("#modal [name=password]").fill(password);
  await submit(page);
  await page.waitForFunction(() => !document.querySelector("#modal").open);
}
async function openVault(page) {
  await page.locator(".nav-item[data-view=settings]").click();
  await page.locator("button[data-view=vault]").click();
}
async function saved(page) {
  try {
    await page.waitForFunction(
      () =>
        document.querySelector("#saved")?.textContent ===
        "모든 변경사항 저장됨",
    );
  } catch (error) {
    throw new Error(
      error.message +
        "; " +
        JSON.stringify(
          await page.evaluate(() => ({
            status: document.querySelector("#saved")?.textContent,
            toast: document.querySelector("#toast")?.textContent,
            blocks:
              typeof editor !== "undefined" && editor ? editor.getJSON() : null,
          })),
        ),
      { cause: error },
    );
  }
}
try {
  base = await new Promise((resolve, reject) => {
    const timeout = setTimeout(
      () => reject(new Error("Isolated application startup timed out")),
      30000,
    );
    const inspect = (chunk) => {
      const text = chunk.toString();
      logs.push(
        ...text
          .split("\n")
          .filter((line) => !line.includes("JAVA_TOOL_OPTIONS")),
      );
      const match = text.match(/Tomcat started on port ([0-9]+)/);
      if (match) {
        clearTimeout(timeout);
        resolve("http://127.0.0.1:" + match[1]);
      }
    };
    child.stdout.on("data", inspect);
    child.stderr.on("data", inspect);
    child.once("exit", (code) => {
      clearTimeout(timeout);
      reject(
        new Error("Application exited before browser checks, code " + code),
      );
    });
  });
  const executable =
    process.env.DIMPAGE_BROWSER_EXECUTABLE ||
    ["/usr/bin/chromium", "/usr/bin/google-chrome"].find(existsSync);
  browser = await chromium.launch({
    headless: true,
    executablePath: executable,
    args: ["--no-sandbox"],
  });
  const first = await browser.newContext({
    viewport: { width: 1365, height: 1000 },
  });
  const page = await first.newPage();
  page.setDefaultTimeout(20000);
  page.on("pageerror", (error) => failures.push(safe(error.message)));

  await page.goto(base + "/register");
  await page.locator("#modal [name=termsAccepted]").check();
  await page.locator("#modal [name=privacyAccepted]").check();
  await page.locator("#modal [name=name]").fill("Phase 0 검증");
  await page.locator("#modal [name=email]").fill(email);
  await page.locator("#modal [name=password]").fill(loginPassword);
  await page.locator("#modal [name=confirmation]").fill("different-password");
  await submit(page);
  await page
    .getByText("비밀번호가 일치하지 않습니다.", { exact: true })
    .waitFor();
  await page.locator("#modal [name=confirmation]").fill(loginPassword);
  await submit(page);
  await page.getByText("이메일을 확인해 주세요", { exact: true }).waitFor();
  await page.goto(await emailLink("verify"));
  await submit(page);
  await page.getByText("DIMPage 로그인", { exact: true }).waitFor();
  assert.ok(
    !page.url().includes("verify="),
    "Verification token must leave browser URL",
  );
  await login(page, loginPassword);
  const audits = [];
  async function audit(label, tab = page) {
    await tab.bringToFront();
    const result = await new AxeBuilder({ page: tab })
      .withTags(["wcag2a", "wcag2aa", "wcag21a", "wcag21aa"])
      .analyze();
    // axe aggregates results in a temporary tab; restore the real user-facing tab.
    await tab.bringToFront();
    const targets = result.incomplete
      .flatMap((v) =>
        v.nodes.map((n) => (n.target.length === 1 ? n.target[0] : null)),
      )
      .filter((x) => typeof x === "string");
    const appearance = await tab.evaluate(
      (selectors) =>
        Object.fromEntries(
          selectors.map((selector) => {
            const element = document.querySelector(selector);
            if (!element) return [selector, null];
            const style = getComputedStyle(element),
              backgrounds = [];
            for (
              let p = element;
              p && backgrounds.length < 10;
              p = p.parentElement
            ) {
              const s = getComputedStyle(p),
                before = getComputedStyle(p, "::before");
              backgrounds.push({
                tag: p.tagName,
                className: p.className?.baseVal ?? p.className,
                color: s.backgroundColor,
                image: s.backgroundImage,
                opacity: s.opacity,
                beforeColor: before.backgroundColor,
                beforeContent: before.content,
              });
            }
            return [
              selector,
              {
                color: style.color,
                fontSize: style.fontSize,
                fontWeight: style.fontWeight,
                ariaLabel: element.getAttribute("aria-label"),
                backgrounds,
              },
            ];
          }),
        ),
      targets,
    );
    audits.push({
      label,
      violations: result.violations.map((v) => ({
        id: v.id,
        impact: v.impact,
        nodes: v.nodes.map((n) => ({
          target: n.target,
          summary: n.failureSummary,
        })),
      })),
      incomplete: result.incomplete.map((v) => ({
        id: v.id,
        nodes: v.nodes.length,
        details: v.nodes.map((n) => ({
          target: n.target,
          appearance: appearance[n.target[0]],
          html: n.html.replace(/value="[^"]*"/g, 'value="[redacted]"'),
          summary: n.failureSummary,
          checks: [...n.any, ...n.all, ...n.none].map((c) => ({
            id: c.id,
            data: c.data,
            message: c.message,
          })),
        })),
      })),
    });
    console.log(
      "CHECK accessibility",
      label,
      "violations",
      result.violations.length,
    );
    await fs.writeFile(
      path.join(root, "build", "interaction-audit.json"),
      JSON.stringify(audits, null, 2),
    );
  }
  const anonymous = await browser.newContext({
      viewport: { width: 1365, height: 1000 },
    }),
    publicPage = await anonymous.newPage();
  await publicPage.goto(base);
  await publicPage.locator("#modal[open]").waitFor();
  assert.equal(await publicPage.locator(".profile, .sidebar").count(), 0);
  await audit("public-login", publicPage);
  await publicPage.screenshot({
    path: path.join(root, "build", "quality-login.png"),
    fullPage: true,
  });
  for (const route of ["login", "register", "forgot-password"]) {
    await publicPage.goto(base + "/" + route);
    await publicPage.locator("#modal[open]").waitFor();
    await audit(route, publicPage);
  }
  await anonymous.close();
  await page.bringToFront();
  await page.locator(".nav-item[data-view=pages]").click();
  await page.locator("[data-action=new-page]").click();
  await page.locator("#page-title").fill("접근성 검증 문서");
  await page.evaluate(() =>
    editor.commands.setContent({
      type: "doc",
      content: [
        {
          type: "paragraph",
          content: [{ type: "text", text: "품질 검증 본문" }],
        },
        {
          type: "taskList",
          content: [
            {
              type: "taskItem",
              attrs: { itemId: "quality-check", checked: false },
              content: [
                {
                  type: "paragraph",
                  content: [{ type: "text", text: "키보드 업무" }],
                },
              ],
            },
          ],
        },
      ],
    }),
  );
  await saved(page);
  await audit("page-editor");
  await page.locator("[data-action=page-info]").click();
  await audit("page-information");
  await page.locator("#checklist-links [data-register-item]").click();
  await page.locator("#checklist-links [data-edit-task]").waitFor();
  await page.locator("#checklist-links [data-edit-task]").click();
  await page.locator("#modal [data-add-task-check]").click();
  await audit("task-form");
  await page.locator("#modal [data-action=close-modal]").first().click();
  await page.locator("[data-action=sticky]").click();
  await audit("sticky-editor");
  await page.locator("[data-action=close-sticky]").click();
  await saved(page);
  for (const name of [
    "home",
    "projects",
    "tasks",
    "calendar",
    "notifications",
    "settings",
  ]) {
    await page
      .locator(
        name === "notifications"
          ? ".notification-button"
          : '.nav-item[data-view="' + name + '"]',
      )
      .click();
    await audit(name);
  }
  await page.locator(".nav-item[data-view=calendar]").click();
  await page.locator("[data-action=new-event]").click();
  await audit("calendar-form");
  await page.locator("#modal [data-action=close-modal]").first().click();
  await page.locator(".nav-item[data-view=settings]").click();
  await page.locator("[data-action=export]").click();
  await page.locator("#backup-vault").check();
  await audit("backup-export-form");
  await page.locator("#modal [data-action=close-modal]").first().click();
  await page.locator("[data-action=import-backup]").click();
  await audit("backup-import-form");
  await page.locator("#modal [data-action=close-modal]").first().click();
  await openVault(page);
  await audit("vault-locked");
  await page.locator("[data-action=unlock-vault]").click();
  await audit("vault-unlock-form");
  await page.locator("#modal [name=master]").fill(masterPassword);
  await submit(page);
  await page.locator("#vault-recovery-code").waitFor();
  await audit("vault-recovery-code");
  await submit(page);
  await saved(page);
  await page.locator("[data-action=new-secret]").click();
  await page.locator("#add-vault-field").click();
  await audit("vault-edit-form");
  await page.locator("#modal [data-action=close-modal]").first().click();
  await page.locator(".nav-item[data-view=pages]").click();
  await page.setViewportSize({ width: 390, height: 844 });
  await audit("mobile-page");
  await page.locator('[data-action="menu"]').focus();
  await page.keyboard.press("Enter");
  assert.equal(
    await page.locator('[data-action="menu"]').getAttribute("aria-expanded"),
    "true",
  );
  await page.waitForFunction(() =>
    document.querySelector(".sidebar").contains(document.activeElement),
  );
  await page.keyboard.press("Escape");
  assert.equal(
    await page.locator('[data-action="menu"]').getAttribute("aria-expanded"),
    "false",
  );
  assert.equal(
    await page
      .locator(".sidebar")
      .evaluate((el) => getComputedStyle(el).visibility),
    "hidden",
  );
  await page.keyboard.press("Tab");
  assert.equal(
    await page.evaluate(() =>
      document.querySelector(".sidebar").contains(document.activeElement),
    ),
    false,
  );
  await page.locator('[data-action="page-drawer"]').focus();
  await page.keyboard.press("Enter");
  assert.equal(
    await page
      .locator('[data-action="page-drawer"]')
      .getAttribute("aria-expanded"),
    "true",
  );
  await page.keyboard.press("Escape");
  assert.equal(
    await page
      .locator('[data-action="page-drawer"]')
      .getAttribute("aria-expanded"),
    "false",
  );
  await page.setViewportSize({ width: 1365, height: 1000 });
  await page.waitForFunction(
    () =>
      document
        .querySelector('[data-action="page-drawer"]')
        .getAttribute("aria-expanded") === "true",
  );
  const widthBefore = Number(
    await page.locator(".tree-resizer").getAttribute("aria-valuenow"),
  );
  await page.locator(".tree-resizer").focus();
  await page.keyboard.press("ArrowRight");
  assert.equal(
    Number(await page.locator(".tree-resizer").getAttribute("aria-valuenow")),
    Math.min(420, widthBefore + 20),
  );
  const canonical = async () =>
    (await (await page.request.get(base + "/api/workspace")).json()).data;
  const originalId = (await canonical()).pages[0].id;
  const serverPage = async () =>
    (await canonical()).pages.find((p) => p.id === originalId);
  async function retryWithKeyboard() {
    await page
      .getByRole("button", { name: "저장 재시도", exact: true })
      .focus();
    await page.keyboard.press("Enter");
    await saved(page);
  }
  async function recoveryCopy() {
    await page
      .locator("#save-recovery [data-action=export-local-draft]")
      .focus();
    await page.keyboard.press("Enter");
    const event = page.waitForEvent("download");
    await page.locator("#modal button[type=submit]").focus();
    await page.keyboard.press("Enter");
    const download = await event;
    return JSON.parse(await fs.readFile(await download.path(), "utf8"));
  }
  // Native modal containment, focus on first input, and restoration to its opener.
  await page.locator(".global-search").focus();
  await page.keyboard.press("Enter");
  await page.waitForFunction(
    () => document.activeElement?.id === "search-query",
  );
  assert.equal(
    await page.locator("#modal").getAttribute("aria-labelledby"),
    "modal-title",
  );
  for (let i = 0; i < 16; i++) {
    await page.keyboard.press("Tab");
    assert.equal(
      await page.evaluate(() =>
        document.querySelector("#modal").contains(document.activeElement),
      ),
      true,
    );
  }
  for (let i = 0; i < 16; i++) {
    await page.keyboard.press("Shift+Tab");
    assert.equal(
      await page.evaluate(() =>
        document.querySelector("#modal").contains(document.activeElement),
      ),
      true,
    );
  }
  await page.keyboard.press("Escape");
  await page.waitForFunction(() =>
    document.activeElement?.classList.contains("global-search"),
  );
  await page.locator(".nav-item[data-view=settings]").focus();
  await page.keyboard.press("Enter");
  await page.waitForFunction(() => document.activeElement.id === "content");
  await page.locator("[data-action=export]").focus();
  await page.keyboard.press("Enter");
  await page
    .locator("#modal [name=password]")
    .fill("Wrong-login-password-fixture");
  await page.locator("#modal [name=password]").press("Enter");
  await page.waitForFunction(
    () => document.activeElement?.id === "modal-error",
  );
  assert.equal(
    await page.locator("#modal [name=password]").inputValue(),
    "Wrong-login-password-fixture",
  );
  await page.keyboard.press("Control+k");
  assert.equal(
    await page.locator("#modal [name=password]").inputValue(),
    "Wrong-login-password-fixture",
  );
  await audit("reauthentication-error");
  await page.keyboard.press("Escape");
  await page.waitForFunction(
    () => document.activeElement?.dataset.action === "export",
  );
  // Restore the real tab after the audit aggregator, then target the trusted key event.
  await page.bringToFront();
  // The visible file-picker label has a keyboard reachable native input.
  await page.locator('[data-action="choose-page-file"]').focus();
  await page.waitForFunction(
    () => document.activeElement?.dataset.action === "choose-page-file",
  );
  const choose = page.waitForEvent("filechooser");
  await page.locator('[data-action="choose-page-file"]').press("Enter");
  await (
    await choose
  ).setFiles({
    name: "keyboard-quality.txt",
    mimeType: "text/plain",
    buffer: Buffer.from("keyboard import fixture"),
  });
  await page.waitForFunction(
    () => document.querySelector("#page-title")?.value === "keyboard-quality",
  );
  await saved(page);
  await page
    .locator('[data-page="' + originalId + '"]')
    .first()
    .focus();
  await page.keyboard.press("Enter");
  await page.locator("#page-body .tiptap").waitFor();
  // Sticky geometry has an equivalent keyboard form, beyond pointer dragging/resizing.
  await page.locator("[data-action=sticky]").focus();
  await page.keyboard.press("Enter");
  await page.locator("#sticky-layout").focus();
  await page.keyboard.press("Enter");
  await page.waitForFunction(
    () => document.activeElement?.getAttribute("name") === "x",
  );
  await page.locator("#modal [name=x]").fill("20");
  await page.locator("#modal [name=x]").press("ArrowUp");
  await page.locator("#modal [name=y]").fill("120");
  await page.locator("#modal [name=width]").fill("340");
  await page.locator("#modal [name=height]").fill("300");
  await audit("sticky-layout-form");
  // Drain prior navigation/editor saves before targeting this geometry transaction.
  await page.evaluate(() => flushChanges());
  const beforeGeometry = (
    await (await page.request.get(base + "/api/workspace")).json()
  ).revision;
  let dropMetadata = true;
  await page.route("**/api/workspace", async (route) => {
    if (route.request().method() === "PUT" && dropMetadata) {
      dropMetadata = false;
      const geometry = route.request().postDataJSON().data.stickyView;
      assert.equal(geometry.x, 21);
      assert.equal(geometry.height, 300);
      const response = await route.fetch();
      assert.equal(response.status(), 200);
      return route.abort("failed");
    }
    return route.continue();
  });
  await page.locator("#modal [name=height]").press("Enter");
  await page.waitForFunction(() => !document.querySelector("#modal").open);
  await page.waitForFunction(
    () => document.activeElement?.id === "sticky-layout",
  );
  await page.waitForFunction(() => saveFailure && !saving);
  await retryWithKeyboard();
  await page.unroute("**/api/workspace");
  assert.equal(
    (await (await page.request.get(base + "/api/workspace")).json()).revision,
    beforeGeometry + 1,
  );
  await page.waitForFunction(() => document.activeElement?.id === "page-title");
  const geometry = await page.locator("#sticky").boundingBox();
  assert.equal(Math.round(geometry.x), 21);
  assert.equal(Math.round(geometry.width), 340);
  await page.locator("[data-action=close-sticky]").focus();
  await page.keyboard.press("Enter");
  await saved(page);
  assert.equal(
    await page.evaluate(() => document.activeElement.id),
    "page-title",
  );
  // A real browser offline period keeps the same page object and retries on reconnect.
  const beforeOffline = await serverPage();
  await first.setOffline(true);
  await page.locator("#page-title").fill("offline draft preserved");
  await page.locator("#page-body .tiptap p").first().click();
  await page.keyboard.press("End");
  await page.keyboard.type(" offline body");
  await page.waitForFunction(() => saveFailure && !saving);
  assert.equal(
    await page.locator("#page-title").inputValue(),
    "offline draft preserved",
  );
  assert.equal(await page.locator("#saved").getAttribute("role"), "status");
  await audit("offline-recovery-controls");
  await first.setOffline(false);
  await saved(page);
  assert.equal((await serverPage()).title, "offline draft preserved");
  assert.ok((await serverPage()).body.includes("offline body"));
  assert.ok((await serverPage()).revision > beforeOffline.revision);
  let failOnce = true;
  await page.route("**/api/pages/*", async (route) => {
    if (route.request().method() === "PATCH" && failOnce) {
      failOnce = false;
      return route.fulfill({
        status: 503,
        contentType: "application/json",
        body: JSON.stringify({ message: "일시적 저장 장애 검증" }),
      });
    }
    return route.continue();
  });
  await page.locator("#page-title").fill("server failure draft preserved");
  await page.waitForFunction(() => saveFailure && !saving);
  assert.equal(
    await page.locator("#page-title").inputValue(),
    "server failure draft preserved",
  );
  await retryWithKeyboard();
  await page.unroute("**/api/pages/*");
  assert.equal((await serverPage()).title, "server failure draft preserved");
  // Server commits a page/task update but the response is lost. Rejected replay must be acknowledged safely.
  const beforeLoss = await serverPage();
  let dropOnce = true;
  await page.route("**/api/pages/*", async (route) => {
    if (route.request().method() === "PATCH" && dropOnce) {
      dropOnce = false;
      const response = await route.fetch();
      assert.equal(response.status(), 200);
      return route.abort("failed");
    }
    return route.continue();
  });
  await page.locator("#page-body .tiptap input[type=checkbox]").check();
  await page.waitForFunction(() => saveFailure && !saving);
  await retryWithKeyboard();
  await page.unroute("**/api/pages/*");
  assert.equal(
    (await serverPage()).revision,
    beforeLoss.revision + 1,
    "Response loss must not create a second revision",
  );
  assert.equal((await canonical()).tasks[0].status, "완료");
  assert.equal(await page.evaluate(() => data.tasks[0].status), "완료");
  assert.equal(await page.evaluate(() => conflict), false);
  // An actual other-tab update remains a conflict and never gets silently overwritten.
  const other = await first.newPage();
  await other.goto(base + "/?page=" + originalId);
  await other.locator("#page-title").fill("other tab canonical");
  await saved(other);
  await page.bringToFront();
  await page.locator("#page-title").fill("my rejected conflict draft");
  await page.getByText("다른 변경이 감지되었습니다", { exact: true }).waitFor();
  assert.equal(
    await page.locator("#page-title").inputValue(),
    "my rejected conflict draft",
  );
  await page.keyboard.press("Escape");
  assert.equal(
    await page.locator("#save-recovery [data-action=retry-save]").count(),
    0,
  );
  const conflictCopy = await recoveryCopy();
  assert.equal(
    conflictCopy.data.pages.find((p) => p.id === originalId).title,
    "my rejected conflict draft",
  );
  assert.equal((await serverPage()).title, "other tab canonical");
  await page
    .locator("#save-recovery [data-action=review-save-conflict]")
    .focus();
  await page.keyboard.press("Enter");
  await page.locator("#modal [data-action=reload-workspace]").focus();
  await page.keyboard.press("Enter");
  await page.waitForFunction(
    () => !conflict && !document.querySelector("#modal").open,
  );
  assert.equal(
    await page.locator("#page-title").inputValue(),
    "other tab canonical",
  );
  await other.close();
  // Revoke real sessions, then preserve an unsaved draft and clear the vault in memory.
  await page.evaluate(() =>
    request("/api/auth/revoke-sessions", { method: "POST" }),
  );
  await page.locator("#page-title").fill("expired session draft");
  await page
    .getByText("로그인 세션이 만료되었습니다", { exact: true })
    .waitFor();
  assert.equal(
    await page.evaluate(() => vaultKey === null && vaultItems.length === 0),
    true,
  );
  assert.equal(
    await page.locator("#saved").textContent(),
    "세션 만료 · 내보내기 필요",
  );
  await audit("expired-session-dialog");
  await page.keyboard.press("Escape");
  const expiredCopy = await recoveryCopy();
  assert.equal(
    expiredCopy.data.pages.find((p) => p.id === originalId).title,
    "expired session draft",
  );
  assert.equal(expiredCopy.data.vault, undefined);
  let leaveWarning = false;
  page.once("dialog", async (dialog) => {
    assert.equal(dialog.type(), "beforeunload");
    leaveWarning = true;
    await dialog.accept();
  });
  await login(page, loginPassword);
  assert.equal(
    leaveWarning,
    true,
    "Unsaved navigation must have a native warning",
  );
  assert.equal((await serverPage()).title, "other tab canonical");
  // Focus on the main region permits live updates; focus on a filter defers repaint without dropping it.
  await page.locator(".notification-button").focus();
  await page.keyboard.press("Enter");
  await page.locator("#notification-filter").focus();
  const pendingNote = await page.evaluate(() =>
    request("/api/notifications/activity", {
      method: "POST",
      body: JSON.stringify({
        id: crypto.randomUUID(),
        title: "keyboard deferred update",
        text: "fixture notification",
      }),
    }),
  );
  await page.waitForFunction(
    (id) => data.notifications.some((n) => n.id === id),
    pendingNote.id,
    { timeout: 22000 },
  );
  assert.equal(
    await page.evaluate(() => document.activeElement?.id),
    "notification-filter",
  );
  assert.equal(
    await page.locator('[data-notification="' + pendingNote.id + '"]').count(),
    0,
  );
  await page.locator(".notification-button").focus();
  await page
    .locator('[data-notification="' + pendingNote.id + '"]')
    .waitFor({ timeout: 22000 });
  await audit("notification-updates");
  console.log(
    "CHECK keyboard and resilience: modal focus/containment/return/error, native file picker, sticky geometry, offline recovery, 503 retry, accepted response-loss deduplication, other-tab conflict, session revocation, recovery copies and unload warning",
  );
  await fs.writeFile(
    path.join(root, "build", "interaction-audit.json"),
    JSON.stringify(audits, null, 2),
  );
  const issues = audits.filter((x) => x.violations.length);
  assert.deepEqual(issues, []);
  assert.deepEqual(failures, []);
  console.log("PASS accessibility and interaction quality");
} catch (error) {
  console.error(safe(error.stack));
  console.error(logs.slice(-20).map(safe).join("\n"));
  process.exitCode = 1;
} finally {
  await browser?.close();
  child.kill("SIGTERM");
  await Promise.race([
    new Promise((resolve) => child.once("exit", resolve)),
    new Promise((resolve) => setTimeout(resolve, 5000)),
  ]);
  if (child.exitCode === null) child.kill("SIGKILL");
  await fs.rm(temporary, { recursive: true, force: true });
}
