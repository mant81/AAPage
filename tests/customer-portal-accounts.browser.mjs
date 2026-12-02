import assert from "node:assert/strict";
import AxeBuilder from "@axe-core/playwright";
import { fixture, submit } from "./browser-fixture.mjs";
const f = await fixture("portal-accounts", {
  "dimpage.scheduling.enabled": "false",
});
try {
  const oc = await f.browser.newContext(),
    ac = await f.browser.newContext(),
    bc = await f.browser.newContext();
  const owner = await oc.newPage(),
    a = await ac.newPage(),
    b = await bc.newPage(),
    errors = [];
  for (const page of [owner, a, b]) {
    page.setDefaultTimeout(15000);
    page.on("pageerror", (e) => errors.push(e.message));
  }
  await f.account(owner, "statistics-owner@example.test");
  await f.account(a, "requester-a@example.test");
  await owner.locator("[data-action=onboarding-page]").click();
  await owner.locator(".nav-item[data-view=projects]").click();
  await owner.locator("[data-action=new-project]").click();
  await owner.locator("#modal [name=name]").fill("담당자별 통계");
  await submit(owner);
  await owner.waitForFunction(() => !dirty && !saving && !conflict);
  await owner.locator("[data-action=customer-portals]").click();
  await submit(owner);
  await owner
    .locator("#modal-title")
    .filter({ hasText: "고객 초대 · 담당자별 통계" })
    .waitFor();
  const portal = (
    await owner.locator('#modal a[href^="/portal/"]').getAttribute("href")
  )
    .split("/")
    .pop();
  await owner
    .locator("#modal [name=emails]")
    .fill(
      "requester-a@example.test\nrequester-b@example.test\nREQUESTER-A@EXAMPLE.TEST",
    );
  await submit(owner);
  await owner
    .getByText("requester-a@example.test · 초대 중", { exact: true })
    .waitFor();
  await owner
    .getByText("requester-b@example.test · 가입 대기", { exact: true })
    .waitFor();
  assert.equal(await owner.locator("#modal [data-portal-revoke]").count(), 2);
  await a.goto(f.base + "/portal/" + portal);
  await a.getByRole("button", { name: "초대 수락", exact: true }).click();
  await a.locator("#customer-portal h1").waitFor();
  async function qa(page, title, kind) {
    await page.locator("[data-portal-submit]").click();
    await page.locator("#modal [name=title]").fill(title);
    await page.locator("#modal [name=details]").fill(title + " 상세");
    await page.locator("#modal [name=kind]").selectOption(kind);
    await submit(page);
    await page.locator("[data-portal-qa]").filter({ hasText: title }).waitFor();
  }
  await qa(a, "담당자 A 첫 요청", "BUG");
  await qa(a, "담당자 A 둘째 요청", "IMPROVEMENT");
  await f.account(b, "requester-b@example.test");
  await b.goto(f.base + "/portal/" + portal);
  await b.getByRole("button", { name: "초대 수락", exact: true }).click();
  await b.locator("#customer-portal h1").waitFor();
  await qa(b, "담당자 B 요청", "OTHER");
  await owner.goto(f.base + "/portal/" + portal);
  await owner
    .locator("[data-portal-qa]")
    .filter({ hasText: "담당자 A 첫 요청" })
    .click();
  await owner.locator("#modal [name=status]").selectOption("COMPLETED");
  await submit(owner);
  await owner.locator("[data-portal-stats]").click();
  const table = owner.getByRole("table", {
    name: "요청자별 QA 통계",
    exact: true,
  });
  await table.waitFor();
  const ra = table
      .getByRole("row")
      .filter({ hasText: "requester-a@example.test" }),
    rb = table.getByRole("row").filter({ hasText: "requester-b@example.test" });
  assert.equal(await ra.locator("td").nth(1).textContent(), "2");
  assert.equal(await rb.locator("td").nth(1).textContent(), "1");
  assert.equal(await ra.locator("td").nth(5).textContent(), "1");
  assert.equal(await table.getByRole("row").count(), 3); // Same display name, distinct personal accounts.
  const from = await owner.locator("#modal [name=from]").inputValue(),
    to = await owner.locator("#modal [name=to]").inputValue();
  const future = new Date(to + "T00:00:00Z");
  future.setUTCDate(future.getUTCDate() + 1);
  await owner
    .locator("#modal [name=from]")
    .fill(future.toISOString().slice(0, 10));
  await submit(owner);
  await owner.locator("#modal-error").filter({ hasText: "입력값" }).waitFor();
  assert.equal(await owner.locator("#modal[open]").count(), 1);
  await owner.locator("#modal [name=from]").fill(from);
  await submit(owner);
  await table.waitFor();
  for (const width of [1365, 390]) {
    await owner.setViewportSize({ width, height: 900 });
    const audit = await new AxeBuilder({ page: owner })
      .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
      .analyze();
    assert.deepEqual(audit.violations, []);
    assert.equal(
      await owner.evaluate(
        () => document.documentElement.scrollWidth <= innerWidth,
      ),
      true,
    );
    await owner.screenshot({
      path: "build/customer-requester-stats-" + width + ".png",
      fullPage: true,
    });
  }
  await ra.getByRole("button", { name: "요청 보기", exact: true }).click();
  await owner.locator("[data-requester-clear]").waitFor();
  assert.equal(await owner.locator("[data-portal-qa]").count(), 2);
  assert.equal(
    (await owner.locator("#customer-portal").innerText()).includes(
      "담당자 B 요청",
    ),
    false,
  );
  await owner.locator("[data-requester-clear]").click();
  await owner
    .locator("[data-portal-qa]")
    .filter({ hasText: "담당자 B 요청" })
    .waitFor();
  assert.equal(
    (
      await ac.request.get(
        f.base + "/api/customer-portals/" + portal + "/stats",
      )
    ).status(),
    404,
  );
  const customerList = await (
    await ac.request.get(f.base + "/api/customer-portals/" + portal + "/qas")
  ).json();
  assert.ok(customerList.items.every((q) => !q.requester));
  assert.equal(await a.locator("[data-portal-stats]").count(), 0);
  assert.deepEqual(errors, []);
  console.log(
    "PASS customer accounts: bulk invite/deduplication, unregistered personal signup/verification/acceptance, distinct same-name requesters, owner identity/status/kind/date statistics and requester filtering, customer PII/statistics denial, invalid-range recovery, desktop/mobile accessibility",
  );
} finally {
  await f.close();
}
