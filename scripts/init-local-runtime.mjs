import * as fs from "node:fs/promises";
import path from "node:path";
import { randomBytes, createECDH } from "node:crypto";
import { execFileSync } from "node:child_process";

// New local namespace only. Never reads, overwrites or rotates existing application keys.
if (process.argv.length !== 3 || !process.argv[2].startsWith("--directory="))
  throw Error("Use --directory=/new/private/path");
const target = path.resolve(process.argv[2].slice("--directory=".length));
if (
  target.startsWith(process.cwd() + path.sep) &&
  !target.startsWith(path.resolve("data") + path.sep)
)
  throw Error("Use ignored data/ or a private path outside the checkout");
if ((await fs.realpath(path.dirname(target))) !== path.dirname(target))
  throw Error("Real parent directory required");
await fs.mkdir(target, { mode: 0o700 });
for (const name of ["config", "keys"])
  await fs.mkdir(path.join(target, name), { mode: 0o700 });
async function config(name, value) {
  await fs.writeFile(path.join(target, "config", name), value, {
    mode: 0o600,
    flag: "wx",
  });
}
for (const name of [
  "dimpage.admin.mfa-key",
  "dimpage.member.mfa-key",
  "dimpage.push.storage-key",
]) {
  const value = randomBytes(32);
  try {
    await config(name, value.toString("base64"));
  } finally {
    value.fill(0);
  }
}
const vapid = createECDH("prime256v1");
vapid.generateKeys();
const secret = vapid.getPrivateKey();
try {
  await config("dimpage.push.private-key", secret.toString("base64url"));
  await config(
    "dimpage.push.public-key",
    vapid.getPublicKey().toString("base64url"),
  );
} finally {
  secret.fill(0);
}
await config("dimpage.push.subject", "mailto:mant@nate.com");
const java = process.env.JAVA_HOME
    ? path.join(process.env.JAVA_HOME, "bin/java")
    : "java",
  jar = path.resolve("build/libs/DIMPage-0.1.0.jar");
function maintenance(command, args) {
  execFileSync(
    java,
    [
      "-Dloader.main=com.dimpage.BackupMaintenance",
      "-cp",
      jar,
      "org.springframework.boot.loader.launch.PropertiesLauncher",
      command,
      ...Object.entries(args).map(([key, value]) => `--${key}=${value}`),
    ],
    { stdio: ["ignore", "pipe", "pipe"], timeout: 30000 },
  );
}
maintenance("keygen", { "key-file": path.join(target, "keys", "backup.key") });
for (const name of ["full", "ledger"])
  maintenance("init", { store: path.join(target, name) });
await config(
  "dimpage.backup.key-file",
  path.join(target, "keys", "backup.key"),
);
await config("dimpage.backup.full-store", path.join(target, "full"));
await config("dimpage.backup.ledger-store", path.join(target, "ledger"));
await config("dimpage.backup.enabled", "true");
await fs.writeFile(path.join(target, "READY"), "DIMPage local runtime\n", {
  mode: 0o600,
  flag: "wx",
});
console.log(
  JSON.stringify({
    status: "LOCAL_RUNTIME_CREATED",
    configDirectory: path.join(target, "config"),
    retentionDays: 35,
    independentOffsiteMedia: false,
  }),
);
