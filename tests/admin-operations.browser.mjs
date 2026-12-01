import { chromium } from "playwright";
import { existsSync } from "node:fs";
import assert from "node:assert/strict";
import * as fs from "node:fs/promises";
import path from "node:path";
import os from "node:os";
import { spawn, execFileSync } from "node:child_process";
import { createHmac } from "node:crypto";
const root = process.cwd(),
  temp = await fs.mkdtemp(path.join(os.tmpdir(), "dimpage-admin-"));
const java = process.env.JAVA_HOME
    ? path.join(process.env.JAVA_HOME, "bin/java")
    : "java",
  password = "Browser-auth-password-2026";
let child, browser, base;
const errors = [];
async function stop() {
  if (child?.exitCode === null) {
    const exited = new Promise((r) => child.once("exit", r));
    child.kill("SIGTERM");
    await exited;
  }
}
async function start() {
  child = spawn(
    java,
    [
      "-jar",
      path.join(root, "build/libs/DIMPage-0.1.0.jar"),
      "--server.port=0",
      "--spring.profiles.active=dev",
      "--server.servlet.session.cookie.secure=false",
      "--dimpage.mail.mode=file",
      "--dimpage.mail.directory=" + path.join(temp, "outbox"),
      "--dimpage.base-url=https://dimpage.fixture.invalid",
      "--spring.datasource.url=jdbc:h2:file:" +
        path.join(temp, "db") +
        ";MODE=MariaDB;DB_CLOSE_ON_EXIT=FALSE",
    ],
    {
      env: {
        ...process.env,
        DIMPAGE_ADMIN_MFA_KEY: Buffer.from(
          "0123456789abcdef0123456789abcdef",
        ).toString("base64"),
      },
      stdio: ["ignore", "pipe", "pipe"],
    },
  );
  base = await new Promise((resolve, reject) => {
    const timer = setTimeout(
      () => reject(Error("Fixture startup timeout")),
      30000,
    );
    const inspect = (c) => {
      const m = c.toString().match(/Tomcat started on port (\d+)/);
      if (m) {
        clearTimeout(timer);
        resolve("http://127.0.0.1:" + m[1]);
      }
    };
    child.stdout.on("data", inspect);
    child.stderr.on("data", () => {});
    child.once("exit", () => {
      clearTimeout(timer);
      reject(Error("Fixture exited"));
    });
  });
}
async function submit(p) {
  await p.locator("#modal button[type=submit]").click();
}
async function register(p, email) {
  await p.goto(base + "/register");
  await p.locator("#modal [name=termsAccepted]").check();
  await p.locator("#modal [name=privacyAccepted]").check();
  for (const [name, value] of Object.entries({
    name: "운영 검증 회원",
    email,
    password,
    confirmation: password,
  }))
    await p.locator("#modal [name=" + name + "]").fill(value);
  await submit(p);
  await p.getByText("이메일을 확인해 주세요", { exact: true }).waitFor();
  let token;
  for (const f of await fs.readdir(path.join(temp, "outbox"))) {
    const m = await fs.readFile(path.join(temp, "outbox", f), "utf8");
    if (m.startsWith("To: " + email + "\n"))
      token = m.match(/\?verify=([A-Za-z0-9_-]+)/)?.[1];
  }
  assert.ok(token);
  await p.goto(base + "/?verify=" + token);
  await submit(p);
  await p.getByText("DIMPage 로그인", { exact: true }).waitFor();
  await login(p, email);
}
async function login(p, email) {
  await p.goto(base + "/login");
  await p.locator("#modal [name=email]").fill(email);
  await p.locator("#modal [name=password]").fill(password);
  await submit(p);
  await p.waitForFunction(() => !document.querySelector("#modal").open);
}
function otp(seed) {
  const alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
  let bits = "";
  for (const c of seed)
    bits += alphabet.indexOf(c).toString(2).padStart(5, "0");
  const key = Buffer.from(bits.match(/.{8}/g).map((x) => parseInt(x, 2)));
  const counter = Buffer.alloc(8);
  counter.writeBigUInt64BE(BigInt(Math.floor(Date.now() / 30000)));
  const hash = createHmac("sha1", key).update(counter).digest(),
    offset = hash[19] & 15;
  return String((hash.readUInt32BE(offset) & 0x7fffffff) % 1000000).padStart(
    6,
    "0",
  );
}
try {
  await start();
  browser = await chromium.launch({
    headless: true,
    executablePath:
      process.env.DIMPAGE_BROWSER_EXECUTABLE ||
      ["/usr/bin/chromium", "/usr/bin/google-chrome"].find(existsSync),
    args: ["--no-sandbox"],
  });
  let context = await browser.newContext();
  let page = await context.newPage();
  page.on("pageerror", (e) => errors.push(e.message));
  const email = "admin-browser@example.test";
  await register(page, email);
  assert.equal(await page.locator("[data-view=admin]").count(), 0);
  assert.equal(
    (await context.request.get(base + "/api/admin/auth")).status(),
    403,
  );
  const me = await (await context.request.get(base + "/api/me")).json();
  const victimEmail = "admin-victim@example.test";
  const victimContext = await browser.newContext();
  await register(await victimContext.newPage(), victimEmail);
  await victimContext.close();
  await context.close();
  await stop();
  const cache = path.join(
    process.env.GRADLE_USER_HOME || path.join(os.homedir(), ".gradle"),
    "caches/modules-2/files-2.1/com.h2database/h2",
  );
  const jars = await fs.readdir(cache, { recursive: true });
  const h2 = path.join(
    cache,
    jars.find((f) => f.endsWith(".jar")),
  );
  assert.ok(h2);
  // Only this temporary database and verified synthetic fixture are provisioned.
  execFileSync(
    java,
    [
      "-cp",
      h2,
      "org.h2.tools.Shell",
      "-url",
      "jdbc:h2:file:" +
        path.join(temp, "db") +
        ";MODE=MariaDB;DB_CLOSE_ON_EXIT=FALSE",
      "-user",
      "sa",
      "-password",
      "",
      "-sql",
      "INSERT INTO dim_admin_roles(owner_id,created_ms) VALUES ('" +
        me.id +
        "',0); UPDATE dim_users SET session_version=session_version+1 WHERE id='" +
        me.id +
        "'",
    ],
    { stdio: "pipe" },
  );
  await start();
  context = await browser.newContext();
  page = await context.newPage();
  page.on("pageerror", (e) => errors.push(e.message));
  await login(page, email);
  await page.locator(".nav-item[data-view=admin]").click();
  await page.locator("[data-action=admin-enroll]").click();
  await page.locator("#modal [name=password]").fill(password);
  await submit(page);
  await page.locator("#modal [name=seed]").waitFor();
  const seed = await page.locator("#modal [name=seed]").inputValue();
  await page.waitForFunction(() =>
    document.querySelector("#admin-qr img")?.src.startsWith("data:image/"),
  );
  await page.locator("#modal [name=code]").fill(otp(seed));
  await submit(page);
  await page.locator("#admin-recovery-codes").waitFor();
  const codes = (
    await page.locator("#admin-recovery-codes").inputValue()
  ).split("\n");
  assert.equal(codes.length, 10);
  await submit(page);
  await page.locator("[data-admin-panel=users]").waitFor();
  assert.equal(
    (await context.request.get(base + "/api/admin/overview")).status(),
    200,
  );
  assert.equal(
    (await (await context.request.get(base + "/api/admin/overview")).json())
      .backupStatus,
    "NOT_CONFIGURED",
  );
  await page.locator("[data-admin-panel=statistics]").click();
  await page.getByText("최근 7일 (UTC)", { exact: true }).waitFor();
  assert.equal(
    (await context.request.get(base + "/api/admin/statistics")).status(),
    200,
  );
  await page.locator("[data-admin-panel=users]").click();
  await page.locator("#admin-user-search").waitFor();
  await page.locator("#admin-user-search [name=q]").fill(email);
  await page.locator("#admin-user-search button[type=submit]").click();
  await page.getByText(email, { exact: true }).waitFor();
  assert.equal(await page.locator("[data-admin-user]").count(), 0);
  await page.locator("#admin-user-search [name=q]").fill(victimEmail);
  await page.locator("#admin-user-search button[type=submit]").click();
  await page.getByText(victimEmail, { exact: true }).waitFor();
  await page.locator("[data-admin-user]").click();
  await page.locator("#modal [name=password]").fill(password);
  await submit(page);
  await page.waitForFunction(() => !document.querySelector("#modal").open);
  await page.getByText("SUSPENDED", { exact: true }).waitFor();
  await page.locator("[data-admin-user]").click();
  await page.locator("#modal [name=password]").fill(password);
  await submit(page);
  await page.waitForFunction(() => !document.querySelector("#modal").open);
  await page.getByText("ACTIVE", { exact: true }).waitFor();
  await page.locator("[data-admin-panel=audit]").click();
  await page.getByText("인증앱 등록 확인", { exact: true }).waitFor();
  await page.locator("[data-action=admin-lock]").click();
  await page.locator("[data-action=admin-verify]").waitFor();
  assert.equal(
    (await context.request.get(base + "/api/admin/overview")).status(),
    403,
  );
  assert.equal((await context.request.get(base + "/api/me")).status(), 200);
  await page.locator("[data-action=admin-verify]").click();
  await page.locator("#modal [name=password]").fill(password);
  await page.locator("#admin-factor").selectOption("recovery");
  await page.locator("#modal [name=recovery]").fill(codes[0]);
  await submit(page);
  await page.waitForFunction(() => !document.querySelector("#modal").open);
  assert.equal(
    (await context.request.get(base + "/api/admin/overview")).status(),
    200,
  );
  await page.goto(base + "/admin");
  await page.locator(".nav-item.active[data-view=admin]").waitFor();
  await page.locator("[data-admin-panel=overview]").waitFor();
  assert.deepEqual(errors, []);
  console.log(
    "PASS admin browser: member denial, fixture role, local QR, MFA, one-time recovery display, user search, suspension/reactivation, audit, step-down and recovery step-up",
  );
} finally {
  await browser?.close();
  await stop();
  await fs.rm(temp, { recursive: true, force: true });
}
