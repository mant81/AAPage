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
  const completeSubmit = async () => {
    await submit(page);
    await page.waitForFunction(() => !document.querySelector("#modal").open);
  };
  const state = async () =>
    (await page.request.get(base + "/api/workspace")).json();
  await page.locator(".nav-item[data-view=pages]").click();
  await page.locator("[data-action=onboarding-page]").click();
  await page.locator("#page-title").fill("체크리스트 원본");
  await page.locator(".tiptap").fill("한글 원본 작업");
  await page.locator('[data-format="체크"]').click();
  await saved(page);
  await page.locator("[data-register-item]").waitFor();
  await page.locator("[data-register-item]").click();
  await page.locator("#checklist-links [data-edit-task]").waitFor();
  let current = await state();
  let task = current.data.tasks[0],
    pageId = task.page;
  assert.equal(current.data.tasks.length, 1);
  assert.equal(task.title, "한글 원본 작업");
  assert.ok(task.sourceItem);
  const repeated = await page.evaluate(
    async ({ page, item }) =>
      request("/api/tasks", {
        method: "POST",
        body: JSON.stringify({ page, sourceItem: item }),
      }),
    { page: pageId, item: task.sourceItem },
  );
  assert.equal(repeated.id, task.id);
  // Document completion and task completion use one canonical task.
  await page.locator(".tiptap input[type=checkbox]").check();
  await saved(page);
  current = await state();
  assert.equal(current.data.tasks[0].status, "완료");
  assert.ok(current.data.tasks[0].completedAt);
  await page.locator("#checklist-links [data-edit-task]").click();
  assert.equal(
    await page.locator("#modal [name=title]").getAttribute("readonly"),
    "",
  );
  await page.locator("#modal [name=status]").selectOption("진행 중");
  await page.locator("#modal [name=description]").fill("상세 설명");
  await page.locator("#modal [name=priority]").selectOption("높음");
  await page.locator("#modal [name=due]").fill("2026-12-20");
  await page.locator("#modal [data-add-task-check]").click();
  await page
    .locator("#modal .task-check-edit input[type=text]")
    .fill("세부 검증");
  await completeSubmit();
  assert.equal(
    await page.locator(".tiptap input[type=checkbox]").isChecked(),
    false,
  );
  current = await state();
  assert.equal(current.data.tasks[0].description, "상세 설명");
  assert.equal(current.data.tasks[0].checklist.length, 1);
  assert.equal(current.data.tasks[0].completedAt, null);
  // Rename source text and check task UI after persistence/reload.
  await page.locator(".tiptap li p").fill("변경한 원본 제목");
  await saved(page);
  await page.locator(".nav-item[data-view=tasks]").click();
  await page
    .locator(".task-row [data-edit-task]")
    .filter({ hasText: "변경한 원본 제목" })
    .waitFor();
  await page.locator(".task-row [data-complete]").click();
  await page.waitForFunction(() =>
    document
      .querySelector(".task-row .task-checkbox")
      ?.classList.contains("checked"),
  );
  await page.goto(base + "/?page=" + pageId);
  await page.locator(".tiptap input[type=checkbox]").waitFor();
  assert.equal(
    await page.locator(".tiptap input[type=checkbox]").isChecked(),
    true,
  );
  await page.locator("#checklist-links [data-edit-task]").click();
  await page.locator("#modal [data-action^=delete-task-]").click();
  await page.waitForFunction(() => !document.querySelector("#modal").open);
  await page.locator("[data-register-item]").waitFor();
  current = await state();
  assert.equal(current.data.tasks.length, 0);
  assert.equal(
    await page.locator(".tiptap input[type=checkbox]").isChecked(),
    true,
  );
  // Re-register the remaining source, then remove the source. The task remains.
  await page.locator("[data-register-item]").click();
  await page.locator("#checklist-links [data-edit-task]").waitFor();
  current = await state();
  assert.notEqual(current.data.tasks[0].id, task.id);
  const sourceRemoved = page.waitForResponse(async (response) => {
    if (
      !response.url().endsWith("/api/pages/" + pageId) ||
      response.request().method() !== "PATCH" ||
      response.status() !== 200
    )
      return false;
    const document = await response.json();
    return !JSON.stringify(document.content).includes('"type":"taskItem"');
  });
  // Use actual editor selection/deletion. DOM fill can leave the selection outside
  // the old task list, where a toggle creates another list rather than removing it.
  await page.locator(".tiptap").focus();
  await page.keyboard.press("Control+a");
  await page.keyboard.press("Backspace");
  await page.waitForFunction(
    () => !JSON.stringify(editor.getJSON()).includes('"type":"taskItem"'),
  );
  await page.keyboard.insertText("원본 체크 항목 삭제 후 일반 문단");
  await sourceRemoved;
  await saved(page);
  current = await state();
  assert.equal(current.data.tasks.length, 1);
  assert.equal(current.data.tasks[0].sourceItem, null);
  assert.match(
    current.data.pages.find((p) => p.id === pageId).body,
    /원본 체크 항목 삭제 후 일반 문단/,
  );
  await page.locator(".nav-item[data-view=tasks]").click();
  await page.locator(".task-row [data-edit-task]").click();
  await page.locator("#modal [name=title]").fill("독립 업무로 변경");
  assert.equal(await page.locator("#modal [name=due]").inputValue(), "");
  await completeSubmit();
  await page.reload();
  await page.locator(".nav-item[data-view=tasks]").click();
  await page.getByText("독립 업무로 변경", { exact: true }).waitFor();
  await page.locator("[data-action=new-task]").click();
  await page.locator("#modal [name=title]").fill("직접 생성 업무");
  await page.locator("#modal [name=page]").selectOption(pageId);
  await completeSubmit();
  current = await state();
  assert.equal(current.data.tasks.length, 2);
  await page.screenshot({ path: "/tmp/dimpage-tasks.png" });
  await page.setViewportSize({ width: 390, height: 844 });
  await page.locator(".task-row [data-edit-task]").first().click();
  await page.locator("#modal [name=description]").fill("모바일 설명");
  await completeSubmit();
  const second = await first.newPage();
  second.setDefaultTimeout(20000);
  await second.goto(base);
  await second.locator(".nav-item[data-view=tasks]").click();
  await page.locator(".task-row [data-edit-task]").first().click();
  await second.locator(".task-row [data-edit-task]").first().click();
  await page.locator("#modal [name=description]").fill("먼저 저장한 설명");
  await second.locator("#modal [name=description]").fill("보존할 충돌 초안");
  await completeSubmit();
  await submit(second);
  await second.locator("#modal-error").filter({ hasText: "변경" }).waitFor();
  assert.equal(
    await second.locator("#modal [name=description]").inputValue(),
    "보존할 충돌 초안",
  );
  current = await state();
  assert.equal(current.data.tasks[0].description, "먼저 저장한 설명");
  await second.close();
  assert.deepEqual(failures, []);
  console.log(
    "PASS browser tasks: checklist registration/idempotency, document-to-task completion, task-to-document resume/completion, description/priority/due/checklist, source title sync, deletion preservation, detach, manual CRUD, reload",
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
