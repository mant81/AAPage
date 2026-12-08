import assert from "node:assert/strict";
import * as fs from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { createHash } from "node:crypto";
import { execFileSync, spawn } from "node:child_process";
const root = process.cwd();
const temporary = await fs.mkdtemp(
  path.join(os.tmpdir(), "dimpage-backup-cli-checkpoint-"),
);
const java = process.env.JAVA_HOME
  ? path.join(process.env.JAVA_HOME, "bin/java")
  : "java";
const script = path.join(root, "scripts/DevelopmentCheckpoint.java");
const jar = path.join(root, "build/libs/DIMPage-0.1.0.jar");
const database = path.join(temporary, "source.mv.db");
const target = path.join(temporary, "checkpoint");
const hash = async (p) =>
  createHash("sha256")
    .update(await fs.readFile(p))
    .digest("hex");
function cli(args, expected = "READY", success = true) {
  let result,
    code = 0;
  try {
    result = execFileSync(java, [script, ...args], {
      encoding: "utf8",
      timeout: 30000,
      stdio: ["ignore", "pipe", "pipe"],
    });
  } catch (error) {
    code = error.status || 1;
    result = String(error.stdout || "") + String(error.stderr || "");
  }
  assert.equal(code === 0, success, result);
  assert.match(
    result,
    new RegExp("DIMPAGE_CHECKPOINT" + (success ? "=" : "_ERROR=") + expected),
  );
  assert.equal(result.includes("private fixture"), false);
  assert.equal(result.includes("fixture-original"), false);
  return result;
}
const create = (directory = target, executable = jar, db = database) => [
  "--jar=" + executable,
  "--database=" + db,
  "--directory=" + directory,
];
let child;
try {
  execFileSync(
    java,
    [
      "-Dloader.main=com.dimpage.BackupCliFixture",
      "-Dloader.path=" + path.join(root, "build/classes/java/test"),
      "-cp",
      jar,
      "org.springframework.boot.loader.launch.PropertiesLauncher",
      "seed",
      temporary,
    ],
    { encoding: "utf8", timeout: 30000, stdio: ["ignore", "pipe", "pipe"] },
  );
  const databaseBefore = await hash(database),
    jarBefore = await hash(jar);
  cli(create());
  cli(["--verify=" + target], "VERIFIED");
  assert.match(
    execFileSync(
      "bash",
      ["scripts/development-checkpoint.sh", "--verify=" + target],
      { encoding: "utf8", stdio: ["ignore", "pipe", "pipe"] },
    ),
    /DIMPAGE_CHECKPOINT=VERIFIED/,
  );
  assert.equal(await hash(path.join(target, "dimpage.mv.db")), databaseBefore);
  assert.equal(await hash(path.join(target, "DIMPage.jar")), jarBefore);
  assert.equal(await hash(database), databaseBefore);
  assert.equal(await hash(jar), jarBefore);
  assert.equal((await fs.stat(target)).mode & 0o777, 0o700);
  for (const name of ["DIMPage.jar", "dimpage.mv.db", "manifest.properties"])
    assert.equal((await fs.stat(path.join(target, name))).mode & 0o777, 0o600);
  cli(create(), "TARGET_EXISTS", false);
  assert.equal(await hash(path.join(target, "dimpage.mv.db")), databaseBefore);
  const manifestPath = path.join(target, "manifest.properties"),
    manifest = await fs.readFile(manifestPath);
  await fs.writeFile(path.join(target, "DIMPage.jar"), "tampered");
  cli(["--verify=" + target], "DIGEST_MISMATCH", false);
  await fs.copyFile(jar, path.join(target, "DIMPage.jar"));
  await fs.chmod(path.join(target, "DIMPage.jar"), 0o600);
  await fs.appendFile(path.join(target, "dimpage.mv.db"), "tampered");
  cli(["--verify=" + target], "DIGEST_MISMATCH", false);
  await fs.copyFile(database, path.join(target, "dimpage.mv.db"));
  await fs.chmod(path.join(target, "dimpage.mv.db"), 0o600);
  await fs.writeFile(
    manifestPath,
    manifest.toString().replace("status=READY", "status=INCOMPLETE"),
  );
  cli(["--verify=" + target], "INVALID_MANIFEST", false);
  await fs.writeFile(manifestPath, manifest);
  await fs.chmod(manifestPath, 0o644);
  cli(["--verify=" + target], "UNSAFE_PERMISSIONS", false);
  await fs.chmod(manifestPath, 0o600);
  await fs.chmod(target, 0o755);
  cli(["--verify=" + target], "UNSAFE_PERMISSIONS", false);
  await fs.chmod(target, 0o700);
  await fs.unlink(manifestPath);
  cli(["--verify=" + target], "CHECKPOINT_FAILED", false);
  await fs.writeFile(manifestPath, manifest, { mode: 0o600 });
  await fs.symlink(database, path.join(temporary, "linked.mv.db"));
  cli(
    create(
      path.join(temporary, "linked-result"),
      jar,
      path.join(temporary, "linked.mv.db"),
    ),
    "SYMLINK_NOT_ALLOWED",
    false,
  );
  await fs.symlink(temporary, path.join(temporary, "linked-parent"));
  cli(
    create(path.join(temporary, "linked-parent/result")),
    "SYMLINK_NOT_ALLOWED",
    false,
  );
  const invalidJar = path.join(temporary, "invalid.jar");
  await fs.writeFile(invalidJar, "not a jar");
  cli(
    create(path.join(temporary, "invalid-result"), invalidJar),
    "CHECKPOINT_FAILED",
    false,
  );
  cli(
    create(
      path.join(temporary, "missing-result"),
      jar,
      path.join(temporary, "missing.mv.db"),
    ),
    "CHECKPOINT_FAILED",
    false,
  );
  cli(["--unknown=value"], "INVALID_ARGUMENTS", false);
  cli(["--verify=" + target, "--verify=" + target], "INVALID_ARGUMENTS", false);
  cli(["--verify=" + target], "VERIFIED");
  const appArgs = [
    "-jar",
    jar,
    "--spring.profiles.active=dev",
    "--server.port=0",
    "--server.address=127.0.0.1",
    "--dimpage.scheduling.enabled=false",
    "--dimpage.mail.mode=file",
    "--dimpage.mail.directory=" + path.join(temporary, "outbox"),
    "--spring.datasource.url=jdbc:h2:file:" +
      database.slice(0, -6) +
      ";MODE=MariaDB;DB_CLOSE_ON_EXIT=FALSE",
  ];
  child = spawn(java, appArgs, { stdio: ["ignore", "pipe", "pipe"] });
  child.stderr.on("data", () => {});
  const base = await new Promise((resolve, reject) => {
    const timeout = setTimeout(
      () => reject(Error("Fixture startup timeout")),
      30000,
    );
    child.stdout.on("data", (data) => {
      const m = data.toString().match(/Tomcat started on port (\d+)/);
      if (m) {
        clearTimeout(timeout);
        resolve("http://127.0.0.1:" + m[1]);
      }
    });
    child.once("exit", () => {
      clearTimeout(timeout);
      reject(Error("Fixture startup failed"));
    });
  });
  assert.equal((await fetch(base + "/health/ready")).status, 200);
  const refused = path.join(temporary, "running-result");
  cli(create(refused), "SOURCE_IN_USE", false);
  await assert.rejects(fs.stat(refused), { code: "ENOENT" });
  assert.equal(await hash(jar), jarBefore);
  const stopped = new Promise((resolve) => child.once("exit", resolve));
  child.kill("SIGTERM");
  await stopped;
  child = null;
  const afterShutdown = await hash(database);
  cli(create(path.join(temporary, "after-stop")));
  assert.equal(await hash(database), afterShutdown);
  assert.equal(
    await hash(path.join(temporary, "after-stop/dimpage.mv.db")),
    afterShutdown,
  );
  console.log(
    "PASS development checkpoint: closed H2/executable pair, unchanged source bytes, 0700/0600, repeat verification, existing target/symlink/missing/invalid/tampered/incomplete/unsafe permissions/arguments refused, live H2 lock blocks publication, graceful stop permits snapshot; no development DB/keys used",
  );
} finally {
  if (child && child.exitCode === null) {
    const stopped = new Promise((resolve) => child.once("exit", resolve));
    child.kill("SIGTERM");
    await stopped;
  }
  await fs.rm(temporary, { recursive: true, force: true });
}
