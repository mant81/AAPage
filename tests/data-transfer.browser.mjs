import { chromium } from "playwright";
import assert from "node:assert/strict";
import * as fs from "node:fs/promises";
import { existsSync } from "node:fs";
import path from "node:path";
import os from "node:os";
import { fileURLToPath } from "node:url";
import { spawn } from "node:child_process";

const root = fileURLToPath(new URL("../", import.meta.url));
const temporary = await fs.mkdtemp(path.join(os.tmpdir(), "dimpage-transfer-"));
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
async function emailLink(purpose, recipient = email) {
  const directory = path.join(temporary, "outbox");
  for (const name of await fs.readdir(directory)) {
    const message = await fs.readFile(path.join(directory, name), "utf8");
    if (!message.startsWith("To: " + recipient + "\n")) continue;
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
  const state = async (tab) =>
    (await (await tab.request.get(base + "/api/workspace")).json()).data;
  async function backup(tab, format, includeVault = false) {
    await tab.locator(".nav-item[data-view=settings]").click();
    await tab.locator("[data-action=export]").click();
    await tab.locator("#modal [name=format]").selectOption(format);
    await tab.locator("#modal [name=password]").fill(loginPassword);
    if (includeVault) {
      await tab.locator("#backup-vault").check();
      await tab
        .locator("#modal [name=backupPassword]")
        .fill("Backup-file-password-2026");
      await tab
        .locator("#modal [name=backupConfirmation]")
        .fill("Backup-file-password-2026");
    }
    const downloadEvent = tab.waitForEvent("download");
    await submit(tab);
    const download = await downloadEvent;
    const destination = path.join(
      temporary,
      "backup-" +
        Date.now() +
        (includeVault
          ? ".dimpage.json"
          : format === "bundle"
            ? ".zip"
            : ".json"),
    );
    await download.saveAs(destination);
    await tab.waitForFunction(() => !document.querySelector("#modal").open);
    return destination;
  }
  async function choose(tab, file, backupPassword = "") {
    await tab.locator(".nav-item[data-view=settings]").click();
    await tab.locator("[data-action=import-backup]").click();
    await tab.locator("#modal [name=file]").setInputFiles(file);
    if (backupPassword)
      await tab.locator("#modal [name=backupPassword]").fill(backupPassword);
    await submit(tab);
    await tab.getByText("복원 내용 미리 확인", { exact: true }).waitFor();
  }
  async function preview(tab, mode, vault = false) {
    await tab.locator("#modal [name=mode]").selectOption(mode);
    if (vault) {
      await tab.locator("#modal [name=vaultPolicy]").selectOption("replace");
      await tab.locator("#modal [name=consent]").check();
    }
    await tab.locator("#modal [name=password]").fill(loginPassword);
    await submit(tab);
    await tab.getByText("복원 적용 확인", { exact: true }).waitFor();
  }
  async function apply(tab) {
    await submit(tab);
    await tab.waitForFunction(() => !document.querySelector("#modal").open);
    await saved(tab);
  }
  await page.locator(".nav-item[data-view=pages]").click();
  await page.locator("[data-action=new-page]").click();
  await page.locator("#page-title").fill("transfer-parent-fixture");
  await saved(page);
  const parent = (await state(page)).pages[0];
  const childPage = await page.evaluate(async (parent) => {
    const child = await request("/api/pages", {
      method: "POST",
      body: JSON.stringify({
        id: "transfer-child",
        space: parent.space,
        parent: parent.id,
        title: "transfer-child-fixture",
        body: "- [ ] restore task",
        content: {
          type: "doc",
          content: [
            {
              type: "taskList",
              content: [
                {
                  type: "taskItem",
                  attrs: { itemId: "transfer-stable-item", checked: false },
                  content: [
                    {
                      type: "paragraph",
                      content: [{ type: "text", text: "restore task" }],
                    },
                  ],
                },
              ],
            },
          ],
        },
      }),
    });
    await request("/api/tasks", {
      method: "POST",
      body: JSON.stringify({
        id: "transfer-task",
        page: child.id,
        sourceItem: "transfer-stable-item",
        description: "task transfer detail",
      }),
    });
    const event = await request("/api/events", {
      method: "POST",
      body: JSON.stringify({
        id: "transfer-event",
        page: child.id,
        title: "transfer recurrence",
        localStart: "2027-02-01T09:00",
        localEnd: "2027-02-01T10:00",
        frequency: "WEEKLY",
        count: 3,
      }),
    });
    await request("/api/events/" + event.id, {
      method: "PATCH",
      body: JSON.stringify({
        revision: event.revision,
        scope: "single",
        occurrence: "2027-02-08",
        title: "transferred exception",
      }),
    });
    await refreshWorkspace();
    openPage(parent.id);
    return child;
  }, parent);
  await page.evaluate(
    (child) =>
      editor.commands.setContent({
        type: "doc",
        content: [
          {
            type: "paragraph",
            content: [
              { type: "text", text: "transfer-parent-body-fixture " },
              {
                type: "text",
                text: "child link",
                marks: [
                  { type: "link", attrs: { href: "/?page=" + child.id } },
                ],
              },
            ],
          },
        ],
      }),
    childPage,
  );
  await saved(page);
  await openVault(page);
  await page.locator("[data-action=unlock-vault]").click();
  await page.locator("#modal [name=master]").fill(masterPassword);
  await submit(page);
  await page.locator("#vault-recovery-code").waitFor();
  await submit(page);
  await saved(page);
  await page.locator("[data-action=new-secret]").click();
  await page
    .locator("#modal [name=name]")
    .fill("transfer-private-account-fixture");
  await page
    .locator("#modal [name=secret]")
    .fill("transfer-private-secret-fixture");
  await submit(page);
  await saved(page);
  await page.locator(".nav-item[data-view=pages]").click();
  await page.locator("[data-action=page-info]").click();
  await page.locator("[data-action=link-vault-item]").click();
  await submit(page);
  await saved(page);
  const sourceState = await state(page),
    sourceCapsule = sourceState.vault;
  const jsonFile = await backup(page, "json"),
    zipFile = await backup(page, "bundle"),
    encryptedFile = await backup(page, "bundle", true);
  const jsonValue = JSON.parse(await fs.readFile(jsonFile, "utf8"));
  assert.equal(jsonValue.format, "DIMPage");
  assert.equal(jsonValue.data.pages.length, 2);
  assert.equal(jsonValue.data.vault, undefined);
  assert.equal(jsonValue.data.notifications, undefined);
  assert.equal(jsonValue.data.settings, undefined);
  const encryptedText = await fs.readFile(encryptedFile, "utf8"),
    encrypted = JSON.parse(encryptedText);
  assert.equal(encrypted.format, "DIMPageEncryptedBackup");
  assert.equal(encrypted.mediaType, "application/zip");
  for (const value of [
    "transfer-parent-body-fixture",
    "transfer-private-account-fixture",
    "transfer-private-secret-fixture",
  ])
    assert.equal(encryptedText.includes(value), false);
  assert.ok(
    (await fs.readFile(zipFile)).subarray(0, 2).equals(Buffer.from("PK")),
  );

  const second = await browser.newContext({
      viewport: { width: 1365, height: 1000 },
    }),
    target = await second.newPage();
  target.setDefaultTimeout(20000);
  target.on("pageerror", (error) => failures.push(safe(error.message)));
  const targetEmail = "target-" + email;
  await target.goto(base + "/register");
  await target.locator("#modal [name=termsAccepted]").check();
  await target.locator("#modal [name=privacyAccepted]").check();
  await target.locator("#modal [name=name]").fill("Target fixture");
  await target.locator("#modal [name=email]").fill(targetEmail);
  await target.locator("#modal [name=password]").fill(loginPassword);
  await target.locator("#modal [name=confirmation]").fill(loginPassword);
  await submit(target);
  await target.getByText("이메일을 확인해 주세요", { exact: true }).waitFor();
  await target.goto(await emailLink("verify", targetEmail));
  await submit(target);
  await target.getByText("DIMPage 로그인", { exact: true }).waitFor();
  await target.locator("#modal [name=email]").fill(targetEmail);
  await target.locator("#modal [name=password]").fill(loginPassword);
  await submit(target);
  await target.waitForFunction(() => !document.querySelector("#modal").open);
  await choose(target, zipFile);
  await preview(target, "copy");
  assert.equal(
    (await state(target)).pages.length,
    0,
    "Preview must not write pages",
  );
  // Commit reaches the server, but the first response is lost. Retry must return the same receipt.
  let lost = false;
  await target.route("**/api/imports/*/commit", async (route) => {
    if (!lost) {
      lost = true;
      const response = await route.fetch();
      assert.equal(response.status(), 200);
      await route.abort("failed");
    } else await route.continue();
  });
  await apply(target);
  await target.unroute("**/api/imports/*/commit");
  let restored = await state(target);
  assert.equal(restored.pages.length, 2);
  assert.equal(restored.tasks.length, 1);
  assert.equal(restored.events.length, 1);
  const targetParent = restored.pages.find(
      (p) => p.title === "transfer-parent-fixture",
    ),
    targetChild = restored.pages.find(
      (p) => p.title === "transfer-child-fixture",
    );
  assert.notEqual(targetParent.id, parent.id);
  assert.equal(targetChild.parent, targetParent.id);
  assert.equal(restored.tasks[0].page, targetChild.id);
  assert.equal(
    restored.events[0].exceptions["2027-02-08"].page,
    targetChild.id,
  );
  assert.ok(
    JSON.stringify(targetParent.content).includes("/?page=" + targetChild.id),
  );
  assert.deepEqual(targetParent.vaultRefs, []);
  const targetFile = await backup(target, "json");
  await choose(target, targetFile);
  await preview(target, "skip");
  await apply(target);
  assert.equal((await state(target)).pages.length, 2);
  const replacement = JSON.parse(await fs.readFile(targetFile, "utf8"));
  replacement.data.pages.find((p) => p.id === targetParent.id).title =
    "replacement fixture";
  const replacementFile = path.join(temporary, "replacement.json");
  await fs.writeFile(replacementFile, JSON.stringify(replacement));
  await choose(target, replacementFile);
  await preview(target, "replace");
  await apply(target);
  assert.equal(
    (await state(target)).pages.find((p) => p.id === targetParent.id).title,
    "replacement fixture",
  );
  await choose(target, jsonFile);
  await preview(target, "copy");
  await target.evaluate(async () => {
    const p = data.pages[0];
    await request("/api/pages/" + p.id, {
      method: "PATCH",
      body: JSON.stringify({
        revision: p.revision,
        title: "intervening change",
      }),
    });
  });
  await submit(target);
  await target
    .locator("#modal-error")
    .filter({ hasText: "새 미리보기" })
    .waitFor();
  assert.equal((await state(target)).pages.length, 2);
  await target.locator("#modal [data-action=close-modal]").first().click();
  await target.evaluate(async () => {
    await refreshWorkspace();
    shell();
  });
  await target.locator("[data-action=transfer-history]").click();
  await target.getByText("가져오기 · FAILED", { exact: true }).waitFor();
  await target.locator("#modal [data-action=close-modal]").first().click();
  await target.locator("[data-action=import-backup]").click();
  await target.locator("#modal [name=file]").setInputFiles(encryptedFile);
  await target
    .locator("#modal [name=backupPassword]")
    .fill("Wrong-backup-password-2026");
  await submit(target);
  await target.locator("#modal-error").filter({ hasText: "무결성" }).waitFor();
  await target
    .locator("#modal [name=backupPassword]")
    .fill("Backup-file-password-2026");
  await submit(target);
  await target.getByText("복원 내용 미리 확인", { exact: true }).waitFor();
  await preview(target, "copy", true);
  await apply(target);
  restored = await state(target);
  assert.equal(restored.pages.length, 4);
  assert.deepEqual(restored.vault, sourceCapsule);
  assert.equal(restored.tasks.length, 2);
  assert.equal(restored.events.length, 2);
  await openVault(target);
  await target.locator("[data-action=unlock-vault]").click();
  await target.locator("#modal [name=master]").fill(masterPassword);
  await submit(target);
  await target
    .getByText("transfer-private-account-fixture", { exact: true })
    .waitFor();
  await target.locator("[data-action=show-secret-0]").click();
  assert.equal(
    await target.locator("#modal [name=secret]").inputValue(),
    "transfer-private-secret-fixture",
  );
  await target.locator("#modal [data-action=close-modal]").first().click();
  // Recovery copy remains available when a server export cannot flush a conflict.
  await target.evaluate(() => {
    conflict = true;
    data.pages[0].body += " unsaved recovery draft";
  });
  await target.evaluate(() => actions["export-local-draft"]());
  const recoveryDownload = target.waitForEvent("download");
  await submit(target);
  const draft = await recoveryDownload;
  const draftPath = path.join(temporary, "draft.json");
  await draft.saveAs(draftPath);
  const draftValue = JSON.parse(await fs.readFile(draftPath, "utf8"));
  assert.equal(draftValue.data.vault, undefined);
  assert.ok(
    draftValue.data.pages.some((p) =>
      p.body.includes("unsaved recovery draft"),
    ),
  );
  assert.equal(
    (await state(page)).pages.length,
    2,
    "Source account stays isolated",
  );
  assert.deepEqual((await state(page)).vault, sourceCapsule);
  // Cancelling a pending encryption must not produce a late file download.
  await page.locator(".nav-item[data-view=settings]").click();
  await page.locator("[data-action=export]").click();
  await page.locator("#modal [name=password]").fill(loginPassword);
  await page.locator("#backup-vault").check();
  await page
    .locator("#modal [name=backupPassword]")
    .fill("Backup-file-password-2026");
  await page
    .locator("#modal [name=backupConfirmation]")
    .fill("Backup-file-password-2026");
  await page.evaluate(() => {
    const encrypt = window.DIMBackup.encryptBackup;
    window.DIMBackup = {
      ...window.DIMBackup,
      encryptBackup: async (...args) => {
        const encrypted = await encrypt(...args);
        await new Promise((resolve) => (window.releaseBackup = resolve));
        try {
          return encrypted;
        } finally {
          window.backupFinished = true;
        }
      },
    };
  });
  let cancelledDownloads = 0;
  const onCancelledDownload = () => cancelledDownloads++;
  page.on("download", onCancelledDownload);
  await submit(page);
  await page.waitForFunction(() => !!window.releaseBackup);
  // Release the completed crypto in the same task as close(), before queued close events.
  await page.evaluate(() => {
    document.querySelector("#modal").close();
    window.releaseBackup();
  });
  await page.waitForFunction(() => window.backupFinished);
  await page.waitForTimeout(200);
  assert.equal(cancelledDownloads, 0);
  page.off("download", onCancelledDownload);
  await target.evaluate(() => {
    conflict = false;
    actions["import-backup"]();
    endLocalSession();
  });
  assert.equal(await target.locator("#modal").evaluate((el) => el.open), false);
  assert.deepEqual(failures, []);
  console.log(
    "PASS browser data transfer: JSON/Markdown ZIP, encrypted vault backup, different-account restore, dry-run preview, tree/link/task/recurrence preservation, copy/skip/replace, commit response-loss retry, stale failure history, wrong password, vault decryption and local draft recovery",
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
