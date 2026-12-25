/**
 * 登录 / 注册请求信封加密（严格对齐后端 AuthRequestDecryptionFilter + AuthCryptoService）。
 *
 * 协议要点（见 docs/API.md「认证请求加密」）：
 * - GET /api/auth/crypto-key 未启用时返回 404 → 自动回落明文（兼容旧部署）。
 * - 公钥 PEM（X.509/PKIX）指纹必须与响应中的 publicKeyFingerprint 一致；首次信任后 TOFU 缓存，
 *   后续指纹变化必须拒绝请求，防止公钥被替换。
 * - AAD 必须按 keyId,requestId,timestamp,path **字段顺序**序列化为紧凑 JSON（无空格/换行）。
 * - 客户端每次请求生成唯一 requestId；业务校验失败也会消耗该 ID，重试必须换新 ID。
 */
import type { AuthCryptoKey, AuthEnvelope } from '@/types/api';

/** TOFU 指纹缓存键（沿用旧 Web 端键名，避免已建立信任的浏览器重新提示） */
const TRUSTED_FINGERPRINT_KEY = 'ct_auth_key_fingerprint';

const ALGORITHM = 'AES-256-GCM+RSA-OAEP-256' as const;
const RSA_OAEP = { name: 'RSA-OAEP', hash: 'SHA-256' } as const;

export function bytesToBase64(bytes: Uint8Array): string {
  let binary = '';
  bytes.forEach((byte) => {
    binary += String.fromCharCode(byte);
  });
  return btoa(binary);
}

export function base64ToBytes(value: string): Uint8Array {
  return Uint8Array.from(atob(value), (char) => char.charCodeAt(0));
}

/** 去掉 PEM 头尾与所有空白，得到 DER 字节 */
export function pemToBytes(pem: string): Uint8Array {
  const raw = String(pem || '');
  if (!/-----BEGIN [^-]+-----/.test(raw)) {
    // 后端若把 file:/path 配置原样下发会走到这里，给出可读错误而不是 atob 异常
    throw new Error('登录加密公钥格式无效，请联系管理员检查 APP_AUTH_CRYPTO_PUBLIC_KEY 配置');
  }
  const body = raw.replace(/-----BEGIN [^-]+-----|-----END [^-]+-----|\s/g, '');
  return base64ToBytes(body);
}

/** 公钥指纹：'SHA-256:' + 公钥 DER 的 SHA-256 十六进制（小写） */
export async function sha256Fingerprint(bytes: Uint8Array): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', bytes as unknown as BufferSource);
  return (
    'SHA-256:' +
    Array.from(new Uint8Array(digest))
      .map((byte) => byte.toString(16).padStart(2, '0'))
      .join('')
  );
}

/**
 * AAD 序列化：字段顺序固定为 keyId → requestId → timestamp → path。
 * 后端使用 LinkedHashMap + Jackson 序列化，等价紧凑 JSON。
 */
export function buildAad(keyId: string, requestId: string, timestamp: string, path: string): string {
  return JSON.stringify({ keyId, requestId, timestamp, path });
}

function readTrustedFingerprint(): string | null {
  try {
    return localStorage.getItem(TRUSTED_FINGERPRINT_KEY);
  } catch {
    return null;
  }
}

function writeTrustedFingerprint(fingerprint: string) {
  try {
    localStorage.setItem(TRUSTED_FINGERPRINT_KEY, fingerprint);
  } catch {
    /* 隐私模式不可写时仅内存校验（不缓存，下次仍校验响应指纹） */
  }
}

/**
 * 拉取并校验公钥：404 表示后端未启用加密（返回 null → 明文回落）。
 * 指纹不匹配或 TOFU 指纹漂移时抛错，阻止凭据外泄。
 */
export async function getAuthCryptoKey(): Promise<AuthCryptoKey | null> {
  const resp = await fetch('/api/auth/crypto-key', { cache: 'no-store' });
  if (resp.status === 404) return null;
  if (!resp.ok) throw new Error('获取登录加密公钥失败');
  const key = (await resp.json()) as AuthCryptoKey;

  const fingerprint = await sha256Fingerprint(pemToBytes(key.publicKey));
  if (fingerprint !== key.publicKeyFingerprint) throw new Error('登录加密公钥指纹校验失败');

  // TOFU：首次信任并固定指纹；后续变化一律拒绝（需重新部署客户端 / 清理浏览器信任）
  const previous = readTrustedFingerprint();
  if (previous && previous !== fingerprint) {
    throw new Error('登录加密公钥已变化，请重新部署客户端');
  }
  writeTrustedFingerprint(fingerprint);

  return { ...key, publicKeyFingerprint: fingerprint };
}

/**
 * 构造加密信封：随机 32 字节 AES 密钥 + 12 字节 IV，
 * 用公钥以 RSA-OAEP-SHA256 加密 AES 密钥，密文与 GCM tag 拆分为独立字段。
 */
export async function encryptAuthPayload(
  path: string,
  payload: Record<string, unknown>,
  key: AuthCryptoKey,
): Promise<AuthEnvelope> {
  const requestId = crypto.randomUUID();
  const timestamp = new Date().toISOString();
  const aad = buildAad(key.keyId, requestId, timestamp, path);

  const aesKey = crypto.getRandomValues(new Uint8Array(32));
  const iv = crypto.getRandomValues(new Uint8Array(12));

  const cryptoKey = await crypto.subtle.importKey('raw', aesKey as unknown as BufferSource, 'AES-GCM', false, [
    'encrypt',
  ]);
  const encrypted = await crypto.subtle.encrypt(
    {
      name: 'AES-GCM',
      iv: iv as unknown as BufferSource,
      additionalData: new TextEncoder().encode(aad) as unknown as BufferSource,
      tagLength: 128,
    },
    cryptoKey,
    new TextEncoder().encode(JSON.stringify(payload)) as unknown as BufferSource,
  );

  const rsaKey = await crypto.subtle.importKey(
    'spki',
    pemToBytes(key.publicKey) as unknown as BufferSource,
    RSA_OAEP,
    false,
    ['encrypt'],
  );
  const encryptedKey = await crypto.subtle.encrypt(
    { name: 'RSA-OAEP' },
    rsaKey,
    aesKey as unknown as BufferSource,
  );

  const cipher = new Uint8Array(encrypted);
  const ciphertext = cipher.slice(0, -16);
  const authTag = cipher.slice(-16);

  return {
    version: 1,
    keyId: key.keyId,
    algorithm: ALGORITHM,
    requestId,
    timestamp,
    path,
    iv: bytesToBase64(iv),
    encryptedKey: bytesToBase64(new Uint8Array(encryptedKey)),
    ciphertext: bytesToBase64(ciphertext),
    authTag: bytesToBase64(authTag),
  };
}

/**
 * 提交前的载荷准备：启用加密时返回信封，未启用时原样返回明文。
 * 明文回落必须逐字段保留原 payload，不能补字段（后端会拒绝含 email/password 的信封）。
 */
export async function submitAuthPayload(
  path: string,
  payload: Record<string, unknown>,
): Promise<Record<string, unknown>> {
  const key = await getAuthCryptoKey();
  return key ? (encryptAuthPayload(path, payload, key) as unknown as Record<string, unknown>) : payload;
}
