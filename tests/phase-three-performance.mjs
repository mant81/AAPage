import assert from "node:assert/strict";
import path from "node:path";
import { execFileSync } from "node:child_process";
import { fixture } from "./browser-fixture.mjs";
const root = process.cwd(),
  java = process.env.JAVA_HOME
    ? path.join(process.env.JAVA_HOME, "bin/java")
    : "java";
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
      ],
      { cwd: root, stdio: ["ignore", "pipe", "pipe"], timeout: 60000 },
    );
  },
);
try {
  const context = await f.browser.newContext(),
    page = await context.newPage();
  await f.login(page, "benchmark-0@example.test");
  assert.equal(
    (await context.request.get(f.base + "/api/pages/load-page-9999")).status(),
    404,
  );
  const foreignResponse = await context.request.get(
    f.base + "/api/search?q=marker-9999-end",
  );
  assert.equal(foreignResponse.status(), 200);
  const foreign = await foreignResponse.json();
  assert.equal(foreign.total, 0);
  assert.equal(JSON.stringify(foreign).includes("synthetic-page-9999"), false);
  const measured = await page.evaluate(async () => {
    let current = await request("/api/pages/load-page-0");
    const saves = [],
      searches = [];
    for (let i = 0; i < 60; i++) {
      const body = "synthetic measured save " + i;
      const started = performance.now();
      current = await request("/api/pages/load-page-0", {
        method: "PATCH",
        body: JSON.stringify({
          revision: current.revision,
          body,
          content: {
            type: "doc",
            content: [
              { type: "paragraph", content: [{ type: "text", text: body }] },
            ],
          },
        }),
      });
      if (i >= 10) saves.push(performance.now() - started);
    }
    for (let i = 0; i < 60; i++) {
      const started = performance.now();
      const found = await request("/api/search?q=synthetic");
      if (
        found.total !== 1 ||
        found.items.length !== 1 ||
        found.items[0].id !== "load-page-0"
      )
        throw new Error("Owned search result missing or foreign result leaked");
      if (i >= 10) searches.push(performance.now() - started);
    }
    return { saves, searches, revision: current.revision };
  });
  function summary(values) {
    const sorted = [...values].sort((a, b) => a - b);
    return {
      samples: values.length,
      p50Ms: +sorted[Math.ceil(values.length * 0.5) - 1].toFixed(2),
      p95Ms: +sorted[Math.ceil(values.length * 0.95) - 1].toFixed(2),
      maxMs: +sorted.at(-1).toFixed(2),
    };
  }
  const result = {
    users: 10000,
    pages: 10000,
    concurrency: 1,
    database: "isolated H2",
    backgroundReminders: false,
    save: summary(measured.saves),
    search: summary(measured.searches),
  };
  assert.equal(measured.revision, 61);
  const persisted = await (
    await context.request.get(f.base + "/api/pages/load-page-0")
  ).json();
  assert.equal(persisted.body, "synthetic measured save 59");
  assert.ok(
    result.save.p95Ms <= 1000,
    "Initial NFR-02 API-response p95 target exceeded",
  );
  console.log("PERFORMANCE_RESULT=" + JSON.stringify(result));
  console.log(
    "PASS phase3 performance smoke: 10000 synthetic users/pages, measured client fetch+JSON timing, foreign-owner denial, initial API p95 target",
  );
} finally {
  await f.close();
}
