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
        "ui",
      ],
      { stdio: ["ignore", "pipe", "pipe"], timeout: 60000 },
    );
  },
  ["-Xmx768m"],
);
try {
  for (const count of [1000, 10000]) {
    const context = await f.browser.newContext(),
      page = await context.newPage(),
      errors = [];
    context.setDefaultTimeout(20000);
    page.on("pageerror", (e) => errors.push(e.message));
    await f.login(
      page,
      `benchmark-${count === 1000 ? 9997 : 9998}@example.test`,
    );
    const id = `hot-${count}-${count - 1}`,
      start = performance.now();
    await page.goto(f.base + "/?page=" + id);
    await page.locator("#page-title").waitFor();
    const readyMs = performance.now() - start;
    assert.equal(await page.locator("#page-title").inputValue(), id);
    const rendered = await page.locator(".tree-page").count();
    assert.ok(
      rendered <= 220,
      `Large hierarchy rendered ${rendered} rows instead of a bounded window`,
    );
    await page.locator(`.tree-page[data-page="${id}"]`).waitFor();
    // Real UI input and auto-save; measure through the visible acknowledgment.
    const saves = [];
    for (let i = 0; i < 12; i++) {
      const next = `large UI ${count} edit ${i}`,
        began = performance.now();
      await page.locator("#page-title").fill(next);
      await page.waitForFunction(() => !dirty && !saving && !conflict);
      if (i >= 2) saves.push(performance.now() - began);
    }
    const stored = await (
      await context.request.get(f.base + "/api/pages/" + id)
    ).json();
    assert.equal(stored.title, `large UI ${count} edit 11`);
    await page.reload();
    await page.locator("#page-title").waitFor();
    assert.equal(await page.locator("#page-title").inputValue(), stored.title);
    await page.locator("[data-action=search]").first().click();
    await page.locator("#search-query").fill("hot-" + count + "-");
    await page.locator("#search-tag").fill("load-tag-0");
    await page.waitForFunction(
      () =>
        document.querySelectorAll("#search-results .search-result").length ===
        50,
    );
    const found = await page.evaluate(
      async (count) =>
        request(`/api/search?q=hot-${count}-&tag=load-tag-0&type=pages`),
      count,
    );
    assert.equal(found.total, count / 10);
    await page.keyboard.press("Escape");
    // Paging must expose another bounded window and retain working keyboard controls.
    await page.locator("[data-tree-prev]").focus();
    await page.keyboard.press("Enter");
    assert.ok((await page.locator(".tree-page").count()) <= 220);
    assert.deepEqual(errors, []);
    const sorted = saves.sort((a, b) => a - b);
    console.log(
      "LARGE_UI_RESULT=" +
        JSON.stringify({
          ownedPages: count + 1,
          initialReadyMs: +readyMs.toFixed(2),
          renderedRows: rendered,
          saveSamples: saves.length,
          typingToSavedP95Ms:
            +sorted[Math.ceil(sorted.length * 0.95) - 1].toFixed(2),
        }),
    );
    await context.close();
  }
  console.log(
    "PASS large UI: hierarchical/tagged 1k/10k pages, bounded tree, selected path, real typing/save/reload, tag search, keyboard paging",
  );
} finally {
  await f.close();
}
