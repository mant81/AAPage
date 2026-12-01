import assert from "node:assert/strict";
import * as fs from "node:fs/promises";
import { fixture, submit } from "./browser-fixture.mjs";
const f = await fixture("collaboration-files"),
  errors = [];
try {
  const first = await f.browser.newContext(),
    owner = await first.newPage();
  owner.on("pageerror", (e) => errors.push(e.message));
  await f.account(owner, "share-owner@example.test");
  await owner.evaluate(() => newPage());
  await owner.locator("#page-title").fill("초대 페이지 제목");
  await owner.waitForFunction(
    () =>
      document.querySelector("#saved")?.textContent === "모든 변경사항 저장됨",
  );
  const pageId = new URL(owner.url()).searchParams.get("page");
  const second = await f.browser.newContext(),
    member = await second.newPage();
  member.on("pageerror", (e) => errors.push(e.message));
  await f.account(member, "share-member@example.test");
  await owner.bringToFront();
  await owner.locator("[data-action=page-options]").click();
  await owner.locator("[data-action=manage-shares]").click();
  await owner.locator("#modal [name=email]").fill("share-member@example.test");
  await submit(owner);
  await owner
    .getByText("share-member@example.test · 수락 대기", { exact: true })
    .waitFor();
  await member.bringToFront();
  await member.locator(".nav-item[data-view=settings]").click();
  await member.locator("[data-action=received-shares]").click();
  await member.getByText("페이지 초대", { exact: true }).waitFor();
  assert.equal(
    (await member.locator("#modal").textContent()).includes("초대 페이지 제목"),
    false,
  );
  await member.locator("[data-share-accept]").click();
  await member.locator("[data-share-open]").click();
  await member
    .locator("#shared-editor .tiptap")
    .fill("충돌해도 보존할 내 초안");
  await owner.evaluate(async (id) => {
    const p = await request("/api/pages/" + id);
    await request("/api/pages/" + id, {
      method: "PATCH",
      body: JSON.stringify({
        revision: p.revision,
        title: "소유자 최신 제목",
        body: "소유자의 새 본문",
        content: {
          type: "doc",
          content: [
            {
              type: "paragraph",
              content: [{ type: "text", text: "소유자의 새 본문" }],
            },
          ],
        },
      }),
    });
  }, pageId);
  await submit(member);
  await member
    .locator("#modal-error")
    .filter({ hasText: "다른 변경" })
    .waitFor();
  assert.ok(
    (await member.locator("#shared-editor").textContent()).includes(
      "충돌해도 보존할 내 초안",
    ),
  );
  const exported = member.waitForEvent("download");
  await member.locator("#shared-copy").click();
  await exported;
  await member.locator("#shared-reload").click();
  await member.locator("#modal [name=title]").waitFor();
  await member.waitForFunction(
    () =>
      document.querySelector("#modal [name=title]")?.value ===
      "소유자 최신 제목",
  );
  await member
    .locator("#shared-editor .tiptap")
    .fill("초대 회원이 저장한 본문");
  await submit(member);
  await member.waitForFunction(() => !document.querySelector("#modal").open);
  const saved = await owner.evaluate(
    (id) => request("/api/pages/" + id),
    pageId,
  );
  assert.ok(saved.body.includes("초대 회원이 저장한 본문"));
  assert.equal(
    (await second.request.get(f.base + "/api/pages/" + pageId)).status(),
    404,
  );
  await owner.bringToFront();
  await owner.locator("[data-share-revoke]").click();
  await submit(owner);
  await owner.getByText("선택 페이지 공유", { exact: true }).waitFor();
  assert.equal(await owner.locator("[data-share-revoke]").count(), 0);
  await owner.getByRole("button", { name: "닫기", exact: true }).click();
  await owner.locator("[data-action=page-options]").click();
  await owner.locator("[data-action=attachments]").click();
  await owner.locator("[data-action=upload-attachment]").click();
  const bytes = Buffer.from("원본 파일 바이트와 비밀 내용", "utf8");
  await owner.locator("#modal [name=file]").setInputFiles({
    name: "private-original.txt",
    mimeType: "text/plain",
    buffer: bytes,
  });
  await owner.locator("#modal [name=label]").fill("암호화 검증");
  await owner
    .locator("#modal [name=password]")
    .fill("Attachment-fixture-password-2026");
  await owner
    .locator("#modal [name=confirmation]")
    .fill("Attachment-fixture-password-2026");
  await submit(owner);
  await owner.getByText("암호화 검증", { exact: true }).waitFor();
  const items = await owner.evaluate(
    (id) => request("/api/pages/" + id + "/attachments"),
    pageId,
  );
  assert.equal(items.length, 1);
  const encrypted = await owner.evaluate(
    (id) => request("/api/attachments/" + id),
    items[0].id,
  );
  assert.equal(
    JSON.stringify(encrypted).includes("private-original.txt"),
    false,
  );
  assert.equal(
    (
      await second.request.get(f.base + "/api/attachments/" + items[0].id)
    ).status(),
    404,
  );
  await owner.locator("[data-attachment-open]").click();
  await owner.locator("#modal [name=password]").fill("Wrong-file-password");
  await submit(owner);
  await owner.locator("#modal-error").filter({ hasText: "무결성" }).waitFor();
  await owner
    .locator("#modal [name=password]")
    .fill("Attachment-fixture-password-2026");
  const downloaded = owner.waitForEvent("download");
  await submit(owner);
  const file = await downloaded;
  assert.equal(file.suggestedFilename(), "private-original.txt");
  assert.deepEqual(await fs.readFile(await file.path()), bytes);
  await owner.waitForFunction(() => !document.querySelector("#modal").open);
  await owner.locator("[data-action=page-options]").click();
  await owner.locator("[data-action=attachments]").click();
  await owner.locator("[data-attachment-delete]").click();
  await submit(owner);
  await owner.getByText("암호화 첨부", { exact: true }).first().waitFor();
  assert.equal(
    (
      await owner.evaluate(
        (id) => request("/api/pages/" + id + "/attachments"),
        pageId,
      )
    ).length,
    0,
  );
  assert.deepEqual(errors, []);
  console.log(
    "PASS collaboration/attachment browser: private invitation acceptance, rich editor, CAS draft preservation/export/reload, owner update, revocation, encrypted upload, member isolation, wrong password, exact decrypted download and deletion",
  );
} finally {
  await f.close();
}
