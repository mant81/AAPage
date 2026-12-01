const MAX = 10 * 1024 * 1024;
const iterations = 600000;
const encoder = new TextEncoder();
const mediaTypes = new Set(["application/json", "application/zip"]);
const base64 = (bytes) => {
  let value = "";
  for (let offset = 0; offset < bytes.length; offset += 32768)
    value += String.fromCharCode(...bytes.subarray(offset, offset + 32768));
  return btoa(value);
};
const bytes = (value, max) => {
  if (
    typeof value !== "string" ||
    value.length > Math.ceil(max / 3) * 4 ||
    !/^[A-Za-z0-9+/]*={0,2}$/.test(value)
  )
    throw new Error("백업 암호화 형식을 확인하세요.");
  const result = Uint8Array.from(atob(value), (c) => c.charCodeAt(0));
  if (result.length > max) throw new Error("백업 크기 한도를 초과했습니다.");
  return result;
};
function policy(password, mediaType) {
  if (
    typeof password !== "string" ||
    password.length < 12 ||
    password.length > 128
  )
    throw new Error("백업 비밀번호는 12~128자로 입력하세요.");
  if (!mediaTypes.has(mediaType))
    throw new Error("지원하지 않는 백업 매체입니다.");
}
async function key(password, salt) {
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
const aad = (mediaType) => encoder.encode("DIMPage:backup:v1:" + mediaType);
export async function encryptBackup(input, password, mediaType) {
  policy(password, mediaType);
  if (!(input instanceof Uint8Array) || input.length > MAX)
    throw new Error("백업 원본은 10 MiB 이하여야 합니다.");
  const salt = crypto.getRandomValues(new Uint8Array(16)),
    iv = crypto.getRandomValues(new Uint8Array(12));
  const ciphertext = await crypto.subtle.encrypt(
    { name: "AES-GCM", iv, additionalData: aad(mediaType) },
    await key(password, salt),
    input,
  );
  return {
    format: "DIMPageEncryptedBackup",
    version: 1,
    kdf: "PBKDF2-SHA256",
    iterations,
    salt: base64(salt),
    iv: base64(iv),
    mediaType,
    ciphertext: base64(new Uint8Array(ciphertext)),
  };
}
export async function decryptBackup(record, password) {
  if (
    !record ||
    record.format !== "DIMPageEncryptedBackup" ||
    record.version !== 1 ||
    record.kdf !== "PBKDF2-SHA256" ||
    record.iterations !== iterations
  )
    throw new Error("지원하지 않는 암호화 백업입니다.");
  policy(password, record.mediaType);
  const salt = bytes(record.salt, 16),
    iv = bytes(record.iv, 12),
    ciphertext = bytes(record.ciphertext, MAX + 16);
  if (salt.length !== 16 || iv.length !== 12 || ciphertext.length < 16)
    throw new Error("백업 암호화 형식을 확인하세요.");
  try {
    const plaintext = await crypto.subtle.decrypt(
      { name: "AES-GCM", iv, additionalData: aad(record.mediaType) },
      await key(password, salt),
      ciphertext,
    );
    return { bytes: new Uint8Array(plaintext), mediaType: record.mediaType };
  } catch {
    throw new Error("백업 비밀번호 또는 파일 무결성을 확인하세요.");
  }
}
