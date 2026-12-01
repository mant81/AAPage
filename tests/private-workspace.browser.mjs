import { chromium } from "playwright";
import assert from "node:assert/strict";
import * as fs from "node:fs/promises";
import { existsSync } from "node:fs";
import path from "node:path";
import os from "node:os";
import { fileURLToPath } from "node:url";
import { spawn } from "node:child_process";

const root = fileURLToPath(new URL("../", import.meta.url));
const temporary = await fs.mkdtemp(path.join(os.tmpdir(), "dimpage-private-"));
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
  const snapshot = async () =>
    (await (await page.request.get(base + "/api/workspace")).json()).data;
  await page.locator(".nav-item[data-view=pages]").click();
  await page.locator("[data-action=new-page]").click();
  await page.locator("#page-title").fill("포스트잇 원본");
  await page.evaluate(() =>
    editor.commands.setContent({
      type: "doc",
      content: [
        {
          type: "paragraph",
          content: [
            { type: "text", text: "서식 보존", marks: [{ type: "bold" }] },
          ],
        },
        {
          type: "codeBlock",
          attrs: { language: "javascript" },
          content: [{ type: "text", text: "const preserved = true;" }],
        },
        {
          type: "table",
          content: [
            {
              type: "tableRow",
              content: [
                {
                  type: "tableCell",
                  content: [
                    {
                      type: "paragraph",
                      content: [{ type: "text", text: "표 내용" }],
                    },
                  ],
                },
              ],
            },
          ],
        },
        {
          type: "taskList",
          content: [
            {
              type: "taskItem",
              attrs: { checked: false, itemId: "private-sticky-task" },
              content: [
                {
                  type: "paragraph",
                  content: [{ type: "text", text: "포스트잇 업무" }],
                },
              ],
            },
          ],
        },
        {
          type: "paragraph",
          content: [
            {
              type: "text",
              text: "외부 링크",
              marks: [
                { type: "link", attrs: { href: "https://example.test" } },
              ],
            },
          ],
        },
      ],
    }),
  );
  await saved(page);
  const pageId = (await snapshot()).pages[0].id;
  await page.locator("#checklist-links [data-register-item]").click();
  await page.locator("#checklist-links [data-edit-task]").waitFor();
  await page.locator("[data-action=sticky]").click();
  await page.locator("#sticky .tiptap table").waitFor();
  await page.locator("#sticky .tiptap input[type=checkbox]").check();
  await saved(page);
  let state = await snapshot();
  assert.equal(state.tasks[0].status, "완료");
  assert.equal(
    await page.locator("#page-body input[type=checkbox]").isChecked(),
    true,
  );
  const types = state.pages[0].content.content.map((n) => n.type);
  assert.ok(
    types.includes("table") &&
      types.includes("codeBlock") &&
      types.includes("taskList"),
  );
  assert.equal(
    state.pages[0].content.content[0].content[0].marks[0].type,
    "bold",
  );
  assert.equal(
    state.pages[0].content.content.at(-1).content[0].marks[0].attrs.href,
    "https://example.test",
  );
  await page.locator("#sticky .tiptap p").first().click();
  await page.keyboard.press("End");
  await page.keyboard.type(" sticky edit");
  await saved(page);
  assert.ok((await snapshot()).pages[0].body.includes("sticky edit"));
  assert.ok(
    (await page.locator("#page-body").textContent()).includes("sticky edit"),
  );
  await page.locator("#sticky-color").selectOption("purple");
  // Exercise actual drag and native CSS resize rather than only metadata assignment.
  const drag = await page
    .locator("#sticky .sticky-header strong")
    .boundingBox();
  await page.mouse.move(drag.x + 10, drag.y + 8);
  await page.mouse.down();
  await page.mouse.move(700, 180, { steps: 5 });
  await page.mouse.up();
  const box = await page.locator("#sticky").boundingBox();
  await page.mouse.move(box.x + box.width - 3, box.y + box.height - 3);
  await page.mouse.down();
  await page.mouse.move(box.x + box.width + 40, box.y + box.height + 30, {
    steps: 4,
  });
  await page.mouse.up();
  await saved(page);
  state = await snapshot();
  assert.equal(state.stickyView.color, "purple");
  assert.ok(state.stickyView.width >= 320);
  const stored = state.stickyView;
  await page.reload();
  await page.locator("#sticky[data-color=purple]").waitFor();
  const restored = await page.locator("#sticky").boundingBox();
  assert.ok(
    Math.abs(restored.x - stored.x) < 2 &&
      Math.abs(restored.width - stored.width) < 2,
  );
  await page.locator("#sticky-restore").uncheck();
  await saved(page);
  await page.reload();
  assert.equal(await page.locator("#sticky").count(), 0);
  await page.locator(".nav-item[data-view=pages]").click();
  await page.locator("[data-action=sticky]").click();
  await page.locator("#sticky-restore").check();
  await saved(page);
  await page.locator("[data-action=close-sticky]").click();
  await saved(page);

  await openVault(page);
  await page.locator("[data-action=unlock-vault]").click();
  await page.locator("#modal [name=master]").fill(masterPassword);
  await submit(page);
  await page.locator("#vault-recovery-code").waitFor();
  await submit(page);
  await saved(page);
  await page.locator("[data-action=new-secret]").click();
  await page.locator("#modal [name=category]").selectOption("ssh");
  await page.locator("#modal [name=name]").fill("private-server-fixture");
  await page.locator("#modal [name=username]").fill("private-user-fixture");
  await page.locator("#generate-secret").click();
  assert.match(
    await page.locator("#modal [name=secret]").inputValue(),
    /^[A-Za-z0-9_-]{24}$/,
  );
  await page.locator("#modal [name=secret]").fill("private-secret-fixture");
  await page.locator("#modal [name=notes]").fill("private-note-fixture");
  await page.locator("#add-vault-field").click();
  await page
    .getByLabel("사용자 필드 이름", { exact: true })
    .fill(
      'private-label-fixture<img src=x onerror="window.__privateXSS=true">',
    );
  await page
    .getByLabel("사용자 필드 값", { exact: true })
    .fill("private-value-fixture");
  await submit(page);
  await saved(page);
  await page.locator("[data-action=edit-secret-0]").click();
  assert.equal(
    await page.locator("#modal [name=category]").inputValue(),
    "ssh",
  );
  assert.equal(
    await page.getByLabel("사용자 필드 값", { exact: true }).inputValue(),
    "private-value-fixture",
  );
  await page.locator("#modal [name=category]").selectOption("api");
  await submit(page);
  await saved(page);
  await first.grantPermissions(["clipboard-read", "clipboard-write"]);
  await page.clock.install();
  await page.locator("[data-action=copy-secret-0]").click();
  assert.equal(
    await page.evaluate(() => navigator.clipboard.readText()),
    "private-secret-fixture",
  );
  await page.clock.fastForward(31000);
  await page.waitForFunction(
    async () => (await navigator.clipboard.readText()) === "",
  );
  await page.locator("[data-action=copy-secret-0]").click();
  await page.evaluate(() =>
    navigator.clipboard.writeText("later-user-clipboard"),
  );
  await page.clock.fastForward(31000);
  assert.equal(
    await page.evaluate(() => navigator.clipboard.readText()),
    "later-user-clipboard",
  );
  await page.locator(".nav-item[data-view=pages]").click();
  await page.locator("[data-action=page-info]").click();
  await page.locator("[data-action=link-vault-item]").click();
  await submit(page);
  await saved(page);
  state = await snapshot();
  assert.equal(state.pages[0].vaultRefs.length, 1);
  assert.match(state.pages[0].vaultRefs[0], /^[0-9a-f-]{36}$/);
  for (const value of [
    "private-server-fixture",
    "private-user-fixture",
    "private-secret-fixture",
    "private-note-fixture",
    "private-label-fixture",
    "private-value-fixture",
  ])
    assert.equal(
      JSON.stringify(state).includes(value),
      false,
      "Server snapshot must contain ciphertext and opaque references only",
    );
  assert.equal(
    (
      await (
        await page.request.get(base + "/api/search?q=private-secret-fixture")
      ).json()
    ).total,
    0,
  );
  await page.locator(".vault-references [data-action=show-secret-0]").click();
  assert.equal(await page.locator("#modal img").count(), 0);
  assert.equal(await page.evaluate(() => window.__privateXSS), undefined);
  assert.equal(
    await page.locator("#modal [name=secret]").getAttribute("type"),
    "password",
  );
  await page.locator("#reveal-vault-value").click();
  assert.equal(
    await page.locator("#modal [name=secret]").getAttribute("type"),
    "text",
  );
  // Lock clears both a revealed modal and decrypted page labels.
  await page.evaluate(() => lockVault());
  assert.equal(await page.locator("#modal").evaluate((el) => el.open), false);
  assert.equal(
    (await page.content()).includes("private-secret-fixture"),
    false,
  );
  assert.equal(
    (await page.content()).includes("private-server-fixture"),
    false,
  );
  await page.locator(".vault-references [data-action=unlock-vault]").click();
  await page.locator("#modal [name=master]").fill(masterPassword);
  await submit(page);
  await page
    .locator(".vault-references")
    .getByText("private-server-fixture", { exact: true })
    .waitFor();
  await openVault(page);
  await page.locator("[data-action=change-master]").click();
  await page.locator("#modal [name=current]").fill(masterPassword);
  await page.locator("#modal [name=master]").fill(recoveredMaster);
  await page.locator("#modal [name=confirmation]").fill(recoveredMaster);
  await submit(page);
  await saved(page);
  await page.locator("[data-action=lock-vault]").click();
  await page.locator("[data-action=unlock-vault]").click();
  await page.locator("#modal [name=master]").fill(masterPassword);
  await submit(page);
  await page.locator("#modal-error").filter({ hasText: "무결성" }).waitFor();
  await page.locator("#modal [name=master]").fill(recoveredMaster);
  await submit(page);
  await page.getByText("private-server-fixture", { exact: true }).waitFor();
  await saved(page);
  // Delayed encryption must not overwrite the capsule after locking.
  const before = (await snapshot()).vault;
  await page.locator("[data-action=edit-secret-0]").click();
  await page
    .locator("#modal [name=secret]")
    .fill("discard-pending-secret-fixture");
  await page.evaluate(() => {
    const seal = window.DIMVault.sealPayload;
    window.DIMVault = {
      ...window.DIMVault,
      sealPayload: async (...args) => {
        await new Promise((resolve) => (window.releaseSeal = resolve));
        return seal(...args);
      },
    };
    window.restoreSeal = () =>
      (window.DIMVault = { ...window.DIMVault, sealPayload: seal });
  });
  await submit(page);
  await page.waitForFunction(() => !!window.releaseSeal);
  await page.evaluate(() => {
    lockVault();
    window.releaseSeal();
    window.restoreSeal();
  });
  await page.waitForFunction(() => !saving);
  await page.waitForTimeout(300);
  assert.deepEqual((await snapshot()).vault, before);
  assert.equal(
    (await page.content()).includes("discard-pending-secret-fixture"),
    false,
  );
  await page.locator("[data-action=unlock-vault]").click();
  await page.locator("#modal [name=master]").fill(recoveredMaster);
  await submit(page);
  await page.getByText("private-server-fixture", { exact: true }).waitFor();
  await page.locator("[data-action=remove-secret-0]").click();
  await submit(page);
  await saved(page);
  await page.locator(".nav-item[data-view=pages]").click();
  await page
    .locator(".vault-references")
    .getByText("사용할 수 없는 참조", { exact: true })
    .waitFor();
  await page.locator(".vault-references [data-action^=unlink-vault-]").click();
  await saved(page);
  assert.deepEqual((await snapshot()).pages[0].vaultRefs, []);
  await page.locator("[data-action=sticky]").click();
  await page.setViewportSize({ width: 390, height: 844 });
  const mobile = await page.locator("#sticky").boundingBox();
  assert.ok(
    mobile.x >= 0 &&
      mobile.x + mobile.width <= 390 &&
      mobile.y + mobile.height <= 844,
  );
  assert.equal(
    (await page.content()).includes("private-secret-fixture"),
    false,
  );
  await page.evaluate(() => endLocalSession());
  assert.equal(await page.locator("#sticky").count(), 0);
  assert.deepEqual(failures, []);
  console.log(
    "PASS browser private workspace: rich sticky/task sync, geometry/color/restore/mobile, vault categories/custom fields/edit/reveal/master rotation, opaque page references, lock cleanup, delayed encryption rejection, deletion and logout",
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
