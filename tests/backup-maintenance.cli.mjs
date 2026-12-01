import assert from "node:assert/strict";
import * as fs from "node:fs/promises";
import path from "node:path";
import os from "node:os";
import { execFileSync } from "node:child_process";
import { createHash } from "node:crypto";
const root = process.cwd(),
  temporary = await fs.mkdtemp(path.join(os.tmpdir(), "dimpage-backup-cli-"));
const java = process.env.JAVA_HOME
    ? path.join(process.env.JAVA_HOME, "bin/java")
    : "java",
  jar = path.join(root, "build/libs/DIMPage-0.1.0.jar");
function launch(main, args, ok = true) {
  let output,
    status = 0;
  try {
    output = execFileSync(
      java,
      [
        "-Dloader.main=com.dimpage." + main,
        "-Dloader.path=" + path.join(root, "build/classes/java/test"),
        "-cp",
        jar,
        "org.springframework.boot.loader.launch.PropertiesLauncher",
        ...args,
      ],
      {
        cwd: root,
        encoding: "utf8",
        timeout: 60000,
        stdio: ["ignore", "pipe", "pipe"],
        env: { ...process.env, DIMPAGE_MAINTENANCE_DB_PASSWORD: "" },
      },
    );
  } catch (error) {
    status = error.status || 1;
    output = String(error.stdout || "");
  }
  assert.equal(status === 0, ok, main + " " + args[0] + " exit status");
  assert.equal(output.includes("Tomcat started on port"), false);
  assert.equal(output.includes("Using generated security password"), false);
  return output;
}
function cli(command, options, ok = true) {
  const output = launch(
    "BackupMaintenance",
    [command, ...Object.entries(options).map(([k, v]) => "--" + k + "=" + v)],
    ok,
  );
  if (!ok) return;
  const result = output
    .split("\n")
    .find((s) => s.startsWith("DIMPAGE_RESULT="));
  assert.ok(result, "CLI receipt missing");
  assert.equal(output.includes("private fixture body"), false);
  assert.equal(output.includes("fixture-original"), false);
  return JSON.parse(result.slice("DIMPAGE_RESULT=".length));
}
const digest = (bytes) => createHash("sha256").update(bytes).digest("hex");
try {
  launch("BackupCliFixture", ["seed", temporary]);
  const key = path.join(temporary, "key"),
    store = path.join(temporary, "archives"),
    journal = path.join(temporary, "ledger");
  cli("keygen", { "key-file": key });
  cli("init", { store });
  cli("init", { store: journal });
  const source = path.join(temporary, "source.mv.db"),
    url =
      "jdbc:h2:file:" +
      path.join(temporary, "source") +
      ";MODE=MariaDB;DB_CLOSE_ON_EXIT=FALSE";
  const before = digest(await fs.readFile(source));
  const full = cli("backup", { store, "key-file": key, "database-url": url });
  assert.equal(
    digest(await fs.readFile(source)),
    before,
    "Read-only source changed",
  );
  assert.equal(full.kind, "FULL");
  launch("BackupCliFixture", ["request", temporary]);
  const afterRequest = digest(await fs.readFile(source));
  const ledger = cli("ledger", {
    store: journal,
    "key-file": key,
    "database-url": url,
  });
  assert.equal(
    digest(await fs.readFile(source)),
    afterRequest,
    "Ledger export changed source",
  );
  const receipt = cli("restore", {
    store,
    "key-file": key,
    archive: full.id,
    "ledger-store": journal,
    ledger: ledger.id,
    "target-dir": path.join(temporary, "restored"),
  });
  assert.equal(receipt.status, "ISOLATED_RESTORED");
  launch("BackupCliFixture", ["inspect", temporary]);
  const member = cli("restore", {
    store,
    "key-file": key,
    archive: full.id,
    "ledger-store": journal,
    ledger: ledger.id,
    "target-dir": path.join(temporary, "member-restored"),
    member: "11111111-1111-4111-8111-111111111111",
  });
  assert.equal(member.status, "ISOLATED_MEMBER_RESTORED");
  launch("BackupCliFixture", ["inspect-member", temporary]);
  launch("BackupCliFixture", ["source-check", temporary]);
  cli(
    "restore",
    {
      store,
      "key-file": key,
      archive: full.id,
      "ledger-store": journal,
      ledger: ledger.id,
      "target-dir": path.join(temporary, "restored"),
    },
    false,
  );
  const verified = cli("verify", { store, "key-file": key, archive: full.id });
  assert.equal(verified.status, "VERIFIED");
  const plan = cli("prune", { store, "key-file": key });
  assert.deepEqual(plan.candidates, []);
  cli(
    "prune",
    { store, "key-file": key, apply: "true", "plan-digest": "changed" },
    false,
  );
  assert.ok(await fs.stat(path.join(store, full.id + ".dimbak")));
  console.log(
    "PASS backup CLI: isolated fixture, key/store creation, read-only full/ledger export, authenticated full/member restore/tree/pending deletion/password reset, foreign member exclusion, existing target rejection, no web server, verify/prune plan guard",
  );
} finally {
  await fs.rm(temporary, { recursive: true, force: true });
}
