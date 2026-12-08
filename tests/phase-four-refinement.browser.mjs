import assert from "node:assert/strict";
import AxeBuilder from "@axe-core/playwright";
import { fixture, submit } from "./browser-fixture.mjs";
const f = await fixture("phase4-refinement", {
  "dimpage.scheduling.enabled": "false",
});
try {
  const context = await f.browser.newContext({
      viewport: { width: 1365, height: 1000 },
    }),
    page = await context.newPage(),
    errors = [];
  page.setDefaultTimeout(20000);
  page.on("pageerror", (e) => errors.push(e.message));
  const email = "refinement@example.test";
  await f.account(page, email);
  await page.locator("[data-action=onboarding-page]").click();
  await page.locator("#page-title").waitFor();
  await page.waitForFunction(() => !dirty && !saving && !conflict);
  const workspace = async () =>
    (await (await context.request.get(f.base + "/api/workspace")).json()).data;
  const first = (await workspace()).pages[0];
  await page.locator(".nav-item[data-view=calendar]").click();
  await page.locator("[data-action=new-event]").click();
  const base = await page.locator("#modal [name=localStart]").inputValue();
  const day = (n) => {
    const d = new Date(base.slice(0, 10) + "T00:00:00Z");
    d.setUTCDate(d.getUTCDate() + n);
    return d.toISOString().slice(0, 10);
  };
  await page.locator("#modal [name=title]").fill("이전 구간 원본");
  await page.locator("#modal [name=timezone]").selectOption("UTC");
  await page.locator("#modal [name=localStart]").fill(day(0) + "T09:00");
  await page.locator("#modal [name=localEnd]").fill(day(0) + "T10:00");
  await page.locator("#modal [name=frequency]").selectOption("DAILY");
  await page.locator("#modal [name=count]").fill("5");
  await page.locator("#modal [name=remindMinutes]").selectOption("-1");
  await submit(page);
  await page.waitForFunction(() => !document.querySelector("#modal").open);
  const original = (await workspace()).events[0];
  await page
    .locator(`[data-event="${original.id}"][data-occurrence="${day(2)}"]`)
    .click();
  await page.locator("#modal [name=title]").fill("선택 발생의 예외 제목");
  await page.locator("#modal [name=timezone]").selectOption("Asia/Seoul");
  await page.locator("#modal [name=allDay]").check();
  await page.locator("#modal [name=startDate]").fill(day(2));
  await page.locator("#modal [name=endDate]").fill(day(3));
  await submit(page);
  await page.waitForFunction(() => !document.querySelector("#modal").open);
  await page
    .locator(`[data-event="${original.id}"][data-occurrence="${day(2)}"]`)
    .click();
  await page.locator("#modal [name=scope]").selectOption("following");
  assert.equal(
    await page.locator("#modal [name=title]").inputValue(),
    "이전 구간 원본",
  );
  assert.equal(
    await page.locator("#modal [name=timezone]").inputValue(),
    "UTC",
  );
  assert.equal(await page.locator("#modal [name=allDay]").isChecked(), false);
  assert.equal(
    await page.locator("#modal [name=localStart]").isEnabled(),
    true,
  );
  assert.equal(await page.locator("#modal [name=count]").inputValue(), "3");
  assert.equal(
    await page.locator("#modal [name=localStart]").inputValue(),
    day(2) + "T09:00",
  );
  await page.locator("#modal [name=scope]").selectOption("all");
  assert.equal(
    await page.locator("#modal [name=localStart]").inputValue(),
    day(0) + "T09:00",
  );
  await page.locator("#modal [name=scope]").selectOption("single");
  assert.equal(
    await page.locator("#modal [name=title]").inputValue(),
    "선택 발생의 예외 제목",
  );
  assert.equal(
    await page.locator("#modal [name=timezone]").inputValue(),
    "Asia/Seoul",
  );
  assert.equal(await page.locator("#modal [name=allDay]").isChecked(), true);
  assert.equal(
    await page.locator("#modal [name=localStart]").inputValue(),
    day(2) + "T00:00",
  );
  await page.locator("#modal [name=scope]").selectOption("following");
  await page.locator("#modal [name=title]").fill("이후 구간 제목");
  await page.locator("#modal [name=timezone]").selectOption("Asia/Seoul");
  await page.locator("#modal [name=allDay]").check();
  await page.locator("#modal [name=allDay]").uncheck();
  await page.locator("#modal [name=scope]").selectOption("single");
  assert.equal(
    await page.locator("#modal [name=title]").inputValue(),
    "이후 구간 제목",
  );
  assert.equal(
    await page.locator("#modal [name=timezone]").inputValue(),
    "Asia/Seoul",
  );
  assert.equal(await page.locator("#modal [name=allDay]").isChecked(), false);
  await page.locator("#modal [name=scope]").selectOption("following");
  await page.locator("#modal [name=timezone]").selectOption("UTC");
  const audit = await new AxeBuilder({ page })
    .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
    .analyze();
  assert.deepEqual(audit.violations, []);
  await submit(page);
  await page.waitForFunction(() => !document.querySelector("#modal").open);
  let data = await workspace();
  assert.equal(data.events.length, 2);
  const next = data.events.find((e) => e.id !== original.id);
  assert.equal(next.firstOccurrence, day(2));
  assert.equal(next.count, 3);
  const other = await f.browser.newContext({
      viewport: { width: 1365, height: 1000 },
    }),
    second = await other.newPage();
  await f.login(second, email);
  // Repeat real two-window stale writes; every loser keeps its form and cannot replace accepted content.
  const drafts = [];
  for (let round = 0; round < 6; round++) {
    for (const tab of [page, second]) {
      await tab.goto(f.base);
      await tab.locator(".nav-item[data-view=calendar]").click();
      await tab
        .locator(`[data-event="${next.id}"][data-occurrence="${day(2)}"]`)
        .click();
      await tab.locator("#modal [name=scope]").selectOption("following");
    }
    const accepted = "승인된 이후 제목 " + round,
      losing = "보존할 반복 충돌 초안 " + round;
    await page.locator("#modal [name=title]").fill(accepted);
    await second.locator("#modal [name=title]").fill(losing);
    await submit(page);
    await page.waitForFunction(() => !document.querySelector("#modal").open);
    await submit(second);
    await second.locator("#modal-error").filter({ hasText: "변경" }).waitFor();
    assert.equal(
      await second.locator("#modal [name=title]").inputValue(),
      losing,
    );
    assert.equal(
      await second.locator("#modal [name=scope]").inputValue(),
      "following",
    );
    drafts.push(losing);
    const stored = await workspace();
    assert.equal(stored.events.length, 2);
    assert.equal(stored.events.find((e) => e.id === next.id).title, accepted);
    assert.equal(
      stored.events.find((e) => e.id === original.id).title,
      "이전 구간 원본",
    );
    await second.keyboard.press("Escape");
  }
  assert.equal(drafts.length, 6);
  const range = await (
    await context.request.get(
      f.base +
        "/api/calendar?" +
        new URLSearchParams({ from: day(0), to: day(6), timezone: "UTC" }),
    )
  ).json();
  assert.deepEqual(
    range.occurrences.map((e) => e.occurrence),
    [0, 1, 2, 3, 4].map(day),
  );
  // A whole-segment timezone edit must not bring back the already split prefix.
  for (const timezone of ["Asia/Seoul", "UTC"]) {
    await page
      .locator(`[data-event="${next.id}"][data-occurrence="${day(2)}"]`)
      .click();
    await page.locator("#modal [name=scope]").selectOption("all");
    await page.locator("#modal [name=timezone]").selectOption(timezone);
    await submit(page);
    await page.waitForFunction(() => !document.querySelector("#modal").open);
    assert.equal(
      (await workspace()).events.find((e) => e.id === next.id).firstOccurrence,
      day(2),
    );
  }
  // Untouched all-day end dates are repaired; a deliberately entered invalid end is preserved/rejected.
  await page
    .locator(`[data-event="${next.id}"][data-occurrence="${day(2)}"]`)
    .click();
  await page.locator("#modal [name=allDay]").check();
  await page.locator("#modal [name=scope]").selectOption("following");
  assert.equal(
    await page.locator("#modal [name=endDate]").inputValue(),
    day(3),
  );
  await page.locator("#modal [name=endDate]").fill(day(2));
  await page.locator("#modal [name=scope]").selectOption("single");
  await page.locator("#modal [name=scope]").selectOption("following");
  assert.equal(
    await page.locator("#modal [name=endDate]").inputValue(),
    day(2),
  );
  await submit(page);
  await page.locator("#modal-error").filter({ hasText: "종료" }).waitFor();
  await page.locator("#modal [name=endDate]").fill(day(3));
  await submit(page);
  await page.waitForFunction(() => !document.querySelector("#modal").open);
  const converted = (await workspace()).events.find((e) => e.id === next.id);
  assert.equal(converted.allDay, true);
  assert.equal(converted.firstOccurrence, day(2));
  assert.equal(converted.startDate, day(0));
  assert.equal(converted.endDate, day(1));
  const afterConversion = await (
    await context.request.get(
      f.base +
        "/api/calendar?" +
        new URLSearchParams({ from: day(0), to: day(6), timezone: "UTC" }),
    )
  ).json();
  assert.deepEqual(
    afterConversion.occurrences.map((e) => e.occurrence),
    [0, 1, 2, 3, 4].map(day),
  );
  assert.equal(
    afterConversion.occurrences.find(
      (e) => e.id === next.id && e.occurrence === day(2),
    ).endDate,
    day(3),
  );
  await page.evaluate(async (parent) => {
    await request("/api/pages", {
      method: "POST",
      body: JSON.stringify({
        id: "mixed-child",
        space: parent.space,
        parent: parent.id,
        title: "원래 하위 페이지",
        body: "[부모](/?page=" + parent.id + ")",
      }),
    });
    await request("/api/tasks", {
      method: "POST",
      body: JSON.stringify({
        id: "mixed-task",
        page: "mixed-child",
        title: "가져오기 업무",
      }),
    });
    for (let i = 0; i < 105; i++)
      await request("/api/pages", {
        method: "POST",
        body: JSON.stringify({
          id: "bulk-conflict-" + i,
          space: parent.space,
          title: "일괄 충돌 " + i,
          body: "보존할 원본",
        }),
      });
    await refreshWorkspace();
    shell();
  }, first);
  data = await workspace();
  const manifest = {
    format: "DIMPage",
    version: 1,
    data: Object.fromEntries(
      ["spaces", "pages", "tasks", "events"].map((k) => [k, data[k]]),
    ),
  };
  manifest.data.pages.find((p) => p.id === first.id).title = "교체할 부모";
  manifest.data.pages.find((p) => p.id === "mixed-child").title =
    "사본 하위 페이지";
  async function choose() {
    await page.locator(".nav-item[data-view=settings]").click();
    await page.locator("[data-action=import-backup]").click();
    await page.locator("#modal [name=file]").setInputFiles({
      name: "mixed.json",
      mimeType: "application/json",
      buffer: Buffer.from(JSON.stringify(manifest)),
    });
    await submit(page);
    await page.getByText("복원 내용 미리 확인", { exact: true }).waitFor();
  }
  await choose();
  await page.locator("#import-batch-mode").selectOption("skip");
  await page.locator("#apply-import-policy").click();
  assert.ok((await page.locator("[data-import-choice]").count()) <= 100);
  const rootRow = page
    .locator("#import-conflict-rows .history-row")
    .filter({ hasText: "교체할 부모" });
  await page.locator("#import-select-all").uncheck();
  await rootRow.locator("input").check();
  await page.locator("#import-batch-mode").selectOption("replace");
  await page.locator("#apply-import-policy").click();
  await page
    .getByRole("combobox", {
      name: "페이지 · 사본 하위 페이지 충돌 처리",
      exact: true,
    })
    .selectOption("copy");
  await page.locator("#import-conflict-next").click();
  await page
    .getByRole("combobox", {
      name: "업무 · 가져오기 업무 충돌 처리",
      exact: true,
    })
    .selectOption("copy");
  await page.locator("#import-conflict-prev").click();
  assert.equal(await rootRow.locator("select").inputValue(), "replace");
  assert.equal(
    await page
      .getByRole("combobox", {
        name: "페이지 · 사본 하위 페이지 충돌 처리",
        exact: true,
      })
      .inputValue(),
    "copy",
  );
  const conflictAudit = await new AxeBuilder({ page })
    .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
    .analyze();
  assert.deepEqual(conflictAudit.violations, []);
  await page.screenshot({
    path: "build/import-conflict-policies.png",
    fullPage: true,
  });
  await page.setViewportSize({ width: 390, height: 844 });
  const mobileAudit = await new AxeBuilder({ page })
    .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
    .analyze();
  assert.deepEqual(mobileAudit.violations, []);
  assert.equal(
    await page
      .locator("#modal")
      .evaluate((el) => el.scrollWidth <= el.clientWidth + 1),
    true,
  );
  await page.screenshot({
    path: "build/import-conflict-policies-mobile.png",
    fullPage: true,
  });
  await page.setViewportSize({ width: 1365, height: 1000 });
  await page.locator("#modal [name=password]").fill(f.password);
  await submit(page);
  await page.getByText("복원 적용 확인", { exact: true }).waitFor();
  assert.equal((await workspace()).pages.length, data.pages.length);
  await submit(page);
  await page.waitForFunction(() => !document.querySelector("#modal").open);
  const applied = await workspace();
  assert.equal(applied.pages.length, data.pages.length + 1);
  assert.equal(applied.tasks.length, 2);
  assert.equal(applied.events.length, 2);
  assert.equal(
    applied.pages.find((p) => p.id === first.id).title,
    "교체할 부모",
  );
  assert.equal(
    applied.pages.find((p) => p.id === "mixed-child").title,
    "원래 하위 페이지",
  );
  const copied = applied.pages.find((p) => p.title === "사본 하위 페이지");
  assert.equal(copied.parent, first.id);
  assert.ok(applied.tasks.some((t) => t.page === copied.id));
  // A separate active session changes the target after preview: all import writes remain unapplied.
  await choose();
  await page.locator("#modal [name=password]").fill(f.password);
  await submit(page);
  await page.getByText("복원 적용 확인", { exact: true }).waitFor();
  await second.evaluate(async (id) => {
    const p = await request("/api/pages/" + id);
    await request("/api/pages/" + id, {
      method: "PATCH",
      body: JSON.stringify({
        revision: p.revision,
        title: "다른 창의 확정 전 변경",
      }),
    });
  }, first.id);
  await submit(page);
  await page.locator("#modal-error").filter({ hasText: "변경" }).waitFor();
  assert.equal((await workspace()).pages.length, applied.pages.length);
  assert.equal(
    (await workspace()).pages.find((p) => p.id === first.id).title,
    "다른 창의 확정 전 변경",
  );
  await page.keyboard.press("Escape");
  const year = Number(base.slice(0, 4)) + 1,
    jan = `${year}-01-31`,
    feb = new Date(Date.UTC(year, 2, 0)).toISOString().slice(0, 10);
  const monthly = await page.evaluate(
    async ({ pageId, jan }) =>
      request("/api/events", {
        method: "POST",
        body: JSON.stringify({
          page: pageId,
          title: "월말 시각 회귀",
          timezone: "UTC",
          localStart: jan + "T09:00",
          localEnd: jan + "T10:00",
          frequency: "MONTHLY",
          count: 4,
          remindMinutes: -1,
        }),
      }),
    { pageId: first.id, jan },
  );
  await page.goto(f.base);
  await page.locator(".nav-item[data-view=calendar]").click();
  const target = `${year}-02`;
  for (
    let i = 0;
    i < 16 &&
    (await page.locator(".calendar-toolbar h2").innerText()) !== target;
    i++
  )
    await page
      .locator(
        `[data-action=${(await page.locator(".calendar-toolbar h2").innerText()) < target ? "next-month" : "prev-month"}]`,
      )
      .click();
  assert.equal(await page.locator(".calendar-toolbar h2").innerText(), target);
  await page
    .locator(`[data-event="${monthly.id}"][data-occurrence="${feb}"]`)
    .click();
  await page.locator("#modal [name=localStart]").fill(feb + "T11:00");
  await page.locator("#modal [name=localEnd]").fill(feb + "T12:00");
  await page.locator("#modal [name=scope]").selectOption("following");
  await submit(page);
  await page.waitForFunction(() => !document.querySelector("#modal").open);
  const segment = (await workspace()).events.find(
    (e) => e.title === "월말 시각 회귀" && e.id !== monthly.id,
  );
  assert.equal(segment.localStart, jan + "T11:00");
  assert.equal(segment.firstOccurrence, feb);
  const monthDates = async () => {
    const value = await (
      await context.request.get(
        f.base +
          "/api/calendar?" +
          new URLSearchParams({
            from: `${year}-02-01`,
            to: `${year}-05-01`,
            timezone: "UTC",
          }),
      )
    ).json();
    return value.occurrences
      .filter((e) => e.title === "월말 시각 회귀")
      .map((e) => e.occurrence);
  };
  assert.deepEqual(await monthDates(), [feb, `${year}-03-31`, `${year}-04-30`]);
  await page
    .locator(`[data-event="${segment.id}"][data-occurrence="${feb}"]`)
    .click();
  await page.locator("#modal [name=localEnd]").fill(feb + "T13:00");
  await page.locator("#modal [name=timezone]").selectOption("Asia/Seoul");
  await page.locator("#modal [name=scope]").selectOption("following");
  await submit(page);
  await page.waitForFunction(() => !document.querySelector("#modal").open);
  const endEdited = (await workspace()).events.find((e) => e.id === segment.id);
  assert.equal(endEdited.localEnd, jan + "T13:00");
  assert.equal(endEdited.timezone, "Asia/Seoul");
  assert.deepEqual(await monthDates(), [feb, `${year}-03-31`, `${year}-04-30`]);
  assert.deepEqual(errors, []);
  console.log(
    "PASS Phase 3/4 refinement: following occurrence edit and remaining count, six two-window CAS rounds with preserved losing forms, no accepted overwrite, >100 conflict pagination/selection/bulk and individual policies, mixed preview rollback/reference remapping/apply, stale import atomic rejection, automatic accessibility",
  );
} finally {
  await f.close();
}
