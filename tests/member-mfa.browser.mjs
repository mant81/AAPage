import assert from "node:assert/strict";
import { fixture, submit, totp } from "./browser-fixture.mjs";
const f = await fixture("member-mfa", {
    "dimpage.member.mfa-key": "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
  }),
  errors = [];
try {
  const first = await f.browser.newContext(),
    p = await first.newPage();
  p.on("pageerror", (e) => errors.push(e.message));
  const email = "mfa-member@example.test";
  await f.account(p, email);
  const second = await f.browser.newContext(),
    other = await second.newPage();
  await f.login(other, email);
  await p.bringToFront();
  await p.locator(".nav-item[data-view=settings]").click();
  await p.locator("[data-action=member-mfa]").click();
  await p.locator("[data-action=enroll-member-mfa]").click();
  await p.locator("#modal [name=password]").fill(f.password);
  await submit(p);
  await p.locator("#modal [name=seed]").waitFor();
  const secret = await p.locator("#modal [name=seed]").inputValue();
  const initialCode = totp(secret);
  await p.locator("#modal [name=code]").fill(initialCode);
  await submit(p);
  await p.locator("#member-recovery-codes").waitFor();
  const codes = (await p.locator("#member-recovery-codes").inputValue()).split(
    "\n",
  );
  assert.equal(codes.length, 10);
  assert.equal((await second.request.get(f.base + "/api/me")).status(), 401);
  await submit(p);
  await f.login(p, email);
  await p.getByText("로그인 2단계 인증", { exact: true }).waitFor();
  for (const path of [
    "/api/me",
    "/api/pages",
    "/api/admin/auth",
    "/api/templates",
    "/api/shares",
  ])
    assert.equal(
      (await first.request.get(f.base + path)).status(),
      path === "/api/admin/auth" ? 403 : 428,
      path,
    );
  assert.equal(
    (
      await first.request.post(f.base + "/api/mfa/challenge", {
        data: { recovery: codes[0] },
      })
    ).status(),
    403,
  );
  await p.reload();
  await p.getByText("로그인 2단계 인증", { exact: true }).waitFor();
  await p.locator("#modal [name=code]").fill(initialCode);
  await submit(p);
  await p.locator("#modal-error").filter({ hasText: "인증앱" }).waitFor();
  await p.locator("#member-mfa-method").selectOption("recovery");
  await p.locator("#modal [name=recovery]").fill(codes[0]);
  await submit(p);
  await p.waitForFunction(() => !document.querySelector("#modal").open);
  assert.equal((await first.request.get(f.base + "/api/me")).status(), 200);
  assert.equal(
    (await first.request.get(f.base + "/api/admin/auth")).status(),
    403,
  );
  await p.evaluate(() => request("/api/logout", { method: "POST" }));
  await f.login(p, email);
  await p.getByText("로그인 2단계 인증", { exact: true }).waitFor();
  await p.locator("#member-mfa-method").selectOption("recovery");
  await p.locator("#modal [name=recovery]").fill(codes[0]);
  await submit(p);
  await p.locator("#modal-error").filter({ hasText: "복구 코드" }).waitFor();
  assert.equal((await first.request.get(f.base + "/api/me")).status(), 428);
  await p.locator("#modal [name=recovery]").fill(codes[1]);
  await submit(p);
  await p.waitForFunction(() => !document.querySelector("#modal").open);
  await p.locator(".nav-item[data-view=settings]").click();
  await p.locator("[data-action=member-mfa]").click();
  await p.locator("[data-action=disable-member-mfa]").click();
  await p.locator("#modal [name=password]").fill(f.password);
  await p.locator("#member-mfa-method").selectOption("recovery");
  await p.locator("#modal [name=recovery]").fill(codes[2]);
  await submit(p);
  await p.waitForFunction(() => !document.querySelector("#modal").open);
  await f.login(p, email);
  assert.equal((await first.request.get(f.base + "/api/me")).status(), 200);
  assert.deepEqual(errors, []);
  console.log(
    "PASS member MFA browser: registration, recovery display, all-session revocation, limited login/CSRF/API gate, reload challenge, TOTP/recovery replay rejection, recovery login, no admin elevation, MFA disable and normal login",
  );
} finally {
  await f.close();
}
