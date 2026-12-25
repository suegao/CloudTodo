import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { constants, generateKeyPairSync, privateDecrypt } from 'node:crypto';
import {
  base64ToBytes,
  buildAad,
  bytesToBase64,
  encryptAuthPayload,
  getAuthCryptoKey,
  pemToBytes,
  sha256Fingerprint,
  submitAuthPayload,
} from '@/lib/auth-crypto';
import type { AuthCryptoKey, AuthEnvelope } from '@/types/api';

function makeKeyPair() {
  const { publicKey, privateKey } = generateKeyPairSync('rsa', { modulusLength: 2048 });
  const spki = publicKey.export({ type: 'spki', format: 'der' }) as Buffer;
  const body = spki.toString('base64').match(/.{1,64}/g)?.join('\n') || '';
  const pem = `-----BEGIN PUBLIC KEY-----\n${body}\n-----END PUBLIC KEY-----`;
  const privatePem = privateKey.export({ type: 'pkcs8', format: 'pem' }) as string;
  return { spki, pem, privatePem };
}

function concat(a: Uint8Array, b: Uint8Array): Uint8Array {
  const out = new Uint8Array(a.length + b.length);
  out.set(a, 0);
  out.set(b, a.length);
  return out;
}

async function decryptEnvelope(envelope: AuthEnvelope, privatePem: string): Promise<string> {
  // 1) RSA-OAEP-SHA256 解密 AES 密钥
  const aesKeyRaw = privateDecrypt(
    {
      key: privatePem,
      padding: constants.RSA_PKCS1_OAEP_PADDING,
      oaepHash: 'sha256',
    },
    Buffer.from(envelope.encryptedKey, 'base64'),
  );
  expect(aesKeyRaw.length).toBe(32);
  // 2) 按协议字段顺序重建 AAD
  const aad = buildAad(envelope.keyId, envelope.requestId, envelope.timestamp, envelope.path);
  const aesKey = await crypto.subtle.importKey(
    'raw',
    aesKeyRaw as unknown as BufferSource,
    'AES-GCM',
    false,
    ['decrypt'],
  );
  const combined = concat(base64ToBytes(envelope.ciphertext), base64ToBytes(envelope.authTag));
  const plain = await crypto.subtle.decrypt(
    {
      name: 'AES-GCM',
      iv: base64ToBytes(envelope.iv) as unknown as BufferSource,
      additionalData: new TextEncoder().encode(aad) as unknown as BufferSource,
      tagLength: 128,
    },
    aesKey,
    combined as unknown as BufferSource,
  );
  return new TextDecoder().decode(plain);
}

function installLocalStorage() {
  const store = new Map<string, string>();
  const mock = {
    getItem: (k: string) => (store.has(k) ? store.get(k)! : null),
    setItem: (k: string, v: string) => void store.set(k, String(v)),
    removeItem: (k: string) => void store.delete(k),
    clear: () => store.clear(),
  };
  (globalThis as unknown as { localStorage: Storage }).localStorage = mock as unknown as Storage;
  return store;
}

function mockCryptoKeyFetch(info: Partial<AuthCryptoKey> & { publicKey: string; publicKeyFingerprint: string }) {
  const originalFetch = globalThis.fetch;
  (globalThis as unknown as { fetch: typeof fetch }).fetch = (async () => ({
    status: 200,
    ok: true,
    json: async () => ({
      keyId: 'default',
      algorithm: 'AES-256-GCM+RSA-OAEP-256',
      issuedAt: new Date().toISOString(),
      expiresAt: new Date().toISOString(),
      ...info,
    }),
  })) as unknown as typeof fetch;
  return () => {
    (globalThis as unknown as { fetch: typeof fetch }).fetch = originalFetch;
  };
}

describe('auth-crypto 信封加密（对齐 AuthRequestDecryptionFilter）', () => {
  let store: Map<string, string>;

  beforeEach(() => {
    store = installLocalStorage();
  });

  afterEach(() => {
    (globalThis as unknown as { localStorage?: Storage }).localStorage = undefined;
  });

  it('AAD 按 keyId → requestId → timestamp → path 顺序序列化为紧凑 JSON', () => {
    const aad = buildAad('default', 'req-1', '2026-12-23T08:00:00.000Z', '/api/auth/login');
    expect(aad).toBe(
      '{"keyId":"default","requestId":"req-1","timestamp":"2026-12-23T08:00:00.000Z","path":"/api/auth/login"}',
    );
    expect(aad.includes(' ')).toBe(false);
  });

  it('信封结构完整，可用私钥按协议解密回原业务 JSON', async () => {
    const { spki, pem, privatePem } = makeKeyPair();
    const fingerprint = await sha256Fingerprint(spki);
    expect(fingerprint).toMatch(/^SHA-256:[0-9a-f]{64}$/);

    const key: AuthCryptoKey = {
      keyId: 'default',
      algorithm: 'AES-256-GCM+RSA-OAEP-256',
      publicKey: pem,
      publicKeyFingerprint: fingerprint,
      issuedAt: new Date().toISOString(),
      expiresAt: new Date().toISOString(),
    };
    const payload = { email: 'a@b.com', password: 'secret123' };
    const envelope = await encryptAuthPayload('/api/auth/login', payload, key);

    expect(envelope.version).toBe(1);
    expect(envelope.keyId).toBe('default');
    expect(envelope.algorithm).toBe('AES-256-GCM+RSA-OAEP-256');
    expect(envelope.path).toBe('/api/auth/login');
    expect(envelope.requestId).toMatch(/^[0-9a-f-]{36}$/);
    expect(base64ToBytes(envelope.iv).length).toBe(12);
    expect(base64ToBytes(envelope.authTag).length).toBe(16);
    // 信封内不得出现明文字段，否则会被后端过滤器直接拒绝
    const raw = JSON.stringify(envelope);
    expect(raw.includes('a@b.com')).toBe(false);
    expect(raw.includes('secret123')).toBe(false);
    expect((envelope as unknown as Record<string, unknown>).email).toBeUndefined();

    const decrypted = await decryptEnvelope(envelope, privatePem);
    expect(JSON.parse(decrypted)).toEqual(payload);
  });

  it('每次请求生成唯一 requestId，AAD 篡改（换 path）会导致解密失败', async () => {
    const { spki, pem, privatePem } = makeKeyPair();
    const fingerprint = await sha256Fingerprint(spki);
    const key: AuthCryptoKey = {
      keyId: 'default',
      algorithm: 'AES-256-GCM+RSA-OAEP-256',
      publicKey: pem,
      publicKeyFingerprint: fingerprint,
      issuedAt: new Date().toISOString(),
      expiresAt: new Date().toISOString(),
    };
    const a = await encryptAuthPayload('/api/auth/login', { email: 'x@y.com', password: 'p' }, key);
    const b = await encryptAuthPayload('/api/auth/login', { email: 'x@y.com', password: 'p' }, key);
    expect(a.requestId).not.toBe(b.requestId);

    // 跨接口重放：path 被改写后 AAD 不一致，GCM 解密必须失败
    const tampered: AuthEnvelope = { ...a, path: '/api/auth/register' };
    await expect(decryptEnvelope(tampered, privatePem)).rejects.toBeTruthy();
  });

  it('公钥指纹不匹配时拒绝（防止中间人替换公钥）', async () => {
    const { pem } = makeKeyPair();
    const restore = mockCryptoKeyFetch({ publicKey: pem, publicKeyFingerprint: 'SHA-256:' + '0'.repeat(64) });
    try {
      await expect(getAuthCryptoKey()).rejects.toThrow('登录加密公钥指纹校验失败');
    } finally {
      restore();
    }
  });

  it('TOFU：首次信任并缓存指纹，指纹变化后拒绝请求', async () => {
    const first = makeKeyPair();
    const firstFp = await sha256Fingerprint(first.spki);
    let restore = mockCryptoKeyFetch({ publicKey: first.pem, publicKeyFingerprint: firstFp });
    try {
      const key = await getAuthCryptoKey();
      expect(key?.publicKeyFingerprint).toBe(firstFp);
      expect(store.get('ct_auth_key_fingerprint')).toBe(firstFp);
    } finally {
      restore();
    }

    const second = makeKeyPair();
    const secondFp = await sha256Fingerprint(second.spki);
    restore = mockCryptoKeyFetch({ publicKey: second.pem, publicKeyFingerprint: secondFp });
    try {
      await expect(getAuthCryptoKey()).rejects.toThrow('登录加密公钥已变化');
    } finally {
      restore();
    }
  });

  it('后端未启用加密（crypto-key 404）时 submitAuthPayload 原样回落明文', async () => {
    const originalFetch = globalThis.fetch;
    (globalThis as unknown as { fetch: typeof fetch }).fetch = (async () => ({
      status: 404,
      ok: false,
    })) as unknown as typeof fetch;
    try {
      const payload = { email: 'a@b.com', password: 'secret123' };
      const body = await submitAuthPayload('/api/auth/login', payload);
      expect(body).toBe(payload);
      expect(store.get('ct_auth_key_fingerprint')).toBeUndefined();
    } finally {
      (globalThis as unknown as { fetch: typeof fetch }).fetch = originalFetch;
    }
  });

  it('启用加密时 submitAuthPayload 返回信封而非明文字段', async () => {
    const { spki, pem } = makeKeyPair();
    const fp = await sha256Fingerprint(spki);
    const restore = mockCryptoKeyFetch({ publicKey: pem, publicKeyFingerprint: fp });
    try {
      const body = await submitAuthPayload('/api/auth/register', {
        email: 'a@b.com',
        password: 'secret123',
        displayName: '张三',
      });
      expect(body.version).toBe(1);
      expect(body.path).toBe('/api/auth/register');
      expect(body.email).toBeUndefined();
      expect(body.password).toBeUndefined();
      expect(typeof body.ciphertext).toBe('string');
    } finally {
      restore();
    }
  });

  it('PEM 解析与 Base64 往返一致', () => {
    const bytes = new Uint8Array([1, 2, 3, 250, 251, 252]);
    const pem = `-----BEGIN PUBLIC KEY-----\n${bytesToBase64(bytes)}\n-----END PUBLIC KEY-----`;
    expect(Array.from(pemToBytes(pem))).toEqual(Array.from(bytes));
  });
});
