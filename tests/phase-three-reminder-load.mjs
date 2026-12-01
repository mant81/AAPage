import assert from "node:assert/strict";
import * as fs from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { spawn } from "node:child_process";

const java = process.env.JAVA_HOME
  ? path.join(process.env.JAVA_HOME, "bin/java")
  : "java";
for (const ratio of [1, 10, 100]) {
  const directory = await fs.mkdtemp(
    path.join(os.tmpdir(), "dimpage-reminder-load-"),
  );
  let child;
  try {
    console.log(`CHECK reminder load: 10000 synthetic users, ${ratio}% active`);
    child = spawn(
      java,
      [
        "-Xmx768m",
        "-Dloader.main=com.dimpage.ReminderLoadFixture",
        "-Dloader.path=" + path.join(process.cwd(), "build/classes/java/test"),
        "-cp",
        path.join(process.cwd(), "build/libs/DIMPage-0.1.0.jar"),
        "org.springframework.boot.loader.launch.PropertiesLauncher",
        directory,
        String(ratio),
      ],
      { stdio: ["ignore", "pipe", "pipe"] },
    );
    let log = "";
    child.stdout.on("data", (data) => {
      log = (log + data).slice(-65536);
    });
    child.stderr.on("data", (data) => {
      log = (log + data).slice(-65536);
    });
    const timer = setTimeout(() => child.kill("SIGTERM"), 300000);
    let code;
    try {
      code = await new Promise((resolve, reject) => {
        child.once("error", reject);
        child.once("exit", resolve);
      });
    } finally {
      clearTimeout(timer);
    }
    assert.equal(code, 0, log);
    const line = log
      .split("\n")
      .find((value) => value.startsWith("REMINDER_LOAD_RESULT="));
    assert.ok(line, "Missing load result");
    const result = JSON.parse(line.slice("REMINDER_LOAD_RESULT=".length));
    assert.equal(result.activePercent, ratio);
    assert.equal(result.delivered, ratio * 200 - 5);
    assert.equal(result.cancelled, 5);
    assert.equal(result.duplicateNotifications, 0);
    assert.equal(result.unexpectedRetries, 0);
    assert.ok(
      result.maxDeliveredPerPoll > 100,
      "Configured multi-batch drain was not exercised",
    );
    assert.ok(result.drainPolls <= Math.ceil((ratio * 200) / 10000));
    console.log(line);
  } finally {
    if (child && child.exitCode === null && child.signalCode === null) {
      const ended = new Promise((resolve) => child.once("exit", resolve));
      child.kill("SIGTERM");
      await ended;
    }
    await fs.rm(directory, { recursive: true, force: true });
  }
}
console.log(
  "PASS reminder load: 1/10/100% of 10000 users, real planning/delivery transactions, bounded batch drain, cancellation/privacy/idempotency; accelerated polling, in-app only",
);
