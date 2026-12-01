import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { request } from "playwright";

const suffix = `${process.pid}-${Date.now()}`,
  name = `dimpage-drill-${suffix}`,
  broken = name + "-broken",
  volume = name + "-data",
  image = `dimpage-drill:${suffix}`;
const env = { ...process.env };
for (const key of [
  "DOCKER_HOST",
  "DOCKER_CONTEXT",
  "DOCKER_TLS",
  "DOCKER_TLS_VERIFY",
  "DOCKER_CERT_PATH",
])
  delete env[key];
function docker(args, timeout = 60000) {
  return execFileSync(
    "docker",
    ["--host=unix:///var/run/docker.sock", ...args],
    { env, encoding: "utf8", stdio: ["ignore", "pipe", "pipe"], timeout },
  ).trim();
}
let client;
try {
  docker(["build", "-f", "docs/06_iac/Dockerfile", "-t", image, "."], 180000);
  docker([
    "volume",
    "create",
    "--label",
    "com.dimpage.task=release-drill",
    volume,
  ]);
  const options = [
    "--label",
    "com.dimpage.task=release-drill",
    "--read-only",
    "--cap-drop=ALL",
    "--security-opt=no-new-privileges:true",
    "--memory=1g",
    "--cpus=2",
    "--tmpfs",
    "/tmp:rw,noexec,nosuid,size=64m",
    "--mount",
    `type=volume,source=${volume},target=/var/lib/dimpage`,
    "-p",
    "127.0.0.1::3000",
    "-e",
    "JAVA_TOOL_OPTIONS=-Xmx512m",
  ];
  docker(["run", "-d", "--name", name, ...options, image]);
  let base;
  client = await request.newContext();
  let csrf;
  async function ready() {
    const port = docker(["port", name, "3000/tcp"]).match(/:(\d+)$/)[1];
    base = "http://127.0.0.1:" + port;
    for (let i = 0; i < 60; i++) {
      try {
        const r = await client.get(base + "/health/ready", { timeout: 1000 });
        const good = r.status() === 200;
        await r.dispose();
        if (good) return;
      } catch {}
      await new Promise((r) => setTimeout(r, 500));
    }
    throw Error("Container readiness failed");
  }
  async function call(method, url, body, form = false) {
    if (!csrf) {
      const r = await client.get(base + "/api/csrf");
      csrf = await r.json();
      await r.dispose();
    }
    const r = await client.fetch(base + url, {
      method,
      headers: { [csrf.headerName]: csrf.token },
      ...(form ? { form: body } : { data: body }),
    });
    const status = r.status(),
      text = await r.text();
    await r.dispose();
    return { status, text, value: text ? JSON.parse(text) : null };
  }
  async function login(email, password) {
    csrf = null;
    assert.equal(
      (await call("POST", "/api/login", { username: email, password }, true))
        .status,
      200,
    );
    csrf = null;
  }
  await ready();
  assert.equal(
    docker([
      "inspect",
      "--format",
      "{{.Config.User}} {{.HostConfig.ReadonlyRootfs}}",
      name,
    ]),
    "10001:10001 true",
  );
  docker([
    "exec",
    name,
    "java",
    "-Xmx64m",
    "-Dloader.main=com.dimpage.HealthProbe",
    "-cp",
    "/opt/dimpage/DIMPage.jar",
    "org.springframework.boot.loader.launch.PropertiesLauncher",
  ]);
  const email = `release-${suffix}@example.test`,
    password = "Release-fixture-password-2026";
  assert.equal(
    (
      await call("POST", "/api/register", {
        name: "release fixture",
        email,
        password,
        termsAccepted: "true",
        privacyAccepted: "true",
        legalVersion: "2026-12-01",
      })
    ).status,
    202,
  );
  let token;
  const files = docker([
    "exec",
    name,
    "find",
    "/var/lib/dimpage/mail-outbox",
    "-maxdepth",
    "1",
    "-type",
    "f",
    "-name",
    "*.eml",
  ]).split("\n");
  for (const file of files) {
    assert.match(file, /^\/var\/lib\/dimpage\/mail-outbox\/[0-9a-f-]+\.eml$/);
    const mail = docker(["exec", name, "cat", file]);
    if (mail.startsWith("To: " + email + "\n"))
      token = mail.match(/\?verify=([A-Za-z0-9_-]+)/)?.[1];
  }
  assert.ok(token);
  assert.equal((await call("POST", "/api/auth/verify", { token })).status, 200);
  await login(email, password);
  const spaces = (await call("GET", "/api/spaces")).value;
  const created = await call("POST", "/api/pages", {
    space: spaces[0].id,
    title: "release persistence",
    body: "fixture original body",
  });
  assert.equal(created.status, 200);
  const changed = await call("PATCH", "/api/pages/" + created.value.id, {
    revision: created.value.revision,
    title: "verified retained title",
  });
  assert.equal(changed.status, 200);
  docker(["restart", "-t", "10", name]);
  await ready();
  csrf = null;
  assert.equal(
    (await call("GET", "/api/pages/" + created.value.id)).status,
    401,
  );
  await login(email, password);
  assert.equal(
    (await call("GET", "/api/pages/" + created.value.id)).value.title,
    "verified retained title",
  );
  // A failed configuration deployment never becomes ready; return to the known configuration/image.
  docker(["stop", "-t", "10", name]);
  docker([
    "run",
    "-d",
    "--name",
    broken,
    ...options,
    image,
    "--dimpage.backup.enabled=true",
  ]);
  for (
    let i = 0;
    i < 40 &&
    docker(["inspect", "--format", "{{.State.Status}}", broken]) === "running";
    i++
  )
    await new Promise((r) => setTimeout(r, 500));
  assert.equal(
    docker(["inspect", "--format", "{{.State.Status}}", broken]),
    "exited",
  );
  assert.notEqual(
    docker(["inspect", "--format", "{{.State.ExitCode}}", broken]),
    "0",
  );
  docker(["start", name]);
  await ready();
  await login(email, password);
  assert.equal(
    (await call("GET", "/api/pages/" + created.value.id)).value.title,
    "verified retained title",
  );
  console.log(
    "PASS deployment drill: pinned JRE image, nonroot/read-only/capability limits, readiness, real consent/signup/verification/login/save, volume persistence/session reset, failed configuration rollback and retained data; local dev/file H2 only",
  );
} catch (error) {
  for (const container of [name, broken])
    try {
      console.error(docker(["logs", "--tail", "35", container]));
    } catch {}
  throw error;
} finally {
  await client?.dispose();
  for (const container of [broken, name]) {
    try {
      docker(["rm", "-f", container]);
    } catch {}
  }
  try {
    docker(["volume", "rm", volume]);
  } catch {}
}
