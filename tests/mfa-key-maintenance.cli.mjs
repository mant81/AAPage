import assert from "node:assert/strict";
import * as fs from "node:fs/promises";
import path from "node:path";
import os from "node:os";
import { execFileSync } from "node:child_process";

const root = await fs.mkdtemp(path.join(os.tmpdir(), "dimpage-mfa-key-cli-")),
  java = process.env.JAVA_HOME
    ? path.join(process.env.JAVA_HOME, "bin/java")
    : "java";
function run(main, args, success = true) {
  let output;
  try {
    output = execFileSync(
      java,
      [
        "-Dloader.main=com.dimpage." + main,
        "-Dloader.path=" + path.resolve("build/classes/java/test"),
        "-cp",
        path.resolve("build/libs/DIMPage-0.1.0.jar"),
        "org.springframework.boot.loader.launch.PropertiesLauncher",
        ...args,
      ],
      { encoding: "utf8", stdio: ["ignore", "pipe", "pipe"], timeout: 60000 },
    );
  } catch (error) {
    if (success) throw error;
    return;
  }
  assert.ok(success, "Expected maintenance refusal");
  return output;
}
function rotate(kind, apply = false, success = true) {
  const output = run(
    "MfaKeyMaintenance",
    [
      `--kind=${kind}`,
      "--old-key-file=" + path.join(root, "old"),
      "--new-key-file=" + path.join(root, "new"),
      "--database-url=jdbc:h2:file:" +
        path.join(root, "db") +
        ";MODE=MariaDB;DB_CLOSE_ON_EXIT=FALSE",
      ...(apply ? ["--apply=true"] : []),
    ],
    success,
  );
  if (!success) return;
  assert.ok(!output.includes("Tomcat started"));
  const line = output.split("\n").find((s) => s.startsWith("DIMPAGE_RESULT="));
  assert.ok(line);
  return JSON.parse(line.slice("DIMPAGE_RESULT=".length));
}
try {
  run("MfaKeyCliFixture", ["seed", root]);
  const dry = rotate("admin");
  assert.equal(dry.applied, false);
  assert.equal(dry.rows, 1);
  assert.equal(dry.affectedAccounts, 1);
  run("MfaKeyCliFixture", ["inspect-old", root]);
  assert.equal(rotate("admin", true).applied, true);
  assert.equal(rotate("member", true).rows, 1);
  run("MfaKeyCliFixture", ["inspect", root]);
  rotate("admin", true, false);
  console.log(
    "PASS MFA key CLI: private synthetic files, no web/scheduler, dry validation, atomic admin/member re-encryption, seed preservation/session invalidation, old-key refusal, no implicit runtime key binding",
  );
} finally {
  await fs.rm(root, { recursive: true, force: true });
}
