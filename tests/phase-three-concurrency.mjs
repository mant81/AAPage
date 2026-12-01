import assert from "node:assert/strict";
import path from "node:path";
import { readFileSync } from "node:fs";
import { execFileSync } from "node:child_process";
import { request } from "playwright";
import { fixture } from "./browser-fixture.mjs";

const root = process.cwd();
const java = process.env.JAVA_HOME
  ? path.join(process.env.JAVA_HOME, "bin/java")
  : "java";
const ticksPerSecond = Number(
  execFileSync("getconf", ["CLK_TCK"], { encoding: "utf8" }).trim(),
);
const f = await fixture(
  "phase3-load",
  {
    "dimpage.reminders.enabled": "false",
    "dimpage.push.enabled": "false",
    "dimpage.retention.enabled": "false",
  },
  async (directory) => {
    execFileSync(
      java,
      [
        "-Dloader.main=com.dimpage.PerformanceFixture",
        "-Dloader.path=" + path.join(root, "build/classes/java/test"),
        "-cp",
        path.join(root, "build/libs/DIMPage-0.1.0.jar"),
        "org.springframework.boot.loader.launch.PropertiesLauncher",
        directory,
        "concurrent",
      ],
      { cwd: root, stdio: ["ignore", "pipe", "pipe"], timeout: 60000 },
    );
  },
  ["-Xmx768m"],
);
const clients = [];
let active = 0,
  maxActive = 0;
function summary(values) {
  const sorted = [...values].sort((a, b) => a - b);
  return Object.fromEntries([
    ["samples", sorted.length],
    ...[
      ["p50Ms", 0.5],
      ["p95Ms", 0.95],
      ["p99Ms", 0.99],
    ].map(([key, q]) => [
      key,
      +sorted[Math.ceil(sorted.length * q) - 1].toFixed(2),
    ]),
    ["maxMs", +sorted.at(-1).toFixed(2)],
  ]);
}
function processSample() {
  const stat = readFileSync(`/proc/${f.serverPid}/stat`, "utf8");
  const fields = stat.slice(stat.lastIndexOf(") ") + 2).split(" ");
  const status = readFileSync(`/proc/${f.serverPid}/status`, "utf8");
  return {
    ticks: Number(fields[11]) + Number(fields[12]),
    rssKiB: Number(status.match(/^VmRSS:\s+(\d+)/m)[1]),
  };
}
async function measured(name, run) {
  maxActive = 0;
  const before = processSample(),
    start = performance.now();
  let peak = before.rssKiB;
  const sampler = setInterval(() => {
    peak = Math.max(peak, processSample().rssKiB);
  }, 100);
  try {
    const detail = await run();
    const after = processSample(),
      wallMs = performance.now() - start;
    const result = {
      name,
      ...detail,
      maxInFlight: maxActive,
      resources: {
        wallMs: +wallMs.toFixed(2),
        serverCpuSeconds: +(
          (after.ticks - before.ticks) /
          ticksPerSecond
        ).toFixed(2),
        serverSampledPeakRssMiB: +(Math.max(peak, after.rssKiB) / 1024).toFixed(
          2,
        ),
      },
    };
    console.log("CONCURRENCY_RESULT=" + JSON.stringify(result));
    return result;
  } finally {
    clearInterval(sampler);
  }
}
async function call(client, url, method = "GET", data, expected = 200) {
  const start = performance.now();
  active++;
  maxActive = Math.max(active, maxActive);
  let response;
  try {
    response = await client.api.fetch(f.base + url, {
      method,
      data,
      headers: { [client.csrf.headerName]: client.csrf.token },
      timeout: 30000,
    });
    const status = response.status(),
      value = await response.json();
    const ms = performance.now() - start;
    if (expected !== null) assert.equal(status, expected, `${method} ${url}`);
    return { status, value, ms };
  } finally {
    await response?.dispose();
    active--;
  }
}
async function client(member) {
  const api = await request.newContext();
  const c = { api, member };
  clients.push(c);
  let response = await api.get(f.base + "/api/csrf");
  c.csrf = await response.json();
  await response.dispose();
  response = await api.post(f.base + "/api/login", {
    form: {
      username: `benchmark-${member}@example.test`,
      password: f.password,
    },
    headers: { [c.csrf.headerName]: c.csrf.token },
  });
  assert.equal(response.status(), 200);
  await response.dispose();
  // Authentication rotates the CSRF token; each independent session fetches its own.
  response = await api.get(f.base + "/api/csrf");
  c.csrf = await response.json();
  await response.dispose();
  return c;
}
function patch(revision, body) {
  return {
    revision,
    body,
    content: {
      type: "doc",
      content: [{ type: "paragraph", content: [{ type: "text", text: body }] }],
    },
  };
}
async function together(workers, work) {
  let release;
  const gate = new Promise((resolve) => {
    release = resolve;
  });
  const tasks = workers.map(async (worker, i) => {
    await gate;
    return work(worker, i);
  });
  release();
  // Settle every worker before cleanup, including when one assertion fails.
  const results = await Promise.allSettled(tasks);
  const failure = results.find((r) => r.status === "rejected");
  if (failure) throw failure.reason;
  return results.map((r) => r.value);
}
async function independent(workers, rounds, phase) {
  return together(workers, async (c) => {
    const id = "load-page-" + c.member;
    let current = (await call(c, "/api/pages/" + id)).value;
    const revision = current.revision,
      saves = [],
      searches = [];
    for (let i = 0; i < rounds; i++) {
      const body = `${phase} member ${c.member} save ${i}`;
      const saved = await call(
        c,
        "/api/pages/" + id,
        "PATCH",
        patch(current.revision, body),
      );
      current = saved.value;
      saves.push(saved.ms);
      const found = await call(c, "/api/search?q=synthetic&type=pages");
      searches.push(found.ms);
      assert.equal(found.value.total, 1);
      assert.deepEqual(
        found.value.items.map((p) => p.id),
        [id],
      );
    }
    const stored = (await call(c, "/api/pages/" + id)).value;
    assert.equal(stored.revision, revision + rounds);
    assert.equal(stored.body, `${phase} member ${c.member} save ${rounds - 1}`);
    const history = (
      await call(c, `/api/pages/${id}/revisions/${stored.revision}`)
    ).value;
    assert.equal(history.page.body, stored.body);
    await call(
      c,
      `/api/pages/load-page-${(c.member + 1) % 20}`,
      "GET",
      undefined,
      404,
    );
    const foreign = (await call(c, `/api/search?q=marker-9999-end&type=pages`))
      .value;
    assert.equal(foreign.total, 0);
    return { saves, searches };
  });
}
async function collide(c, count, label) {
  const id = "load-page-0",
    current = (await call(c, "/api/pages/" + id)).value;
  const results = await together(
    Array.from({ length: count }),
    async (_, i) => {
      const body = `${label} contender ${i}`;
      const result = await call(
        c,
        "/api/pages/" + id,
        "PATCH",
        patch(current.revision, body),
        null,
      );
      assert.ok(
        [200, 409].includes(result.status),
        `Unexpected conflict status ${result.status}`,
      );
      return { ...result, body };
    },
  );
  const winners = results.filter((r) => r.status === 200);
  assert.equal(winners.length, 1);
  assert.equal(results.filter((r) => r.status === 409).length, count - 1);
  const stored = (await call(c, "/api/pages/" + id)).value;
  assert.equal(stored.revision, current.revision + 1);
  assert.equal(stored.body, winners[0].body);
  const history = (
    await call(c, `/api/pages/${id}/revisions/${stored.revision}`)
  ).value;
  assert.equal(history.page.body, stored.body);
  return { results, stored };
}
try {
  // Keep login outside measurement; do not bypass the real CSRF/authentication boundary.
  for (let i = 0; i < 20; i++) await client(i);
  for (const count of [5, 20]) {
    const workers = clients.slice(0, count);
    await independent(workers, 5, `warmup-${count}`);
    await measured(`independent-${count}`, async () => {
      const results = await independent(workers, 50, `measured-${count}`);
      const save = summary(results.flatMap((r) => r.saves));
      const search = summary(results.flatMap((r) => r.searches));
      assert.ok(save.p95Ms <= 1000, "NFR-02 API-response p95 target exceeded");
      return { clients: count, save, search, unexpectedErrors: 0 };
    });
    await measured(`same-page-${count}`, async () => {
      const successes = [],
        conflicts = [],
        accepted = [];
      for (let round = 0; round < 3; round++) {
        const { results, stored } = await collide(
          clients[0],
          count,
          `collision-${count}-${round}`,
        );
        accepted.push(stored);
        for (const r of results)
          (r.status === 200 ? successes : conflicts).push(r.ms);
      }
      // Check earlier acknowledged revisions after later winners, not just the last write.
      for (const p of accepted) {
        const old = (
          await call(
            clients[0],
            `/api/pages/load-page-0/revisions/${p.revision}`,
          )
        ).value;
        assert.equal(old.page.body, p.body);
      }
      return {
        clients: count,
        rounds: 3,
        accepted: successes.length,
        expectedConflicts: conflicts.length,
        success: summary(successes),
        conflict: summary(conflicts),
        unexpectedErrors: 0,
      };
    });
  }
  for (const count of [1000, 10000]) {
    const c = await client(count === 1000 ? 9997 : 9998),
      id = `hot-${count}-0`;
    await measured(`hot-tenant-${count}`, async () => {
      let current = (await call(c, "/api/pages/" + id)).value;
      const save = [],
        search = [];
      // Every accepted save has a distinct revision/body; each broad search is independently checked.
      for (let i = 0; i < 25; i++) {
        const changed = await call(
          c,
          "/api/pages/" + id,
          "PATCH",
          patch(current.revision, `hot saved ${i}`),
        );
        current = changed.value;
        const found = await call(c, `/api/search?q=hot-${count}-&type=pages`);
        assert.equal(found.value.total, count);
        assert.equal(found.value.items.length, 50);
        assert.ok(
          found.value.items.every((p) => p.id.startsWith(`hot-${count}-`)),
        );
        if (i >= 5) {
          save.push(changed.ms);
          search.push(found.ms);
        }
      }
      const first = (await call(c, `/api/search?q=hot-${count}-&type=pages`))
        .value;
      const second = (
        await call(c, `/api/search?q=hot-${count}-&type=pages&offset=50`)
      ).value;
      assert.equal(
        new Set([...first.items, ...second.items].map((p) => p.id)).size,
        100,
      );
      const last = (
        await call(
          c,
          `/api/search?q=hot-${count}-&type=pages&offset=${count - 1}`,
        )
      ).value;
      assert.equal(last.items.length, 1);
      const beyond = (
        await call(c, `/api/search?q=hot-${count}-&type=pages&offset=${count}`)
      ).value;
      assert.equal(beyond.items.length, 0);
      const stored = (await call(c, "/api/pages/" + id)).value;
      assert.equal(stored.revision, 26);
      assert.equal(stored.body, "hot saved 24");
      await call(clients[0], "/api/pages/" + id, "GET", undefined, 404);
      assert.equal(
        (await call(clients[0], `/api/search?q=hot-${count}-&type=pages`)).value
          .total,
        0,
      );
      const saves = summary(save);
      assert.ok(saves.p95Ms <= 1000, "Hot-tenant save p95 target exceeded");
      return {
        clients: 1,
        ownedPages: count + 1,
        matchingPages: count,
        save: saves,
        search: summary(search),
        unexpectedErrors: 0,
      };
    });
  }
  // An actual editor holds an old revision while a 20-request burst accepts one newer write.
  const context = await f.browser.newContext({
    storageState: await clients[0].api.storageState(),
    acceptDownloads: true,
  });
  context.setDefaultTimeout(15000);
  const page = await context.newPage();
  await page.goto(f.base + "/?page=load-page-0");
  await page.locator("#page-title").waitFor();
  const { stored } = await collide(clients[0], 20, "browser-burst");
  const rejected = page.waitForResponse(
    (r) =>
      r.request().method() === "PATCH" &&
      r.url().endsWith("/api/pages/load-page-0") &&
      r.status() === 409,
  );
  const draft = "Preserved draft after 20 contender burst";
  await page.locator("#page-title").fill(draft);
  await rejected;
  await page.getByText("다른 변경이 감지되었습니다", { exact: true }).waitFor();
  assert.equal(await page.locator("#page-title").inputValue(), draft);
  await page.locator("#modal [data-action=export-local-draft]").click();
  const [download] = await Promise.all([
    page.waitForEvent("download"),
    page.locator("#modal button[type=submit]").click(),
  ]);
  const stream = await download.createReadStream();
  const chunks = [];
  for await (const chunk of stream) chunks.push(chunk);
  const recovered = JSON.parse(Buffer.concat(chunks).toString("utf8"));
  assert.equal(
    recovered.data.pages.find((p) => p.id === "load-page-0").title,
    draft,
  );
  const persisted = (await call(clients[0], "/api/pages/load-page-0")).value;
  assert.equal(persisted.body, stored.body);
  assert.notEqual(persisted.title, draft);
  await context.close();
  console.log(
    "PASS concurrency: independent 5/20 clients, CAS 5/20 contenders, retained histories, 1k/10k owned pages, foreign-owner denial, browser conflict draft/export",
  );
} finally {
  try {
    await Promise.allSettled(clients.map((c) => c.api.dispose()));
  } finally {
    await f.close();
  }
}
