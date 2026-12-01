const MAX = 4 * 1024 * 1024,
  ITERATIONS = 600000,
  encoder = new TextEncoder(),
  decoder = new TextDecoder();
const b64 = (bytes) => {
  let s = "";
  for (let i = 0; i < bytes.length; i += 32768)
    s += String.fromCharCode(...bytes.subarray(i, i + 32768));
  return btoa(s);
};
const bytes = (s, max) => {
  if (
    typeof s !== "string" ||
    s.length > Math.ceil(max / 3) * 4 ||
    !/^[A-Za-z0-9+/]*={0,2}$/.test(s)
  )
    throw Error("첨부 암호화 형식을 확인하세요.");
  const value = Uint8Array.from(atob(s), (c) => c.charCodeAt(0));
  if (value.length > max) throw Error("첨부 크기를 확인하세요.");
  return value;
};
const aad = encoder.encode("DIMPage:attachment:v1");
async function key(password, salt) {
  if (
    typeof password !== "string" ||
    password.length < 12 ||
    password.length > 128
  )
    throw Error("첨부 비밀번호는 12~128자로 입력하세요.");
  const material = await crypto.subtle.importKey(
    "raw",
    encoder.encode(password),
    "PBKDF2",
    false,
    ["deriveKey"],
  );
  return crypto.subtle.deriveKey(
    { name: "PBKDF2", salt, iterations: ITERATIONS, hash: "SHA-256" },
    material,
    { name: "AES-GCM", length: 256 },
    false,
    ["encrypt", "decrypt"],
  );
}
export async function encryptAttachment(file, password) {
  if (
    !(file.bytes instanceof Uint8Array) ||
    file.bytes.length > MAX ||
    typeof file.name !== "string" ||
    file.name.length > 255 ||
    typeof file.type !== "string" ||
    file.type.length > 200
  )
    throw Error("첨부 원본은 4 MiB 이하로 선택하세요.");
  const salt = crypto.getRandomValues(new Uint8Array(16)),
    iv = crypto.getRandomValues(new Uint8Array(12));
  const data = encoder.encode(
    JSON.stringify({
      name: file.name,
      type: file.type,
      bytes: b64(file.bytes),
    }),
  );
  const encrypted = await crypto.subtle.encrypt(
    { name: "AES-GCM", iv, additionalData: aad },
    await key(password, salt),
    data,
  );
  return {
    format: "DIMPageEncryptedAttachment",
    version: 1,
    kdf: "PBKDF2-SHA256",
    iterations: ITERATIONS,
    salt: b64(salt),
    iv: b64(iv),
    ciphertext: b64(new Uint8Array(encrypted)),
  };
}
export async function decryptAttachment(record, password) {
  if (
    !record ||
    record.format !== "DIMPageEncryptedAttachment" ||
    record.version !== 1 ||
    record.kdf !== "PBKDF2-SHA256" ||
    record.iterations !== ITERATIONS
  )
    throw Error("지원하지 않는 암호화 첨부입니다.");
  const salt = bytes(record.salt, 16),
    iv = bytes(record.iv, 12),
    ciphertext = bytes(record.ciphertext, 6 * 1024 * 1024);
  if (salt.length !== 16 || iv.length !== 12 || ciphertext.length < 16)
    throw Error("첨부 암호화 형식을 확인하세요.");
  try {
    const raw = await crypto.subtle.decrypt(
      { name: "AES-GCM", iv, additionalData: aad },
      await key(password, salt),
      ciphertext,
    );
    const value = JSON.parse(decoder.decode(raw));
    if (
      typeof value.name !== "string" ||
      value.name.length > 255 ||
      typeof value.type !== "string" ||
      value.type.length > 200
    )
      throw Error();
    return {
      name: value.name.replace(/[\\/\u0000-\u001f]/g, "_") || "attachment",
      type: value.type,
      bytes: bytes(value.bytes, MAX),
    };
  } catch {
    throw Error("첨부 비밀번호 또는 파일 무결성을 확인하세요.");
  }
}
