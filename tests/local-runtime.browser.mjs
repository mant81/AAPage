import assert from "node:assert/strict";
import * as fs from "node:fs/promises";
import path from "node:path";
import os from "node:os";
import { execFileSync } from "node:child_process";
import { fixture } from "./browser-fixture.mjs";

const root = await fs.mkdtemp(
    path.join(os.tmpdir(), "dimpage-local-runtime-test-"),
  ),
  directory = path.join(root, "runtime");
let f;
try {
  const output = JSON.parse(
    execFileSync(
      process.execPath,
      ["scripts/init-local-runtime.mjs", "--directory=" + directory],
      { encoding: "utf8", stdio: ["ignore", "pipe", "pipe"] },
    ),
  );
  assert.equal(output.status, "LOCAL_RUNTIME_CREATED");
  for (const entry of await fs.readdir(path.join(directory, "config"))) {
    const stat = await fs.stat(path.join(directory, "config", entry));
    assert.equal(stat.mode & 0o077, 0);
    assert.ok(stat.size > 0);
  }
  const before = await fs.stat(
    path.join(directory, "config", "dimpage.admin.mfa-key"),
  );
  assert.throws(() =>
    execFileSync(
      process.execPath,
      ["scripts/init-local-runtime.mjs", "--directory=" + directory],
      { stdio: ["ignore", "pipe", "pipe"] },
    ),
  );
  assert.equal(
    (await fs.stat(path.join(directory, "config", "dimpage.admin.mfa-key")))
      .mtimeMs,
    before.mtimeMs,
  );
  f = await fixture("local-runtime", {
    "spring.config.import":
      "configtree:" + path.join(directory, "config") + "/",
    "dimpage.scheduling.enabled": "false",
    "dimpage.push.enabled": "false",
  });
  const page = await f.browser.newPage();
  await f.account(page, "configured-runtime@example.test");
  const mfa = await (await page.request.get(f.base + "/api/mfa")).json();
  assert.equal(mfa.keyConfigured, true);
  const push = await (
    await page.request.get(f.base + "/api/push/config")
  ).json();
  assert.equal(push.configured, true);
  assert.equal(
    (await page.request.get(f.base + "/api/admin/overview")).status(),
    403,
  );
  console.log(
    "PASS local runtime: private fresh keys/stores, no overwrite, config-tree loading, real member MFA and VAPID/storage readiness, no implicit operator privilege; synthetic namespace only",
  );
} finally {
  await f?.close();
  await fs.rm(root, { recursive: true, force: true });
}
