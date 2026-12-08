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
let child = spawn(
  java,
  [
    "-jar",
    path.join(root, "build/libs/DIMPage-0.1.0.jar"),
    "--server.port=0",
    "--dimpage.reminders.poll-ms=1000",
    "--dimpage.reminders.initial-delay-ms=1000",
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
  const calendarToday = await page.evaluate(() => today());
  const day = (n) => {
    const value = new Date(calendarToday + "T00:00:00Z");
    value.setUTCDate(value.getUTCDate() + n);
    return value.toISOString().slice(0, 10);
  };
  await page.locator(".nav-item[data-view=pages]").click();
  await page.locator("[data-action=onboarding-page]").click();
  await page.locator("#page-title").fill("일정 원본 문서");
  await page.locator(".tiptap").fill("알림에 노출하지 않는 비공개 본문");
  await saved(page);
  let workspace = await state();
  const pageId = workspace.data.pages[0].id;
  await page.locator("[data-action=new-task]").click();
  await page.locator("#modal [name=title]").fill("달력의 업무 마감");
  await page.locator("#modal [name=due]").fill(day(0));
  await completeSubmit();
  await page.locator(".nav-item[data-view=calendar]").click();
  await page
    .locator(".calendar-task")
    .filter({ hasText: "달력의 업무 마감" })
    .waitFor();
  await page.locator("[data-action=new-event]").click();
  await page.locator("#modal [name=title]").fill("세 번 반복 일정");
  await page.locator("#modal [name=timezone]").selectOption("UTC");
  await page.locator("#modal [name=localStart]").fill(day(1) + "T09:00:00");
  await page.locator("#modal [name=localEnd]").fill(day(1) + "T10:00:00");
  await page.locator("#modal [name=frequency]").selectOption("DAILY");
  await page.locator("#modal [name=count]").fill("3");
  await page.locator("#modal [name=remindMinutes]").selectOption("-1");
  await completeSubmit();
  workspace = await state();
  const event = workspace.data.events[0];
  await page.locator(`[data-event="${event.id}"]`).first().waitFor();
  assert.equal(await page.locator(`[data-event="${event.id}"]`).count(), 3);
  await page.locator(`[data-event="${event.id}"]`).first().click();
  assert.equal(
    await page.locator("#modal [name=scope]").inputValue(),
    "single",
  );
  await page.locator("#modal [name=title]").fill("한 번만 변경");
  await page.locator("#modal [name=localStart]").fill(day(1) + "T11:00:00");
  await page.locator("#modal [name=localEnd]").fill(day(1) + "T12:00:00");
  await completeSubmit();
  await page
    .locator(`[data-event="${event.id}"][data-occurrence="${day(1)}"]`)
    .filter({ hasText: "한 번만 변경" })
    .waitFor();
  await page
    .locator(`[data-event="${event.id}"][data-occurrence="${day(2)}"]`)
    .click();
  await page.locator("#modal [data-action^=delete-event-]").click();
  await page.waitForFunction(() => !document.querySelector("#modal").open);
  await page.waitForFunction(
    (id) => document.querySelectorAll(`[data-event="${id}"]`).length === 2,
    event.id,
  );
  await page.locator("[data-cal-mode=week]").click();
  await page.waitForFunction(
    () => document.querySelectorAll(".calendar-cell").length === 7,
  );
  await page.locator("[data-cal-mode=day]").click();
  await page.waitForFunction(
    () => document.querySelectorAll(".calendar-cell").length === 1,
  );
  await page.locator("[data-action=next-month]").click();
  await page.locator("#calendar-zone").selectOption("America/New_York");
  await page
    .locator(`[data-event="${event.id}"]`)
    .filter({ hasText: "한 번만 변경" })
    .waitFor();
  await page.locator("[data-action=new-event]").click();
  await page.locator("#modal [name=title]").fill("이틀 종일 일정");
  await page.locator("#modal [name=allDay]").check();
  await page
    .locator("#modal [name=timezone]")
    .selectOption("Pacific/Kiritimati");
  await page.locator("#modal [name=startDate]").fill(day(1));
  await page.locator("#modal [name=endDate]").fill(day(3));
  await page.locator("#modal [name=remindMinutes]").selectOption("-1");
  await completeSubmit();
  await page
    .locator(".calendar-event")
    .filter({ hasText: "종일 이틀 종일 일정" })
    .waitFor();
  await page.locator("[data-action=next-month]").click();
  await page
    .locator(".calendar-event")
    .filter({ hasText: "이틀 종일 일정" })
    .waitFor();
  await page.locator("[data-action=next-month]").click();
  await page.waitForFunction(
    () =>
      !Array.from(document.querySelectorAll(".calendar-event")).some((e) =>
        e.textContent.includes("이틀 종일 일정"),
      ),
  );
  // Calendar CAS retains the losing form in a second authenticated window.
  await page.locator("[data-cal-mode=month]").click();
  await page.locator("[data-action=today-month]").click();
  await page.locator(`[data-event="${event.id}"]`).first().waitFor();
  const occurrence = await page
    .locator(`[data-event="${event.id}"]`)
    .first()
    .getAttribute("data-occurrence");
  const second = await first.newPage();
  second.setDefaultTimeout(20000);
  await second.goto(base);
  await second.locator(".nav-item[data-view=calendar]").click();
  await second
    .locator(`[data-event="${event.id}"][data-occurrence="${occurrence}"]`)
    .waitFor();
  await page
    .locator(`[data-event="${event.id}"][data-occurrence="${occurrence}"]`)
    .click();
  await second
    .locator(`[data-event="${event.id}"][data-occurrence="${occurrence}"]`)
    .click();
  await page.locator("#modal [name=title]").fill("먼저 저장한 발생");
  await second.locator("#modal [name=title]").fill("보존할 일정 초안");
  await completeSubmit();
  await submit(second);
  await second.locator("#modal-error").filter({ hasText: "변경" }).waitFor();
  assert.equal(
    await second.locator("#modal [name=title]").inputValue(),
    "보존할 일정 초안",
  );
  await second.close();
  await page.bringToFront();
  // The real scheduled server worker delivers this reminder; no test-only delivery API.
  await page.locator("[data-action=new-event]").click();
  const start = new Date(Date.now() + 30000),
    end = new Date(start.getTime() + 1800000);
  await page.locator("#modal [name=title]").fill("비공개 실제 예약 일정");
  await page.locator("#modal [name=timezone]").selectOption("UTC");
  await page
    .locator("#modal [name=localStart]")
    .fill(start.toISOString().slice(0, 19));
  await page
    .locator("#modal [name=localEnd]")
    .fill(end.toISOString().slice(0, 19));
  await page.locator("#modal [name=remindMinutes]").selectOption("0");
  await completeSubmit();
  workspace = await state();
  const alarm = workspace.data.events.find(
    (e) => e.title === "비공개 실제 예약 일정",
  );
  let jobs = await (await page.request.get(base + "/api/reminders")).json();
  assert.ok(jobs.some((j) => j.resource === alarm.id && j.state === "PENDING"));
  // Restart the owned app with the same H2 file before delivery.
  const launchArguments = child.spawnargs.slice(1);
  const previousChild = child;
  previousChild.kill("SIGTERM");
  await new Promise((resolve, reject) => {
    const timeout = setTimeout(
      () => reject(new Error("Owned server shutdown timed out")),
      10000,
    );
    previousChild.once("exit", () => {
      clearTimeout(timeout);
      resolve();
    });
  });
  child = spawn(java, launchArguments, {
    cwd: root,
    stdio: ["ignore", "pipe", "pipe"],
  });
  base = await new Promise((resolve, reject) => {
    const timeout = setTimeout(
      () => reject(new Error("Owned server restart timed out")),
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
    child.once("exit", () => {
      clearTimeout(timeout);
      reject(new Error("Owned server exited during restart"));
    });
  });
  await login(page, loginPassword);
  const persistedJobs = await (
    await page.request.get(base + "/api/reminders")
  ).json();
  assert.equal(
    persistedJobs.find((j) => j.resource === alarm.id).id,
    jobs.find((j) => j.resource === alarm.id).id,
  );
  await page.locator(".notification-button[data-view=notifications]").click();
  await page
    .getByText("일정 알림", { exact: true })
    .waitFor({ timeout: 65000 });
  let notes = await (
    await page.request.get(base + "/api/notifications")
  ).json();
  const note = notes.find((n) => n.event === alarm.id);
  assert.ok(note);
  assert.equal(note.title, "일정 알림");
  assert.ok(
    !JSON.stringify(notes).includes("알림에 노출하지 않는 비공개 본문"),
  );
  await page.locator(`[data-notification="${note.id}"]`).click();
  await page.locator("#page-title").waitFor();
  notes = await (await page.request.get(base + "/api/notifications")).json();
  assert.equal(notes.find((n) => n.id === note.id).read, true);
  await page.locator(".notification-button[data-view=notifications]").click();
  await page.locator(`[data-snooze="${note.id}"]`).click();
  await completeSubmit();
  jobs = await (await page.request.get(base + "/api/reminders")).json();
  const snoozed = jobs.find((j) => j.snoozed && j.resource === alarm.id);
  assert.ok(snoozed);
  assert.equal(snoozed.state, "PENDING");
  await page.locator("[data-action=reminder-status]").click();
  await page.getByText("예약 알림 상태", { exact: true }).waitFor();
  await page.locator("#modal [data-action=close-modal]").first().click();
  await page.locator(".nav-item[data-view=calendar]").click();
  await page.locator(`[data-event="${alarm.id}"]`).first().waitFor();
  await page.locator(`[data-event="${alarm.id}"]`).first().click();
  await page.locator("#modal [data-action^=delete-event-]").click();
  await page.waitForFunction(() => !document.querySelector("#modal").open);
  jobs = await (await page.request.get(base + "/api/reminders")).json();
  assert.equal(jobs.find((j) => j.id === snoozed.id).state, "CANCELLED");
  await page.setViewportSize({ width: 390, height: 844 });
  for (const [layout, cells] of [
    ["month", 42],
    ["week", 7],
  ]) {
    await page.locator("[data-cal-mode=" + layout + "]").click();
    await page.waitForFunction(
      (count) => document.querySelectorAll(".calendar-cell").length === count,
      cells,
    );
    await page.waitForFunction(() => {
      const card = document.querySelector(".calendar-card");
      return card && card.scrollWidth > card.clientWidth;
    });
    assert.ok(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= innerWidth,
      ),
    );
    assert.ok(
      await page
        .locator(".calendar-card")
        .evaluate((card) => card.scrollWidth > card.clientWidth),
    );
  }
  await page.locator("[data-cal-mode=day]").click();
  await page.waitForFunction(
    () => document.querySelectorAll(".calendar-cell").length === 1,
  );
  assert.ok(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  );
  await page.locator("[data-action=new-event]").click();
  await page.locator("#modal [name=title]").fill("DST 오류 보존");
  await page.locator("#modal [name=timezone]").selectOption("America/New_York");
  await page.locator("#modal [name=localStart]").fill("2026-03-08T02:30:00");
  await page.locator("#modal [name=localEnd]").fill("2026-03-08T03:30:00");
  await submit(page);
  await page
    .locator("#modal-error")
    .filter({ hasText: "존재하지 않는" })
    .waitFor();
  assert.equal(
    await page.locator("#modal [name=title]").inputValue(),
    "DST 오류 보존",
  );
  await page.locator("#modal [data-action=close-modal]").first().click();
  await page.setViewportSize({ width: 1365, height: 1000 });
  await page.screenshot({ path: "/tmp/dimpage-calendar.png" });
  assert.deepEqual(failures, []);
  console.log(
    "PASS browser calendar: recurring CRUD, single occurrence edit/delete, day/week/month, task deadlines, all-day/timezones, same-series conflict draft, restart-persistent scheduled notification delivery, privacy/read/snooze/cancel, mobile and DST validation",
  );
} catch (error) {
  console.error(safe(error.stack));
  if (failures.length) console.error(failures.map(safe).join("\n"));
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
