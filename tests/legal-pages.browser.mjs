import assert from "node:assert/strict";
import AxeBuilder from "@axe-core/playwright";
import { fixture } from "./browser-fixture.mjs";
const f = await fixture("legal-pages", {
  "dimpage.scheduling.enabled": "false",
});
try {
  const context = await f.browser.newContext();
  const page = await context.newPage();
  for (const width of [1365, 390]) {
    await page.setViewportSize({ width, height: 900 });
    for (const route of ["terms", "privacy"]) {
      await page.goto(f.base + "/" + route + ".html");
      assert.equal(await page.locator("h1").count(), 1);
      await page.getByText("최석순", { exact: false }).first().waitFor();
      assert.equal(
        await page.locator('a[href="mailto:mant@nate.com"]').count(),
        1,
      );
      assert.equal(
        await page.evaluate(
          () => document.documentElement.scrollWidth <= innerWidth,
        ),
        true,
      );
      const audit = await new AxeBuilder({ page })
        .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
        .analyze();
      assert.deepEqual(audit.violations, []);
    }
  }
  const notices = await context.request.get(f.base + "/third-party-notices.txt");
  assert.equal(notices.status(), 200);
  assert.match(await notices.text(), /MIT License/);
  assert.match(await notices.text(), /@tiptap\/core/);
  console.log(
    "PASS legal pages: operator/contact/versioned notices, desktop/mobile headings/links/no overflow, automatic WCAG checks; legal acceptance remains separate",
  );
} finally {
  await f.close();
}
