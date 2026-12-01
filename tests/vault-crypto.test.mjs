import test from "node:test";
import assert from "node:assert/strict";
import {
  createVault,
  unlockVault,
  recoverVault,
  sealPayload,
} from "../frontend/vault-crypto.mjs";

const password = "Test-master-password-2026";
const items = [
  {
    name: "테스트 계정",
    username: "fixture-user",
    secret: "fixture-secret-value",
  },
];

test("data key is wrapped, non-extractable at runtime and payload excludes plain text", async () => {
  const created = await createVault(password, items);
  assert.equal(created.key.extractable, false);
  assert.equal(created.recoveryCode.length, 43);
  const stored = JSON.stringify(created.vault);
  for (const value of Object.values(items[0]))
    assert.equal(stored.includes(value), false);
  assert.deepEqual((await unlockVault(created.vault, password)).items, items);
  assert.equal(
    "recoveryCode" in (await unlockVault(created.vault, password)),
    false,
  );
});

test("recovery changes master password, preserves ciphertext and rejects previous password", async () => {
  const created = await createVault(password, items);
  const recovered = await recoverVault(
    created.vault,
    created.recoveryCode,
    "Next-master-password-2026",
  );
  assert.equal(recovered.vault.ciphertext, created.vault.ciphertext);
  assert.deepEqual(
    (await unlockVault(recovered.vault, "Next-master-password-2026")).items,
    items,
  );
  await assert.rejects(unlockVault(recovered.vault, password));
  await assert.rejects(
    recoverVault(created.vault, "A".repeat(43), "Next-master-password-2026"),
  );
});

test("tampered payload, IV, master wrapper and recovery wrapper are rejected", async () => {
  const created = await createVault(password, items);
  for (const path of [
    ["ciphertext"],
    ["iv"],
    ["master", "ciphertext"],
    ["master", "salt"],
  ]) {
    const vault = structuredClone(created.vault);
    const target = path.length === 1 ? vault : vault[path[0]],
      key = path.at(-1);
    target[key] = (target[key][0] === "A" ? "B" : "A") + target[key].slice(1);
    await assert.rejects(unlockVault(vault, password));
  }
  const tampered = structuredClone(created.vault);
  tampered.recovery.ciphertext = "A" + tampered.recovery.ciphertext.slice(1);
  if (tampered.recovery.ciphertext === created.vault.recovery.ciphertext)
    tampered.recovery.ciphertext = "B" + tampered.recovery.ciphertext.slice(1);
  await assert.rejects(recoverVault(tampered, created.recoveryCode, password));
});

test("encryption uses new IVs and independent wrapping contexts", async () => {
  const created = await createVault(password, items);
  const next = await sealPayload(created.vault, created.key, items);
  assert.notEqual(created.vault.iv, next.iv);
  assert.notEqual(created.vault.iv, created.vault.master.iv);
  assert.notEqual(created.vault.master.iv, created.vault.recovery.iv);
  const swapped = {
    ...created.vault,
    master: { ...created.vault.master, ...created.vault.recovery },
  };
  await assert.rejects(unlockVault(swapped, password));
});

test("legacy v1 decrypts then migrates, while invalid credentials preserve original record", async () => {
  const salt = crypto.getRandomValues(new Uint8Array(16)),
    iv = crypto.getRandomValues(new Uint8Array(12));
  const material = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(password),
    "PBKDF2",
    false,
    ["deriveKey"],
  );
  const key = await crypto.subtle.deriveKey(
    { name: "PBKDF2", salt, iterations: 600000, hash: "SHA-256" },
    material,
    { name: "AES-GCM", length: 256 },
    false,
    ["encrypt", "decrypt"],
  );
  const ciphertext = await crypto.subtle.encrypt(
    { name: "AES-GCM", iv },
    key,
    new TextEncoder().encode(JSON.stringify(items)),
  );
  const encode = (value) => btoa(String.fromCharCode(...new Uint8Array(value)));
  const legacy = {
    version: 1,
    kdf: "PBKDF2-SHA256",
    iterations: 600000,
    salt: encode(salt),
    iv: encode(iv),
    ciphertext: encode(ciphertext),
  };
  const before = JSON.stringify(legacy);
  await assert.rejects(unlockVault(legacy, "Wrong-master-password-2026"));
  assert.equal(JSON.stringify(legacy), before);
  const migrated = await unlockVault(legacy, password);
  assert.equal(migrated.vault.version, 2);
  assert.deepEqual(migrated.items, items);
  assert.deepEqual(
    (await recoverVault(migrated.vault, migrated.recoveryCode, password)).items,
    items,
  );
});

test("unknown version, untrusted KDF cost and weak passwords are rejected", async () => {
  await assert.rejects(createVault("short", items));
  const created = await createVault(password, items);
  await assert.rejects(
    unlockVault({ ...created.vault, version: 99 }, password),
  );
  const vault = structuredClone(created.vault);
  vault.master.iterations = 1000000000;
  await assert.rejects(unlockVault(vault, password));
});

test("recovery key renewal invalidates previous recovery code and preserves encrypted data", async () => {
  const { renewRecoveryKey } = await import("../frontend/vault-crypto.mjs");
  const created = await createVault(password, items);
  const renewed = await renewRecoveryKey(created.vault, password);
  assert.equal(renewed.vault.ciphertext, created.vault.ciphertext);
  assert.notEqual(renewed.recoveryCode, created.recoveryCode);
  await assert.rejects(
    recoverVault(renewed.vault, created.recoveryCode, password),
  );
  assert.deepEqual(
    (await recoverVault(renewed.vault, renewed.recoveryCode, password)).items,
    items,
  );
});

test("master rotation preserves data and recovery wrapper, rejects old master and corruption", async () => {
  const { changeMasterPassword } = await import("../frontend/vault-crypto.mjs");
  const created = await createVault(password, [
    {
      id: crypto.randomUUID(),
      category: "ssh",
      ...items[0],
      notes: "private-note",
      fields: [{ name: "private-label", value: "private-value" }],
    },
  ]);
  const next = "Rotated-master-password-2026";
  const result = await changeMasterPassword(created.vault, password, next);
  assert.equal(result.vault.ciphertext, created.vault.ciphertext);
  assert.deepEqual(result.vault.recovery, created.vault.recovery);
  assert.notEqual(result.vault.master.salt, created.vault.master.salt);
  assert.equal(result.key.extractable, false);
  assert.deepEqual(
    (await unlockVault(result.vault, next)).items,
    created.items,
  );
  await assert.rejects(unlockVault(result.vault, password));
  assert.deepEqual(
    (await recoverVault(result.vault, created.recoveryCode, password)).items,
    created.items,
  );
  await assert.rejects(
    changeMasterPassword(created.vault, "Wrong-master-password-2026", next),
  );
  await assert.rejects(
    changeMasterPassword(
      { ...created.vault, ciphertext: "AAAA" },
      password,
      next,
    ),
  );
  await assert.rejects(changeMasterPassword(created.vault, password, "short"));
});

test("secret generator uses a 64-character unbiased alphabet and enforces length", async () => {
  const { generateSecret } = await import("../frontend/vault-crypto.mjs");
  const values = Array.from({ length: 100 }, () => generateSecret());
  assert.equal(new Set(values).size, 100);
  for (const value of values) assert.match(value, /^[A-Za-z0-9_-]{24}$/);
  assert.equal(generateSecret(128).length, 128);
  for (const length of [0, 15, 129, 20.5, "24"])
    assert.throws(() => generateSecret(length));
});
