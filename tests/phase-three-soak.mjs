import assert from "node:assert/strict";
import * as fs from "node:fs/promises";
import { readFileSync } from "node:fs";
import path from "node:path";
import { execFileSync, spawn } from "node:child_process";
import { request } from "playwright";
import { fixture } from "./browser-fixture.mjs";

const duration = Number(process.env.DIMPAGE_SOAK_SECONDS || 180);
assert.ok(Number.isInteger(duration) && duration >= 30 && duration <= 3600);
const suffix = `${process.pid}-${Date.now()}`,
  container = "dimpage-soak-" + suffix,
  database = "dimpage_soak_" + suffix.replaceAll("-", "");
const java = process.env.JAVA_HOME
  ? path.join(process.env.JAVA_HOME, "bin/java")
  : "java";
const env = { ...process.env };
for (const key of [
  "DOCKER_HOST",
  "DOCKER_CONTEXT",
  "DOCKER_TLS",
  "DOCKER_TLS_VERIFY",
  "DOCKER_CERT_PATH",
])
  delete env[key];
const dockerArgs = ["--host=unix:///var/run/docker.sock"];
function docker(args) {
  return execFileSync("docker", [...dockerArgs, ...args], {
    env,
    encoding: "utf8",
    stdio: ["ignore", "pipe", "pipe"],
    timeout: 60000,
  }).trim();
}
function sql(query) {
  return docker([
    "exec",
    container,
    "mariadb",
    "-uroot",
    "-pdimpage-soak-fixture",
    "-Nse",
    query,
    database,
  ]);
}
const clients = [];
let f, directory, sampler, progress;
try {
  docker([
    "run",
    "--rm",
    "-d",
    "--name",
    container,
    "--label",
    "com.dimpage.task=soak",
    "--memory=1g",
    "--cpus=2",
    "-e",
    "MARIADB_ROOT_PASSWORD=dimpage-soak-fixture",
    "-e",
    "MARIADB_ROOT_HOST=%",
    "-p",
    "127.0.0.1::3306",
    "mariadb@sha256:a8992b5e5404d11e03c54a31d0c1bdea3fd116d283aa6d1a627551f29045309b",
  ]);
  let ready = false;
  for (let i = 0; i < 60; i++) {
    try {
      docker([
        "exec",
        container,
        "healthcheck.sh",
        "--connect",
        "--innodb_initialized",
      ]);
      ready = true;
      break;
    } catch {}
    await new Promise((r) => setTimeout(r, 500));
  }
  assert.ok(ready, "MariaDB fixture startup failed");
  const port = docker(["port", container, "3306/tcp"]).match(/:(\d+)$/)[1],
    url = `jdbc:mariadb://127.0.0.1:${port}/${database}`;
  docker([
    "exec",
    container,
    "mariadb",
    "-uroot",
    "-pdimpage-soak-fixture",
    "-e",
    `CREATE DATABASE ${database} CHARACTER SET utf8mb4`,
  ]);
  const properties = {
    "spring.datasource.url": url,
    "spring.datasource.username": "root",
    "spring.datasource.password": "dimpage-soak-fixture",
    "dimpage.reminders.enabled": "true",
    "dimpage.reminders.poll-ms": "1000",
    "dimpage.reminders.initial-delay-ms": "1000",
    "dimpage.reminders.max-batches": "2",
    "dimpage.push.enabled": "false",
    "dimpage.retention.enabled": "false",
    "dimpage.backup.enabled": "true",
    "dimpage.backup.poll-ms": "1000",
    "dimpage.backup.initial-delay-ms": "1000",
    "dimpage.backup.full-interval-ms": "60000",
  };
  f = await fixture(
    "phase3-load",
    properties,
    async (root) => {
      directory = root;
      properties["dimpage.backup.key-file"] = path.join(root, "backup.key");
      properties["dimpage.backup.full-store"] = path.join(root, "full");
      properties["dimpage.backup.ledger-store"] = path.join(root, "ledger");
      execFileSync(
        java,
        [
          "-Dloader.main=com.dimpage.PerformanceFixture",
          "-Dloader.path=" +
            path.join(process.cwd(), "build/classes/java/test"),
          "-cp",
          path.join(process.cwd(), "build/libs/DIMPage-0.1.0.jar"),
          "org.springframework.boot.loader.launch.PropertiesLauncher",
          root,
          "soak",
        ],
        {
          env: { ...process.env, DIMPAGE_SOAK_MARIADB_URL: url },
          stdio: ["ignore", "pipe", "pipe"],
          timeout: 90000,
        },
      );
    },
    ["-Xmx768m"],
  );
  async function call(c, route, body) {
    const started = performance.now();
    const r = await c.api.fetch(f.base + route, {
      method: body ? "PATCH" : "GET",
      data: body,
      headers: { [c.csrf.headerName]: c.csrf.token },
      timeout: 20000,
    });
    try {
      assert.equal(r.status(), 200, route);
      return { value: await r.json(), ms: performance.now() - started };
    } finally {
      await r.dispose();
    }
  }
  for (let i = 0; i < 5; i++) {
    const api = await request.newContext();
    let r = await api.get(f.base + "/api/csrf"),
      csrf = await r.json();
    await r.dispose();
    r = await api.post(f.base + "/api/login", {
      form: { username: `benchmark-${i}@example.test`, password: f.password },
      headers: { [csrf.headerName]: csrf.token },
    });
    assert.equal(r.status(), 200);
    await r.dispose();
    r = await api.get(f.base + "/api/csrf");
    csrf = await r.json();
    await r.dispose();
    const c = { api, csrf, index: i };
    clients.push(c);
    c.current = (await call(c, "/api/pages/load-page-" + i)).value;
    c.owner = (await call(c, "/api/me")).value.id;
  }
  const ticksPerSecond = Number(
    execFileSync("getconf", ["CLK_TCK"], { encoding: "utf8" }).trim(),
  );
  function sample() {
    const raw = readFileSync(`/proc/${f.serverPid}/stat`, "utf8"),
      p = raw.slice(raw.lastIndexOf(") ") + 2).split(" ");
    return {
      ticks: Number(p[11]) + Number(p[12]),
      rss: Number(
        readFileSync(`/proc/${f.serverPid}/status`, "utf8").match(
          /^VmRSS:\s+(\d+)/m,
        )[1],
      ),
    };
  }
  const initial = sample(),
    started = performance.now(),
    end = started + duration * 1000,
    saves = [],
    searches = [];
  let peak = initial.rss,
    iterations = 0,
    sampleFailure;
  sampler = setInterval(() => {
    try {
      peak = Math.max(peak, sample().rss);
    } catch (e) {
      sampleFailure = e;
    }
  }, 1000);
  progress = setInterval(
    () =>
      console.log(
        "SOAK_PROGRESS=" +
          JSON.stringify({
            elapsedSeconds: Math.round((performance.now() - started) / 1000),
            saves: saves.length,
            searches: searches.length,
          }),
      ),
    30000,
  );
  let pause = false,
    parked;
  const parkedPromise = new Promise((r) => (parked = r));
  let resume;
  const resumed = new Promise((r) => (resume = r));
  const workers = clients.map(async (c) => {
    for (let i = 0; performance.now() < end; i++) {
      if (c.index === 4 && pause) {
        parked();
        await resumed;
      }
      const body = `soak synthetic client ${c.index} revision ${i}`;
      const changed = await call(c, "/api/pages/load-page-" + c.index, {
        revision: c.current.revision,
        body,
        content: {
          type: "doc",
          content: [
            { type: "paragraph", content: [{ type: "text", text: body }] },
          ],
        },
      });
      c.current = changed.value;
      saves.push(changed.ms);
      const search = await call(c, "/api/search?q=synthetic&type=pages");
      assert.equal(search.value.total, 1);
      assert.equal(search.value.items[0].id, "load-page-" + c.index);
      searches.push(search.ms);
      iterations++;
      await new Promise((r) => setTimeout(r, 50));
    }
  });
  const lockTest = (async () => {
    await new Promise((r) => setTimeout(r, 5000));
    pause = true;
    await parkedPromise;
    const c = clients[4];
    assert.match(c.owner, /^[0-9a-f-]{36}$/);
    const child = spawn(
      "docker",
      [
        ...dockerArgs,
        "exec",
        container,
        "mariadb",
        "--unbuffered",
        "-uroot",
        "-pdimpage-soak-fixture",
        "-Nse",
        `START TRANSACTION; SELECT 1 FROM dim_workspaces WHERE owner_id='${c.owner}' FOR UPDATE; SELECT 'LOCK_HELD'; DO SLEEP(2); COMMIT;`,
        database,
      ],
      { env, stdio: ["ignore", "pipe", "pipe"] },
    );
    const ended = new Promise((resolve, reject) => {
      child.once("error", reject);
      child.once("exit", (code) =>
        code === 0 ? resolve() : reject(Error("Lock fixture failed")),
      );
    });
    ended.catch(() => {});
    try {
      await new Promise((resolve, reject) => {
        let text = "";
        const timer = setTimeout(
          () => reject(Error("Lock fixture timeout")),
          10000,
        );
        child.stdout.on("data", (chunk) => {
          text += chunk;
          if (text.includes("LOCK_HELD")) {
            clearTimeout(timer);
            resolve();
          }
        });
        child.once("exit", () => {
          clearTimeout(timer);
          reject(Error("Lock fixture exited before ready"));
        });
      });
      const pending = call(c, "/api/pages/load-page-4", {
        revision: c.current.revision,
        body: "soak controlled lock write",
      });
      pending.catch(() => {});
      await new Promise((r) => setTimeout(r, 100));
      const waiting = Number(
        sql("SELECT COUNT(*) FROM information_schema.INNODB_LOCK_WAITS"),
      );
      assert.ok(waiting >= 1, "Real InnoDB lock wait was not observed");
      const changed = await pending;
      c.current = changed.value;
      await ended;
      return {
        observedLockWaits: waiting,
        blockedWriteMs: +changed.ms.toFixed(2),
      };
    } finally {
      if (child.exitCode === null) child.kill("SIGTERM");
      resume();
    }
  })();
  const results = await Promise.allSettled([...workers, lockTest]);
  for (const r of results) if (r.status === "rejected") throw r.reason;
  if (sampleFailure) throw sampleFailure;
  const final = sample();
  clearInterval(sampler);
  clearInterval(progress);
  for (const c of clients) {
    const stored = (await call(c, "/api/pages/load-page-" + c.index)).value;
    assert.equal(stored.revision, c.current.revision);
    assert.equal(stored.body, c.current.body);
    const history = (
      await call(
        c,
        `/api/pages/load-page-${c.index}/revisions/${stored.revision}`,
      )
    ).value;
    assert.equal(history.page.body, stored.body);
  }
  assert.equal(
    Number(sql("SELECT COUNT(*) FROM dim_reminders WHERE state='DELIVERED'")),
    200,
  );
  assert.equal(Number(sql("SELECT COUNT(*) FROM dim_notifications")), 200);
  assert.equal(
    Number(sql("SELECT COUNT(*) FROM dim_reminders WHERE attempts<>0")),
    0,
  );
  const archives = (await fs.readdir(path.join(directory, "full"))).filter(
      (n) => n.endsWith(".dimbak"),
    ),
    ledgers = (await fs.readdir(path.join(directory, "ledger"))).filter((n) =>
      n.endsWith(".dimbak"),
    );
  assert.ok(archives.length >= Math.min(2, Math.floor(duration / 60) + 1));
  assert.ok(ledgers.length >= 2);
  function summary(values) {
    const sorted = [...values].sort((a, b) => a - b);
    return {
      samples: sorted.length,
      p95Ms: +sorted[Math.ceil(sorted.length * 0.95) - 1].toFixed(2),
      maxMs: +sorted.at(-1).toFixed(2),
    };
  }
  const save = summary(saves),
    search = summary(searches);
  assert.ok(save.p95Ms <= 1000, "Mixed-workload save p95 target exceeded");
  console.log(
    "SOAK_RESULT=" +
      JSON.stringify({
        durationSeconds: duration,
        database: "isolated MariaDB",
        users: 10000,
        pages: 21000,
        clients: 5,
        save,
        search,
        iterations,
        ...results.at(-1).value,
        fullArchives: archives.length,
        ledgerArchives: ledgers.length,
        deliveredNotifications: 200,
        duplicateNotifications: 0,
        serverCpuSeconds: +(
          (final.ticks - initial.ticks) /
          ticksPerSecond
        ).toFixed(2),
        serverSampledPeakRssMiB: +(Math.max(peak, final.rss) / 1024).toFixed(2),
      }),
  );
  console.log(
    "PASS mixed soak: real MariaDB, active scheduled reminders and automatic full/ledger backups, 5 authenticated writers/searchers, measured InnoDB lock wait, no lost acknowledged saves or duplicate notifications",
  );
} finally {
  clearInterval(sampler);
  clearInterval(progress);
  await Promise.allSettled(clients.map((c) => c.api.dispose()));
  await f?.close();
  try {
    docker(["stop", container]);
  } catch {}
}
