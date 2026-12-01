import assert from "node:assert/strict";
import { fixture } from "./browser-fixture.mjs";

for (const engine of ["firefox", "webkit"]) {
  const f = await fixture(
    "browser-" + engine,
    { "dimpage.reminders.enabled": "false", "dimpage.push.enabled": "false" },
    null,
    ["-Xmx512m"],
    engine,
  );
  try {
    const context = await f.browser.newContext(),
      page = await context.newPage(),
      errors = [];
    page.on("pageerror", (e) => errors.push(e.message));
    context.setDefaultTimeout(20000);
    await f.account(page, `${engine}-${Date.now()}@example.test`);
    await page.locator('[data-view="pages"]').first().click();
    await page.locator('[data-action="new-page"]').first().click();
    await page.locator("#page-title").waitFor();
    const title = `${engine} 한글 문서 저장`;
    await page.locator("#page-title").fill(title);
    await page.locator(".tiptap").fill("실제 편집기 본문과 저장·재로딩");
    await page.waitForFunction(() => !dirty && !saving && !pageBusy);
    const id = await page.evaluate(() => selected);
    await page.reload();
    await page.locator("#page-title").waitFor();
    assert.equal(await page.locator("#page-title").inputValue(), title);
    assert.match(await page.locator(".tiptap").innerText(), /실제 편집기 본문/);
    await page.locator('[data-action="search"]').first().focus();
    await page.keyboard.press("Enter");
    await page.locator("#search-query").fill(title);
    await page.locator("#search-results .search-result").waitFor();
    await page.keyboard.press("Escape");
    const second = await context.newPage();
    await second.goto(f.base + "/?page=" + id);
    await second.locator("#page-title").waitFor();
    await page.locator("#page-title").fill("canonical " + title);
    await page.waitForFunction(() => !dirty && !saving);
    await second.locator("#page-title").fill("preserved conflict " + title);
    await second
      .getByText("다른 변경이 감지되었습니다", { exact: true })
      .waitFor();
    assert.equal(
      await second.locator("#page-title").inputValue(),
      "preserved conflict " + title,
    );
    await second.keyboard.press("Escape");
    await second.setViewportSize({ width: 390, height: 844 });
    assert.equal(
      await second.evaluate(
        () => document.documentElement.scrollWidth <= innerWidth,
      ),
      true,
    );
    assert.deepEqual(errors, []);
    await context.close();
    console.log(
      "PASS cross-browser " +
        engine +
        ": consent/signup/login, rich editor save/reload, keyboard search/modal, same-page conflict draft, mobile overflow",
    );
  } finally {
    await f.close();
  }
}
