import { chromium } from "playwright";
import assert from "node:assert/strict";
import * as fs from "node:fs/promises";
import { existsSync } from "node:fs";
import path from "node:path";
import os from "node:os";
import { fileURLToPath } from "node:url";
import { spawn } from "node:child_process";

const root = fileURLToPath(new URL("../", import.meta.url));
const temporary = await fs.mkdtemp(path.join(os.tmpdir(), "dimpage-phase0-"));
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
  await page.clock.install();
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
  let state = await (await page.request.get(base + "/api/workspace")).json();
  assert.equal(state.data.spaces.length, 1);
  assert.equal(state.data.pages.length, 0);
  await page.locator(".nav-item[data-view=pages]").click();
  await page.locator("[data-action=new-page]").click();
  await page.locator("#page-title").fill("Phase 0 한글 문서");
  await page.locator(".tiptap").fill("한국어 본문과 페이지 저장");
  await page.locator('[data-format="표"]').click();
  await page.locator(".tiptap table").waitFor();
  await saved(page);
  await page.reload();
  await page.locator(".nav-item[data-view=pages]").click();
  await page.locator(".tiptap table").waitFor();
  assert.equal(
    await page.locator("#page-title").inputValue(),
    "Phase 0 한글 문서",
  );

  await openVault(page);
  await page.locator("[data-action=unlock-vault]").click();
  await page.locator("#modal [name=master]").fill(masterPassword);
  await submit(page);
  await page.locator("#vault-recovery-code").waitFor();
  const recovery = await page.locator("#vault-recovery-code").inputValue();
  assert.equal(
    recovery.length,
    43,
    "Recovery code must be displayed before acknowledgement",
  );
  await submit(page);
  await saved(page);
  await page.locator("[data-action=new-secret]").click();
  await page.locator("#modal [name=name]").fill("private-vault-fixture");
  await page.locator("#modal [name=username]").fill("private-user-fixture");
  await page.locator("#modal [name=secret]").fill("private-secret-fixture");
  await submit(page);
  await saved(page);
  state = await (await page.request.get(base + "/api/workspace")).json();
  assert.equal(state.data.vault.version, 2);
  for (const value of [
    "private-vault-fixture",
    "private-user-fixture",
    "private-secret-fixture",
    recovery,
  ])
    assert.ok(
      !JSON.stringify(state.data).includes(value),
      "Plain secret must stay outside server payload",
    );
  await page.locator("[data-action=lock-vault]").click();
  await page.locator("[data-action=recover-vault]").click();
  await page.locator("#modal [name=recovery]").fill(recovery);
  await page.locator("#modal [name=master]").fill(recoveredMaster);
  await page.locator("#modal [name=confirmation]").fill(recoveredMaster);
  await submit(page);
  await page.getByText("private-vault-fixture", { exact: true }).waitFor();
  await saved(page);
  await page.locator("[data-action=renew-recovery]").click();
  await page.locator("#modal [name=master]").fill(recoveredMaster);
  await submit(page);
  await page.locator("#vault-recovery-code").waitFor();
  const renewed = await page.locator("#vault-recovery-code").inputValue();
  assert.ok(renewed !== recovery, "Renewal must generate a new recovery code");
  await submit(page);
  await saved(page);

  await page.clock.fastForward(315000);
  await page.locator(".vault-locked").waitFor();
  await page.locator("[data-action=unlock-vault]").click();
  await page.locator("#modal [name=master]").fill(recoveredMaster);
  await page.evaluate(() => {
    const derive = crypto.subtle.deriveKey.bind(crypto.subtle);
    window.releaseDerivation = undefined;
    crypto.subtle.deriveKey = async (...args) => {
      await new Promise((resolve) => (window.releaseDerivation = resolve));
      return derive(...args);
    };
    window.restoreDerivation = () => {
      crypto.subtle.deriveKey = derive;
    };
  });
  await submit(page);
  await page.waitForFunction(
    () => typeof window.releaseDerivation === "function",
  );
  await page.evaluate(() => {
    Object.defineProperty(document, "hidden", {
      configurable: true,
      get: () => true,
    });
    document.dispatchEvent(new Event("visibilitychange"));
    window.releaseDerivation();
    window.restoreDerivation();
    delete document.hidden;
  });
  await page.waitForFunction(() =>
    document
      .querySelector("#modal-error")
      ?.textContent.includes("잠금 상태가 변경"),
  );
  await page.locator(".vault-locked").waitFor();
  assert.ok(!(await page.locator("#modal").evaluate((dialog) => dialog.open)));
  await page.locator("[data-action=unlock-vault]").click();
  await page.locator("#modal [name=master]").fill(recoveredMaster);
  await submit(page);
  await page.getByText("private-vault-fixture", { exact: true }).waitFor();
  await saved(page);
  const encryptedBefore = (
    await (await page.request.get(base + "/api/workspace")).json()
  ).data.vault.ciphertext;

  const second = await browser.newContext();
  const other = await second.newPage();
  other.on("pageerror", (error) => failures.push(safe(error.message)));
  await login(other, loginPassword);
  await page.locator(".profile").click();
  await submit(page);
  await page.goto(base + "/forgot-password");
  await page.locator("#modal [name=email]").fill(email);
  await submit(page);
  await page.getByText("비밀번호 재설정 메일 안내", { exact: true }).waitFor();
  const nextPassword = "Reset-login-password-2026";
  await page.goto(await emailLink("reset"));
  await page.locator("#modal [name=password]").fill(nextPassword);
  await page.locator("#modal [name=confirmation]").fill(nextPassword);
  await submit(page);
  await page.getByText("DIMPage 로그인", { exact: true }).waitFor();
  assert.equal(
    (await other.request.get(base + "/api/me")).status(),
    401,
    "Password reset must invalidate other device",
  );
  await login(page, nextPassword);
  const encryptedAfter = (
    await (await page.request.get(base + "/api/workspace")).json()
  ).data.vault.ciphertext;
  assert.ok(
    encryptedBefore === encryptedAfter,
    "Login password reset must preserve vault ciphertext",
  );
  await openVault(page);
  await page.locator("[data-action=unlock-vault]").click();
  await page.locator("#modal [name=master]").fill(recoveredMaster);
  await submit(page);
  await page.getByText("private-vault-fixture", { exact: true }).waitFor();
  await page.locator(".nav-item[data-view=settings]").click();
  await page.locator("[data-action=revoke-sessions]").click();
  await submit(page);
  await page.waitForFunction(() => !document.querySelector("#modal").open);
  assert.equal(
    (await page.request.get(base + "/api/me")).status(),
    401,
    "All-device logout must finish before succeeding",
  );
  assert.deepEqual(failures, []);
  console.log(
    "PASS browser Phase 0: registration, verification, workspace, document persistence, encrypted vault, recovery, renewal, idle/async locking, password reset, session revocation",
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
