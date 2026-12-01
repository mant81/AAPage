import test from "node:test";
import assert from "node:assert/strict";
import { encryptBackup, decryptBackup } from "../frontend/backup-crypto.mjs";
const password = "Backup-fixture-password-2026";
const bytes = new TextEncoder().encode(
  JSON.stringify({
    pages: ["private-title-fixture"],
    vault: "ciphertext-fixture",
  }),
);
test("whole backup encryption round trips JSON and ZIP bytes without exposing metadata", async () => {
  for (const mediaType of ["application/json", "application/zip"]) {
    const record = await encryptBackup(bytes, password, mediaType);
    assert.equal(
      JSON.stringify(record).includes("private-title-fixture"),
      false,
    );
    assert.deepEqual((await decryptBackup(record, password)).bytes, bytes);
    assert.equal((await decryptBackup(record, password)).mediaType, mediaType);
  }
});
test("wrong password and altered ciphertext IV salt or media context fail authentication", async () => {
  const record = await encryptBackup(bytes, password, "application/json");
  await assert.rejects(decryptBackup(record, "Wrong-backup-password-2026"));
  for (const field of ["ciphertext", "salt", "iv"]) {
    const altered = {
      ...record,
      [field]: (record[field][0] === "A" ? "B" : "A") + record[field].slice(1),
    };
    await assert.rejects(decryptBackup(altered, password));
  }
  await assert.rejects(
    decryptBackup({ ...record, mediaType: "application/zip" }, password),
  );
});
test("untrusted format KDF costs sizes and weak passwords are rejected before derivation", async () => {
  const record = await encryptBackup(bytes, password, "application/json");
  for (const change of [
    { version: 2 },
    { iterations: 1 },
    { iterations: 999999999 },
    { kdf: "unknown" },
    { salt: "AAAA" },
    { iv: "AAAA" },
    { ciphertext: "***" },
    { mediaType: "text/html" },
  ])
    await assert.rejects(decryptBackup({ ...record, ...change }, password));
  await assert.rejects(encryptBackup(bytes, "short", "application/json"));
  await assert.rejects(
    encryptBackup(
      new Uint8Array(10 * 1024 * 1024 + 1),
      password,
      "application/json",
    ),
  );
});
test("each backup gets fresh salt IV and ciphertext and supports chunked base64", async () => {
  const input = crypto.getRandomValues(new Uint8Array(65536));
  const a = await encryptBackup(input, password, "application/zip"),
    b = await encryptBackup(input, password, "application/zip");
  assert.notEqual(a.salt, b.salt);
  assert.notEqual(a.iv, b.iv);
  assert.notEqual(a.ciphertext, b.ciphertext);
  assert.deepEqual((await decryptBackup(a, password)).bytes, input);
});
