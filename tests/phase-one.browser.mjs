import { chromium } from "playwright";
import assert from "node:assert/strict";
import * as fs from "node:fs/promises";
import { existsSync } from "node:fs";
import path from "node:path";
import os from "node:os";
import { fileURLToPath } from "node:url";
import { spawn } from "node:child_process";

const root = fileURLToPath(new URL("../", import.meta.url));
const temporary = await fs.mkdtemp(path.join(os.tmpdir(), "dimpage-phase1-"));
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
  const completeSubmit = async (page) => {
    await submit(page);
    await page.waitForFunction(() => !document.querySelector("#modal").open);
  };
  console.log("CHECK Phase 1: document creation and blocks");
  await page.locator(".nav-item[data-view=pages]").click();
  await page.locator("[data-action=onboarding-page]").click();
  await page.locator("#page-title").fill("Phase 1 root");
  await page.locator(".tiptap").fill("Root searchable content");
  await saved(page);
  let state = await (await page.request.get(base + "/api/workspace")).json();
  const rootId = state.data.pages[0].id;
  await page.locator("[data-action=child-page]").click();
  await page.locator("#page-title").fill("Phase 1 child");
  await page.locator(".tiptap").fill("Child original content");
  await saved(page);
  state = await (await page.request.get(base + "/api/workspace")).json();
  const childId = state.data.pages.find((p) => p.parent === rootId).id;
  const childVersion = state.data.pages.find((p) => p.id === childId).revision;
  await page.locator("[data-action=page-info]").click();
  await page.locator("#page-tags").fill("release, 한글");
  await saved(page);
  await page.locator("[data-action=page-info]").click();
  await page.locator("[data-action=favorite]").click();
  await saved(page);
  // Slash keyboard menu, then real Chromium composition events.
  await page.locator(".tiptap").fill("");
  await page.locator(".tiptap").press("/");
  await page.locator("#slash-query").fill("제목 3");
  await page.locator("#slash-query").press("Enter");
  await page.locator(".tiptap h3").waitFor();
  const cdp = await first.newCDPSession(page);
  await page.locator(".tiptap").click();
  await cdp.send("Input.imeSetComposition", {
    text: "한글 조합",
    selectionStart: 5,
    selectionEnd: 5,
  });
  await cdp.send("Input.insertText", { text: "한글 조합" });
  await saved(page);
  assert.ok(
    (await page.locator(".tiptap").textContent()).includes("한글 조합"),
  );
  await page.locator(".tiptap").press("End");
  await page.locator(".tiptap").press("Enter");
  await page.locator(".tiptap").evaluate((element) => {
    const transfer = new DataTransfer();
    transfer.setData(
      "text/html",
      "<table><tbody><tr><th>이름</th><th>값</th></tr><tr><td>한글</td><td>123</td></tr></tbody></table>",
    );
    element.dispatchEvent(
      new ClipboardEvent("paste", {
        clipboardData: transfer,
        bubbles: true,
        cancelable: true,
      }),
    );
  });
  await page.locator(".tiptap table").waitFor();
  await saved(page);
  console.log("CHECK Phase 1: version comparison and restore");
  await page.locator("[data-action=history]").click();
  await page.locator(`[data-version="${childVersion}"]`).click();
  await page.locator(".version-diff").waitFor();
  await completeSubmit(page);
  assert.equal(await page.locator("#page-title").inputValue(), "Phase 1 child");
  assert.ok(
    (await page.locator(".tiptap").textContent()).includes(
      "Child original content",
    ),
  );
  // Stable link is rendered with the immutable ID; rename and move retain it.
  await page.locator('[data-format="페이지 링크"]').click();
  await page.locator("#modal [name=page]").selectOption(rootId);
  await completeSubmit(page);
  await saved(page);
  await page.locator(`.tiptap a[href="/?page=${rootId}"]`).click();
  await page.waitForFunction(
    () => document.querySelector("#page-title")?.value === "Phase 1 root",
  );
  await page.locator("#page-title").fill("Root renamed");
  await saved(page);
  await page.locator("[data-action=manage-spaces]").click();
  await page.locator("#modal [data-action=space]").click();
  await page.locator("#modal [name=name]").fill("Destination");
  await completeSubmit(page);
  state = await (await page.request.get(base + "/api/workspace")).json();
  const dest = state.data.spaces.find((s) => s.name === "Destination").id;
  await page.locator("[data-action=manage-spaces]").click();
  await page.locator(`[data-edit-space="${dest}"]`).click();
  await page.locator("#modal [name=name]").fill("Destination renamed");
  await page.locator("#modal [name=color]").selectOption("green");
  await completeSubmit(page);
  await page.locator("[data-action=manage-spaces]").click();
  await page.locator(`[data-order-space="${dest}"]`).click();
  await page
    .locator("#modal .history-row")
    .first()
    .locator(`[data-edit-space="${dest}"]`)
    .waitFor();
  await page.locator("#modal [data-action=close-modal]").click();
  await page.locator("[data-action=page-options]").click();
  await page.locator("[data-action=move-page]").click();
  await page.locator("#modal [name=space]").selectOption(dest);
  await completeSubmit(page);
  state = await (await page.request.get(base + "/api/workspace")).json();
  assert.ok(state.data.pages.every((p) => p.space === dest));
  await page.locator('.tree-page[data-page="' + childId + '"]').click();
  await page.locator(`.tiptap a[href="/?page=${rootId}"]`).click();
  await page.waitForFunction(
    () => document.querySelector("#page-title")?.value === "Root renamed",
  );
  // Search is escaped and all filters are wired to the server.
  console.log("CHECK Phase 1: search and independent tabs");
  await page.locator("[data-action=search]").first().click();
  await page.locator("#search-query").fill("Root renamed");
  await page.locator("#search-space").selectOption(dest);
  await page.locator("#search-type").selectOption("pages");
  await page.locator("#search-results .search-result").waitFor();
  await page.locator("#search-results .search-result").click();
  const secondPage = await first.newPage();
  secondPage.setDefaultTimeout(20000);
  await secondPage.goto(base + "/?page=" + childId);
  await secondPage.locator("#page-title").waitFor();
  await Promise.all([
    page.locator("#page-title").fill("Independent root"),
    secondPage.locator("#page-title").fill("Independent child"),
  ]);
  await Promise.all([saved(page), saved(secondPage)]);
  state = await (await page.request.get(base + "/api/workspace")).json();
  assert.equal(
    state.data.pages.find((p) => p.id === rootId).title,
    "Independent root",
  );
  assert.equal(
    state.data.pages.find((p) => p.id === childId).title,
    "Independent child",
  );
  // Both windows load the same revision, then first window wins.
  await secondPage.goto(base + "/?page=" + rootId);
  await secondPage.locator("#page-title").waitFor();
  await page.locator("#page-title").fill("Winning root");
  await saved(page);
  await secondPage.locator("#page-title").fill("Preserved losing draft");
  await secondPage
    .getByText("다른 변경이 감지되었습니다", { exact: true })
    .waitFor();
  assert.equal(
    await secondPage.locator("#page-title").inputValue(),
    "Preserved losing draft",
  );
  await secondPage.locator("[data-action=reload-workspace]").click();
  await secondPage.waitForFunction(
    () => !document.querySelector("#modal").open,
  );
  assert.equal(
    await secondPage.locator("#page-title").inputValue(),
    "Winning root",
  );
  await secondPage.close();
  console.log(
    "CHECK Phase 1: duplicate, trash, space restore, mobile, long document",
  );
  await page.locator("[data-action=page-options]").click();
  await page.locator("[data-action=duplicate]").click();
  await page.waitForFunction(() =>
    document.querySelector("#page-title")?.value.endsWith("(복사)"),
  );
  state = await (await page.request.get(base + "/api/workspace")).json();
  assert.equal(state.data.pages.length, 4);
  await page.locator("[data-action=page-options]").click();
  await page.locator("[data-action=delete-page]").click();
  await completeSubmit(page);
  state = await (await page.request.get(base + "/api/workspace")).json();
  assert.equal(state.data.pages.length, 2);
  await page.locator("[data-action=trash]").click();
  await page.locator("#modal [data-action^=untrash-]").click();
  await page.waitForFunction(() => !document.querySelector("#modal").open);
  state = await (await page.request.get(base + "/api/workspace")).json();
  assert.equal(state.data.pages.length, 4);
  await page.locator("[data-action=manage-spaces]").click();
  await page.locator(`[data-trash-space="${dest}"]`).click();
  await completeSubmit(page);
  state = await (await page.request.get(base + "/api/workspace")).json();
  assert.equal(state.data.pages.length, 0);
  await page.locator("[data-action=trash]").click();
  await page.locator("#modal [data-action^=untrash-]").click();
  await page.waitForFunction(() => !document.querySelector("#modal").open);
  state = await (await page.request.get(base + "/api/workspace")).json();
  assert.equal(state.data.pages.length, 4);
  await page.goto(base + "/?page=" + rootId);
  await page.locator("#page-title").waitFor();
  const longText = Array.from(
    { length: 700 },
    (_, i) => `긴 문서 ${i}: 한국어와 키보드 편집을 검증합니다.`,
  ).join("\n");
  await page.locator(".tiptap").fill(longText);
  await saved(page);
  await page.reload();
  await page.locator(".tiptap").waitFor();
  assert.ok(
    (await page.locator(".tiptap").textContent()).includes("긴 문서 699"),
  );
  const previousTreeWidth = (await page.locator(".page-tree").boundingBox())
    .width;
  await page.locator(".tree-resizer").focus();
  await page.keyboard.press("ArrowRight");
  await page.reload();
  await page.locator(".tree-resizer").waitFor();
  assert.equal(
    (await page.locator(".page-tree").boundingBox()).width,
    previousTreeWidth + 20,
  );
  await page.setViewportSize({ width: 390, height: 844 });
  await page.locator("[data-action=page-drawer]").click();
  await page.locator(".page-tree.drawer-open").waitFor();
  await page.locator(`.tree-page[data-page="${childId}"]`).click();
  assert.equal(
    await page.locator("#page-title").inputValue(),
    "Independent child",
  );
  await page.setViewportSize({ width: 1365, height: 1000 });
  // Text from titles and clipboard HTML must remain inert.
  await page
    .locator("#page-title")
    .fill("<img src=x onerror=window.__phase1XSS=1>");
  await saved(page);
  await page.locator("[data-action=search]").first().click();
  await page.locator("#search-query").fill("onerror");
  await page.locator("#search-results .search-result").waitFor();
  assert.equal(await page.locator("#search-results img").count(), 0);
  await page.locator("#modal [data-action=close-modal]").click();
  await page.locator("#page-title").fill("Independent child");
  await saved(page);
  await page.locator(".nav-item[data-view=settings]").click();
  await page.locator("#import-file").setInputFiles({
    name: "all-blocks.md",
    mimeType: "text/markdown",
    buffer: Buffer.from(
      "# 제목\n\n## 둘째\n\n### 셋째\n\n**굵게** *기울임* ~~취소~~ `코드`\n\n- 목록\n\n1. 순서\n\n- [ ] 체크\n\n> 인용\n\n---\n\n```js\nconst value = 1;\n```\n\n| 열 | 값 |\n| --- | --- |\n| 한글 | 42 |\n\n[원본](/?page=" +
        rootId +
        ")",
    ),
  });
  await page.waitForFunction(
    () => document.querySelector("#page-title")?.value === "all-blocks",
  );
  console.log(
    "CHECK imported node types:",
    await page.evaluate(() => editor.getJSON().content.map((n) => n.type)),
  );
  await page.locator(".tiptap ol").waitFor();
  await page.locator(".tiptap table").waitFor();
  await page.locator(".tiptap").press("End");
  await page.keyboard.type(" 저장");
  await saved(page);
  await page.reload();
  await page.locator(".tiptap ol").waitFor();
  await page.locator(".tiptap table").waitFor();
  await page.screenshot({ path: "/tmp/dimpage-phase1-desktop.png" });
  await page.locator("[data-action=page-options]").click();
  const downloadEvent = page.waitForEvent("download");
  await page.locator("[data-action=export-page]").click();
  const exported = await downloadEvent;
  const exportedText = await fs.readFile(await exported.path(), "utf8");
  assert.ok(exportedText.includes("const value = 1;"));
  assert.ok(exportedText.includes("/?page=" + rootId));
  await page.locator("#modal [data-action=close-modal]").click();
  let aborted = false;
  await page.route("**/api/pages/*", (route) => {
    if (route.request().method() === "PATCH" && !aborted) {
      aborted = true;
      return route.abort("failed");
    }
    return route.continue();
  });
  await page.locator("#page-title").fill("Retry preserved");
  await page.waitForFunction(
    () =>
      document.querySelector("#saved")?.textContent === "저장 실패 · 다시 시도",
  );
  assert.equal(
    await page.locator("#page-title").inputValue(),
    "Retry preserved",
  );
  await saved(page);
  await page.unroute("**/api/pages/*");
  assert.equal(await page.evaluate(() => window.__phase1XSS), undefined);
  await page.locator(".nav-item[data-view=settings]").click();
  await page.locator("#import-file").setInputFiles({
    name: "plain-note.txt",
    mimeType: "text/plain",
    buffer: Buffer.from(
      "# literal <img onerror=window.__phase1XSS=1>\nsecond line",
    ),
  });
  await page.waitForFunction(
    () => document.querySelector("#page-title")?.value === "plain-note",
  );
  assert.equal(await page.locator(".tiptap h1,.tiptap img").count(), 0);
  assert.ok(
    (await page.locator(".tiptap").textContent()).includes("# literal <img"),
  );
  await page.reload();
  await page.locator(".tiptap").waitFor();
  assert.ok(
    (await page.locator(".tiptap").textContent()).includes("second line"),
  );
  assert.deepEqual(failures, []);
  console.log(
    "PASS browser Phase 1: page persistence, tags, favorite, slash, Chromium IME, HTML table paste, history comparison/restore, stable link, subtree move/duplicate/trash, spaces, filtered search, independent/same-page tabs, conflict draft preservation, long document, responsive navigation",
  );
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
