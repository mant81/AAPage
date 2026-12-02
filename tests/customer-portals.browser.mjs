import assert from "node:assert/strict";
import AxeBuilder from "@axe-core/playwright";
import { fixture, submit } from "./browser-fixture.mjs";
const f = await fixture("customer-portals", {
  "dimpage.scheduling.enabled": "false",
});
const errors = [];
try {
  const ownerContext = await f.browser.newContext(),
    aContext = await f.browser.newContext(),
    bContext = await f.browser.newContext();
  const owner = await ownerContext.newPage(),
    a = await aContext.newPage(),
    b = await bContext.newPage();
  for (const page of [owner, a, b]) {
    page.setDefaultTimeout(15000);
    page.on("pageerror", (e) => errors.push(e.message));
  }
  await f.account(owner, "portal-owner@example.test");
  await f.account(a, "portal-a@example.test");
  await f.account(b, "portal-b@example.test");
  await owner.bringToFront();
  await owner.locator("[data-action=onboarding-page]").click();
  await owner.locator(".nav-item[data-view=projects]").click();
  for (const name of ["프로젝트 A", "프로젝트 B"]) {
    await owner.locator("[data-action=new-project]").click();
    await owner.locator("#modal [name=name]").fill(name);
    await submit(owner);
    await owner.waitForFunction(() => !dirty && !saving && !conflict);
  }
  const ids = [];
  for (const [name, email] of [
    ["프로젝트 A", "portal-a@example.test"],
    ["프로젝트 B", "portal-b@example.test"],
  ]) {
    await owner.locator("[data-action=customer-portals]").click();
    await owner
      .locator("#modal [name=projectId]")
      .selectOption({ label: name });
    await submit(owner);
    await owner
      .locator("#modal-title")
      .filter({ hasText: "고객 초대 · " + name })
      .waitFor();
    ids.push(
      (await owner.locator('#modal a[href^="/portal/"]').getAttribute("href"))
        .split("/")
        .pop(),
    );
    await owner.locator("#modal [name=email]").fill(email);
    await submit(owner);
    await owner
      .locator("#modal .portal-members")
      .getByText(email + " · 초대 중", { exact: true })
      .waitFor();
    await owner.keyboard.press("Escape");
  }
  const [pa, pb] = ids;
  for (const [page, id, name] of [
    [a, pa, "프로젝트 A"],
    [b, pb, "프로젝트 B"],
  ]) {
    await page.bringToFront();
    await page.goto(f.base + "/portal/" + id);
    await page.getByRole("button", { name: "초대 수락", exact: true }).click();
    await page
      .locator("#customer-portal h1")
      .filter({ hasText: name })
      .waitFor();
    assert.equal(await page.locator(".sidebar, .profile").count(), 0);
    await page.locator("[data-portal-submit]").click();
    await page
      .locator("#modal [name=title]")
      .fill(name + " 비공개 QA <img src=x onerror=alert(1)>");
    await page
      .locator("#modal [name=details]")
      .fill(name + " 상세 <script>alert(1)</script>");
    await submit(page);
    await page.getByText("QA-000001", { exact: true }).waitFor();
    await page.waitForFunction(() =>
      document.activeElement?.hasAttribute("data-portal-submit"),
    );
    assert.equal(await page.locator("#customer-portal img").count(), 0);
  }
  await a.goto(f.base + "/portal/" + pb);
  await a
    .getByRole("heading", { name: "고객 QA 포털에 접근할 수 없습니다." })
    .waitFor();
  assert.equal(
    (await a.locator("#app").innerText()).includes("프로젝트 B 비공개 QA"),
    false,
  );
  assert.equal(
    (
      await aContext.request.get(
        f.base + "/api/customer-portals/" + pb + "/qas",
      )
    ).status(),
    404,
  );
  await a.goto(f.base + "/portal/" + pa);
  await a.locator("[data-portal-qa]").waitFor();
  assert.equal(
    (await a.locator("#app").innerText()).includes("프로젝트 B"),
    false,
  );
  const anon = await f.browser.newContext(),
    anonymous = await anon.newPage();
  await anonymous.goto(f.base + "/portal/" + pa);
  await anonymous.locator("#modal[open]").waitFor();
  assert.equal(
    await anonymous.locator("#customer-portal, .profile").count(),
    0,
  );
  assert.equal(
    (
      await anon.request.get(f.base + "/api/customer-portals/" + pa + "/qas")
    ).status(),
    401,
  );
  await anonymous.locator("#modal [name=email]").fill("portal-a@example.test");
  await anonymous.locator("#modal [name=password]").fill(f.password);
  await submit(anonymous);
  await anonymous
    .locator("#customer-portal h1")
    .filter({ hasText: "프로젝트 A" })
    .waitFor();
  assert.equal(
    (await anonymous.locator("#app").innerText()).includes(
      "프로젝트 B 비공개 QA",
    ),
    false,
  );
  await owner.goto(f.base + "/portal/" + pa);
  await owner.locator("[data-portal-qa]").click();
  await owner.locator("#modal [name=status]").selectOption("IN_PROGRESS");
  await submit(owner);
  await a.reload();
  await a.getByText("처리 중", { exact: true }).last().waitFor();
  await a.locator("[data-portal-qa]").click();
  await a
    .locator(".portal-details")
    .filter({ hasText: "<script>alert(1)</script>" })
    .waitFor();
  assert.equal(await a.locator("#modal [name=status]").count(), 0);
  await a.keyboard.press("Escape");
  await a.locator("#customer-qa-filter [name=search]").fill("없는 접수 제목");
  await a.locator("#customer-qa-filter button[type=submit]").click();
  await a.getByText("접수된 QA가 없습니다.", { exact: true }).waitFor();
  await a.locator("#customer-qa-filter [name=search]").fill("QA-000001");
  await a
    .locator("#customer-qa-filter [name=status]")
    .selectOption("COMPLETED");
  await a.locator("#customer-qa-filter button[type=submit]").click();
  await a.getByText("접수된 QA가 없습니다.", { exact: true }).waitFor();
  await a
    .locator("#customer-qa-filter [name=status]")
    .selectOption("IN_PROGRESS");
  await a.locator("#customer-qa-filter button[type=submit]").click();
  await a.locator("[data-portal-qa]").waitFor();
  for (const width of [1365, 390]) {
    await a.setViewportSize({ width, height: 900 });
    assert.equal(
      await a.evaluate(
        () => document.documentElement.scrollWidth <= innerWidth,
      ),
      true,
    );
    const result = await new AxeBuilder({ page: a })
      .withTags(["wcag2a", "wcag2aa", "wcag21aa"])
      .analyze();
    assert.deepEqual(result.violations, []);
    await a.screenshot({
      path: "build/customer-portal-" + width + ".png",
      fullPage: true,
    });
  }
  await owner.goto(f.base);
  await owner.locator("[data-action=customer-portals]").click();
  await owner.locator(`[data-portal-manage="${pa}"]`).click();
  await owner
    .getByRole("button", {
      name: "portal-a@example.test 초대 철회",
      exact: true,
    })
    .click();
  await owner
    .locator("#modal .portal-members")
    .getByText("초대한 고객이 없습니다.", { exact: true })
    .waitFor();
  await a.reload();
  await a
    .getByRole("heading", { name: "고객 QA 포털에 접근할 수 없습니다." })
    .waitFor();
  assert.equal(
    (await a.locator("#app").innerText()).includes("프로젝트 A 비공개 QA"),
    false,
  );
  assert.equal(
    (
      await anon.request.get(f.base + "/api/customer-portals/" + pa + "/qas")
    ).status(),
    404,
  );
  assert.deepEqual(errors, []);
  console.log(
    "PASS customer portals: owner creates A/B URLs and invites verified customers; explicit acceptance; project-scoped QA submission/list/detail/status/search boundaries, anonymous/other-project denial, escaped content, desktop/mobile accessibility, immediate revocation",
  );
} finally {
  await f.close();
}
