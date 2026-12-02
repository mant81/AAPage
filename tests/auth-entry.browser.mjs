import assert from "node:assert/strict";
import AxeBuilder from "@axe-core/playwright";
import { fixture } from "./browser-fixture.mjs";

const f = await fixture("auth-entry", {
  "dimpage.scheduling.enabled": "false",
});
try {
  const context = await f.browser.newContext();
  const page = await context.newPage();
  const errors = [];
  page.on("pageerror", (error) => errors.push(error.message));
  for (const width of [1365, 390]) {
    await page.setViewportSize({ width, height: 900 });
    await page.goto(f.base);
    await page.locator("#modal[open]").waitFor({ timeout: 7000 });
    assert.equal(
      await page.locator("#modal-title").textContent(),
      "DIMPage 로그인",
    );
    assert.equal(
      await page.locator(".sidebar, .profile, .reference-portals").count(),
      0,
    );
    assert.equal(
      await page
        .locator("#app")
        .innerText()
        .then((text) => text.includes("김지훈")),
      false,
    );
    assert.equal((await context.request.get(f.base + "/api/me")).status(), 401);
    assert.equal(
      (await context.request.get(f.base + "/api/workspace")).status(),
      401,
    );
    const audit = await new AxeBuilder({ page })
      .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
      .analyze();
    assert.deepEqual(audit.violations, []);
    await page.keyboard.press("Escape");
    await page.locator("#auth-entry").waitFor();
    await page.waitForFunction(
      () => document.activeElement?.getAttribute("data-action") === "login",
    );
    assert.equal(await page.locator(".sidebar, .profile").count(), 0);
    await page.keyboard.press("Control+k");
    assert.equal(await page.locator("#search-query").count(), 0);
    assert.equal(
      await page.evaluate(
        () => document.documentElement.scrollWidth <= innerWidth,
      ),
      true,
    );
    const landingAudit = await new AxeBuilder({ page })
      .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
      .analyze();
    assert.deepEqual(landingAudit.violations, []);
    await page.getByRole("button", { name: "로그인", exact: true }).click();
    await page.locator("#modal[open]").waitFor();
  }
  await page.setViewportSize({ width: 1365, height: 900 });
  await f.account(page, "entry-owner@example.test");
  await page.locator(".profile strong").waitFor();
  assert.equal(
    await page.locator(".profile strong").textContent(),
    "검증 회원",
  );
  assert.equal((await context.request.get(f.base + "/api/me")).status(), 200);
  await page.goto(f.base);
  await page.locator(".profile strong").waitFor();
  assert.equal(
    await page.locator(".profile strong").textContent(),
    "검증 회원",
  );
  assert.equal(await page.locator("#modal[open]").count(), 0);
  // A separate cookie jar must not inherit the first account's session.
  const other = await f.browser.newContext();
  const anonymous = await other.newPage();
  await anonymous.goto(f.base + "/?page=private-entry-link");
  await anonymous.locator("#modal[open]").waitFor();
  assert.equal(await anonymous.locator(".profile, #page-title").count(), 0);
  assert.equal((await other.request.get(f.base + "/api/me")).status(), 401);
  // Logout and a fresh navigation return to the authentication gate.
  await page.evaluate(async () => {
    await request("/api/logout", { method: "POST" });
    endLocalSession();
  });
  assert.equal(await page.locator(".profile, .sidebar").count(), 0);
  await page.reload();
  await page.locator("#modal[open]").waitFor();
  assert.equal((await context.request.get(f.base + "/api/me")).status(), 401);
  assert.deepEqual(errors, []);
  console.log(
    "PASS auth entry: anonymous root/deep link show login without sample profile, Escape/shortcuts stay gated, desktop/mobile accessibility, verified session survives navigation, separate sessions stay isolated, logout returns to login",
  );
} finally {
  await f.close();
}
