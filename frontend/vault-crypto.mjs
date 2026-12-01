const encoder = new TextEncoder();
const iterations = 600000;
const random = (length) => crypto.getRandomValues(new Uint8Array(length));
const encode = (value) => btoa(String.fromCharCode(...new Uint8Array(value)));
const decode = (value) =>
  Uint8Array.from(atob(value), (character) => character.charCodeAt(0));
const context = (purpose) => encoder.encode("DIMPage:v2:" + purpose);

function passwordPolicy(password) {
  if (
    typeof password !== "string" ||
    password.length < 12 ||
    password.length > 128
  )
    throw new Error("마스터 비밀번호는 12~128자로 입력하세요.");
}

async function importDataKey(bytes) {
  if (bytes.length !== 32) throw new Error("보관함 키 형식을 확인하세요.");
  return crypto.subtle.importKey("raw", bytes, "AES-GCM", false, [
    "encrypt",
    "decrypt",
  ]);
}

async function masterKey(password, salt) {
  const material = await crypto.subtle.importKey(
    "raw",
    encoder.encode(password),
    "PBKDF2",
    false,
    ["deriveKey"],
  );
  return crypto.subtle.deriveKey(
    { name: "PBKDF2", salt, iterations, hash: "SHA-256" },
    material,
    { name: "AES-GCM", length: 256 },
    false,
    ["encrypt", "decrypt"],
  );
}

async function encrypt(key, bytes, purpose) {
  const iv = random(12);
  const encrypted = await crypto.subtle.encrypt(
    { name: "AES-GCM", iv, additionalData: context(purpose) },
    key,
    bytes,
  );
  return { iv: encode(iv), ciphertext: encode(encrypted) };
}

async function decrypt(key, record, purpose) {
  const iv = decode(record.iv);
  if (iv.length !== 12) throw new Error("보관함 암호 형식을 확인하세요.");
  return new Uint8Array(
    await crypto.subtle.decrypt(
      { name: "AES-GCM", iv, additionalData: context(purpose) },
      key,
      decode(record.ciphertext),
    ),
  );
}

function validateVersion(vault) {
  if (
    !vault ||
    vault.version !== 2 ||
    vault.master?.kdf !== "PBKDF2-SHA256" ||
    vault.master?.iterations !== iterations ||
    decode(vault.master.salt).length !== 16
  )
    throw new Error("지원되지 않는 보관함 형식입니다.");
}

async function wrapMaster(bytes, password) {
  passwordPolicy(password);
  const salt = random(16);
  const key = await masterKey(password, salt);
  return {
    kdf: "PBKDF2-SHA256",
    iterations,
    salt: encode(salt),
    ...(await encrypt(key, bytes, "master")),
  };
}

function readItems(bytes) {
  const items = JSON.parse(new TextDecoder().decode(bytes));
  if (!Array.isArray(items)) throw new Error("보관함 내용 형식을 확인하세요.");
  return items;
}

export async function sealPayload(vault, key, items) {
  validateVersion(vault);
  return {
    ...vault,
    ...(await encrypt(key, encoder.encode(JSON.stringify(items)), "payload")),
  };
}

export async function createVault(password, items = []) {
  passwordPolicy(password);
  const bytes = random(32);
  const recoveryBytes = random(32);
  try {
    const key = await importDataKey(bytes);
    const master = await wrapMaster(bytes, password);
    const recoveryKey = await importDataKey(recoveryBytes);
    const recovery = await encrypt(recoveryKey, bytes, "recovery");
    const vault = await sealPayload(
      { version: 2, master, recovery },
      key,
      items,
    );
    return {
      vault,
      key,
      items,
      recoveryCode: encode(recoveryBytes)
        .replaceAll("+", "-")
        .replaceAll("/", "_")
        .replaceAll("=", ""),
    };
  } finally {
    bytes.fill(0);
    recoveryBytes.fill(0);
  }
}

export async function unlockVault(vault, password) {
  passwordPolicy(password);
  try {
    if (vault?.version === 1) {
      if (
        vault.kdf !== "PBKDF2-SHA256" ||
        vault.iterations !== iterations ||
        decode(vault.salt).length !== 16
      )
        throw new Error("Unsupported legacy vault");
      const key = await masterKey(password, decode(vault.salt));
      const clear = await crypto.subtle.decrypt(
        { name: "AES-GCM", iv: decode(vault.iv) },
        key,
        decode(vault.ciphertext),
      );
      const items = readItems(clear);
      new Uint8Array(clear).fill(0);
      return await createVault(password, items);
    }
    validateVersion(vault);
    const wrapperKey = await masterKey(password, decode(vault.master.salt));
    const bytes = await decrypt(wrapperKey, vault.master, "master");
    try {
      const key = await importDataKey(bytes);
      const clear = await decrypt(key, vault, "payload");
      try {
        return { vault, key, items: readItems(clear) };
      } finally {
        clear.fill(0);
      }
    } finally {
      bytes.fill(0);
    }
  } catch {
    throw new Error("마스터 비밀번호 또는 보관함 무결성을 확인하세요.");
  }
}

export async function recoverVault(vault, code, newPassword) {
  passwordPolicy(newPassword);
  validateVersion(vault);
  if (typeof code !== "string" || !/^[A-Za-z0-9_-]{43}$/.test(code.trim()))
    throw new Error("복구키 형식을 확인하세요.");
  const recoveryBytes = decode(
    code.trim().replaceAll("-", "+").replaceAll("_", "/") + "=",
  );
  try {
    const recoveryKey = await importDataKey(recoveryBytes);
    const bytes = await decrypt(recoveryKey, vault.recovery, "recovery");
    try {
      const key = await importDataKey(bytes);
      const clear = await decrypt(key, vault, "payload");
      try {
        const items = readItems(clear);
        const master = await wrapMaster(bytes, newPassword);
        return { vault: { ...vault, master }, key, items };
      } finally {
        clear.fill(0);
      }
    } finally {
      bytes.fill(0);
    }
  } catch {
    throw new Error("복구키 또는 보관함 무결성을 확인하세요.");
  } finally {
    recoveryBytes.fill(0);
  }
}

export async function renewRecoveryKey(vault, password) {
  passwordPolicy(password);
  validateVersion(vault);
  const recoveryBytes = random(32);
  let bytes;
  try {
    const wrapping = await masterKey(password, decode(vault.master.salt));
    bytes = await decrypt(wrapping, vault.master, "master");
    const key = await importDataKey(bytes);
    const clear = await decrypt(key, vault, "payload");
    try {
      const recovery = await encrypt(
        await importDataKey(recoveryBytes),
        bytes,
        "recovery",
      );
      return {
        vault: { ...vault, recovery },
        key,
        items: readItems(clear),
        recoveryCode: encode(recoveryBytes)
          .replaceAll("+", "-")
          .replaceAll("/", "_")
          .replaceAll("=", ""),
      };
    } finally {
      clear.fill(0);
    }
  } catch {
    throw new Error("마스터 비밀번호 또는 보관함 무결성을 확인하세요.");
  } finally {
    bytes?.fill(0);
    recoveryBytes.fill(0);
  }
}

export async function changeMasterPassword(
  vault,
  currentPassword,
  newPassword,
) {
  passwordPolicy(currentPassword);
  passwordPolicy(newPassword);
  validateVersion(vault);
  let bytes;
  try {
    const wrapper = await masterKey(currentPassword, decode(vault.master.salt));
    bytes = await decrypt(wrapper, vault.master, "master");
    const key = await importDataKey(bytes);
    const clear = await decrypt(key, vault, "payload");
    try {
      const master = await wrapMaster(bytes, newPassword);
      return { vault: { ...vault, master }, key, items: readItems(clear) };
    } finally {
      clear.fill(0);
    }
  } catch {
    throw new Error("현재 마스터 비밀번호 또는 보관함 무결성을 확인하세요.");
  } finally {
    bytes?.fill(0);
  }
}

export function generateSecret(length = 24) {
  if (!Number.isInteger(length) || length < 16 || length > 128)
    throw new Error("생성 길이는 16~128자입니다.");
  const alphabet =
    "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
  return Array.from(random(length), (byte) => alphabet[byte & 63]).join("");
}
