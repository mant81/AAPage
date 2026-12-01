import { test } from "node:test";
import assert from "node:assert/strict";
import {
  encryptAttachment,
  decryptAttachment,
} from "../frontend/attachment-crypto.mjs";
const password = "Attachment-fixture-password-2026",
  file = {
    name: "비밀 파일.txt",
    type: "text/plain",
    bytes: new TextEncoder().encode("비밀 내용"),
  };
test("attachment encrypts name/media/content, uses random IV, and decrypts exact bytes", async () => {
  const a = await encryptAttachment(file, password),
    b = await encryptAttachment(file, password);
  assert.notEqual(a.iv, b.iv);
  assert.notEqual(a.salt, b.salt);
  assert.equal(JSON.stringify(a).includes(file.name), false);
  assert.deepEqual(await decryptAttachment(a, password), file);
});
test("attachment rejects wrong password, corruption and foreign backup formats/KDF costs", async () => {
  const a = await encryptAttachment(file, password);
  await assert.rejects(decryptAttachment(a, "Wrong-attachment-password"));
  await assert.rejects(
    decryptAttachment(
      { ...a, ciphertext: a.ciphertext.slice(0, -8) + "AAAAAA==" },
      password,
    ),
  );
  await assert.rejects(
    decryptAttachment({ ...a, format: "DIMPageEncryptedBackup" }, password),
  );
  await assert.rejects(decryptAttachment({ ...a, iterations: 1 }, password));
});
test("attachment enforces source size and password policy before encryption", async () => {
  await assert.rejects(
    encryptAttachment(
      { ...file, bytes: new Uint8Array(4 * 1024 * 1024 + 1) },
      password,
    ),
  );
  await assert.rejects(encryptAttachment(file, "short"));
});
