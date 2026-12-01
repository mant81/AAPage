import { createHmac } from "node:crypto";
import { chromium, firefox, webkit } from "playwright";
import { existsSync } from "node:fs";
import * as fs from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { spawn } from "node:child_process";
import assert from "node:assert/strict";
export async function fixture(
  name,
  properties = {},
  prepare = null,
  javaArgs = [],
  engine = "chromium",
) {
  if (!["chromium", "firefox", "webkit"].includes(engine))
    throw Error("Unsupported test browser engine");
  const temp = await fs.mkdtemp(
    path.join(os.tmpdir(), "dimpage-" + name + "-"),
  );
  if (prepare) {
    try {
      await prepare(temp);
    } catch (error) {
      await fs.rm(temp, { recursive: true, force: true });
      throw error;
    }
  }
  const java = process.env.JAVA_HOME
    ? path.join(process.env.JAVA_HOME, "bin/java")
    : "java";
  const child = spawn(
    java,
    [
      ...javaArgs,
      "-jar",
      path.join(process.cwd(), "build/libs/DIMPage-0.1.0.jar"),
      "--server.port=0",
      ...Object.entries(properties)
        .map(([key, value]) => "--" + key + "=" + value)
        .filter((value) => !value.startsWith("--spring.datasource.url=")),
      "--spring.profiles.active=dev",
      "--server.servlet.session.cookie.secure=false",
      "--dimpage.mail.mode=file",
      "--dimpage.mail.directory=" + path.join(temp, "outbox"),
      "--dimpage.base-url=https://dimpage.fixture.invalid",
      "--spring.datasource.url=" +
        (properties["spring.datasource.url"] ||
          "jdbc:h2:file:" +
            path.join(temp, "db") +
            ";MODE=MariaDB;DB_CLOSE_ON_EXIT=FALSE"),
    ],
    { stdio: ["ignore", "pipe", "pipe"] },
  );
  let browser;
  const password = "Browser-fixture-password-2026";
  async function close() {
    await browser?.close();
    if (child.exitCode === null) {
      const ended = new Promise((r) => child.once("exit", r));
      child.kill("SIGTERM");
      await ended;
    }
    await fs.rm(temp, { recursive: true, force: true });
  }
  try {
    const base = await new Promise((resolve, reject) => {
      const timeout = setTimeout(
        () => reject(Error("Fixture startup timeout")),
        30000,
      );
      child.stdout.on("data", (chunk) => {
        const port = chunk.toString().match(/Tomcat started on port (\d+)/);
        if (port) {
          clearTimeout(timeout);
          resolve("http://127.0.0.1:" + port[1]);
        }
      });
      child.stderr.on("data", () => {});
      child.once("exit", () => {
        clearTimeout(timeout);
        reject(Error("Fixture startup failed"));
      });
    });
    browser = await { chromium, firefox, webkit }[engine].launch({
      headless: true,
      executablePath:
        engine === "chromium"
          ? process.env.DIMPAGE_BROWSER_EXECUTABLE ||
            ["/usr/bin/chromium", "/usr/bin/google-chrome"].find(existsSync)
          : undefined,
      args: engine === "chromium" ? ["--no-sandbox"] : [],
    });
    async function account(page, email) {
      await page.goto(base + "/register");
      await page.locator("#modal [name=termsAccepted]").check();
      await page.locator("#modal [name=privacyAccepted]").check();
      for (const [name, value] of Object.entries({
        name: "검증 회원",
        email,
        password,
        confirmation: password,
      }))
        await page.locator("#modal [name=" + name + "]").fill(value);
      await submit(page);
      await page.getByText("이메일을 확인해 주세요", { exact: true }).waitFor();
      let token;
      for (const file of await fs.readdir(path.join(temp, "outbox"))) {
        const mail = await fs.readFile(path.join(temp, "outbox", file), "utf8");
        if (mail.startsWith("To: " + email + "\n"))
          token = mail.match(/\?verify=([A-Za-z0-9_-]+)/)?.[1];
      }
      assert.ok(token);
      await page.goto(base + "/?verify=" + token);
      await submit(page);
      await page.getByText("DIMPage 로그인", { exact: true }).waitFor();
      await login(page, email);
    }
    async function login(page, email) {
      await page.goto(base + "/login");
      await page.locator("#modal [name=email]").fill(email);
      await page.locator("#modal [name=password]").fill(password);
      await submit(page);
      await page.waitForFunction(
        () =>
          !document.querySelector("#modal").open ||
          document.querySelector("#modal-title")?.textContent ===
            "로그인 2단계 인증",
      );
    }
    return {
      base,
      browser,
      password,
      account,
      login,
      close,
      serverPid: child.pid,
    };
  } catch (e) {
    await close();
    throw e;
  }
}
export async function submit(page) {
  await page.locator("#modal button[type=submit]").click();
}

export function totp(seed) {
  const alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
  let bits = "";
  for (const c of seed)
    bits += alphabet.indexOf(c).toString(2).padStart(5, "0");
  const key = Buffer.from(bits.match(/.{8}/g).map((x) => parseInt(x, 2))),
    counter = Buffer.alloc(8);
  counter.writeBigUInt64BE(BigInt(Math.floor(Date.now() / 30000)));
  const hash = createHmac("sha1", key).update(counter).digest(),
    offset = hash[19] & 15;
  return String((hash.readUInt32BE(offset) & 0x7fffffff) % 1000000).padStart(
    6,
    "0",
  );
}
