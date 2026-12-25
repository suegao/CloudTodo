package com.cloudtodo.service;

import com.cloudtodo.config.AuthCryptoProperties;
import com.cloudtodo.exception.UnauthorizedException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

/** RSA-OAEP + AES-GCM 认证信封加解密；AAD 字段顺序属于客户端协议。 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthCryptoService {
    public static final String ALGORITHM = "AES-256-GCM+RSA-OAEP-256";
    private final AuthCryptoProperties properties;
    private final ObjectMapper objectMapper;
    private PublicKey publicKey;
    private PrivateKey privateKey;
    /** 实际加载后的公钥 PEM（支持 public-key 配置为 file:/path，客户端需要拿到 PEM 本身） */
    private String publicKeyPem;

    @PostConstruct
    public void init() {
        if (!properties.isEnabled()) return;
        if (properties.getPublicKey() == null || properties.getPublicKey().isBlank()
                || properties.getPrivateKey() == null || properties.getPrivateKey().isBlank()
                || properties.getFingerprint() == null || properties.getFingerprint().isBlank()) {
            throw new IllegalStateException("启用认证加密时必须配置 public-key/private-key/fingerprint");
        }
        if (!"memory".equalsIgnoreCase(properties.getReplayCacheType())) {
            throw new IllegalStateException("不支持的认证加密 replay-cache-type，仅支持 memory");
        }
        try {
            KeyFactory factory = KeyFactory.getInstance("RSA");
            String publicPem = readKey(properties.getPublicKey());
            publicKey = factory.generatePublic(new X509EncodedKeySpec(decodePem(publicPem, "PUBLIC KEY")));
            publicKeyPem = publicPem;
            privateKey = factory.generatePrivate(new PKCS8EncodedKeySpec(decodePem(readKey(properties.getPrivateKey()), "PRIVATE KEY")));
            if (((java.security.interfaces.RSAPublicKey) publicKey).getModulus().bitLength() < 2048
                    || ((java.security.interfaces.RSAPrivateKey) privateKey).getModulus().bitLength() < 2048) {
                throw new IllegalArgumentException("RSA 密钥长度必须至少 2048 位");
            }
            String actual = fingerprint(publicKey);
            if (!actual.equals(properties.getFingerprint())) {
                throw new IllegalStateException("认证加密公钥指纹与配置不一致");
            }
        } catch (RuntimeException e) {
            throw new IllegalStateException("认证加密密钥配置无效", e);
        } catch (Exception e) {
            throw new IllegalStateException("认证加密密钥配置无效", e);
        }
    }

    public Map<String, Object> keyInfo(String keyId) {
        // 返回加载后的 PEM；public-key 配置为 file:/path 时不能把配置值直接下发给客户端
        String pem = publicKeyPem != null ? publicKeyPem : properties.getPublicKey();
        return Map.of("keyId", keyId, "algorithm", ALGORITHM, "publicKey", pem,
                "publicKeyFingerprint", properties.getFingerprint(), "issuedAt", Instant.now().toString(),
                "expiresAt", Instant.now().plusSeconds(properties.getReplayTtlSeconds()).toString());
    }

    public String decrypt(String body, String keyId, String actualPath) {
        if (!properties.isEnabled()) throw badRequest();
        try {
            Map<String, Object> envelope = objectMapper.readValue(body, Map.class);
            if (!"1".equals(String.valueOf(envelope.get("version")))
                    || !keyId.equals(envelope.get("keyId"))
                    || !ALGORITHM.equals(envelope.get("algorithm"))
                    || !actualPath.equals(envelope.get("path"))) throw badRequest();
            Instant timestamp = Instant.parse(String.valueOf(envelope.get("timestamp")));
            long skew = Math.abs(java.time.Duration.between(timestamp, Instant.now()).getSeconds());
            if (skew > properties.getTimestampSkewSeconds()) throw badRequest();
            Map<String, Object> aadMap = new LinkedHashMap<>();
            aadMap.put("keyId", envelope.get("keyId"));
            aadMap.put("requestId", envelope.get("requestId"));
            aadMap.put("timestamp", envelope.get("timestamp"));
            aadMap.put("path", envelope.get("path"));
            byte[] aad = objectMapper.writeValueAsBytes(aadMap);
            Cipher rsa = Cipher.getInstance("RSA/ECB/OAEPPadding");
            rsa.init(Cipher.DECRYPT_MODE, privateKey, new OAEPParameterSpec(
                    "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT));
            byte[] aesKey = rsa.doFinal(Base64.getDecoder().decode(String.valueOf(envelope.get("encryptedKey"))));
            if (aesKey.length != 32) throw badRequest();
            Cipher aes = Cipher.getInstance("AES/GCM/NoPadding");
            byte[] iv = Base64.getDecoder().decode(String.valueOf(envelope.get("iv")));
            if (iv.length != 12) throw badRequest();
            aes.init(Cipher.DECRYPT_MODE, new SecretKeySpec(aesKey, "AES"), new GCMParameterSpec(128, iv));
            aes.updateAAD(aad);
            byte[] cipher = Base64.getDecoder().decode(String.valueOf(envelope.get("ciphertext")));
            byte[] tag = Base64.getDecoder().decode(String.valueOf(envelope.get("authTag")));
            if (tag.length != 16) throw badRequest();
            byte[] cipherAndTag = java.util.Arrays.copyOf(cipher, cipher.length + tag.length);
            System.arraycopy(tag, 0, cipherAndTag, cipher.length, tag.length);
            byte[] plain = aes.doFinal(cipherAndTag);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (UnauthorizedException e) {
            throw e;
        } catch (Exception e) {
            log.warn("认证请求解密失败 path={}", actualPath);
            throw badRequest();
        }
    }

    /** 测试与客户端参考实现：字段顺序固定为 keyId,requestId,timestamp,path。 */
    public Map<String, Object> encrypt(String plain, String keyId, String requestId, String path) {
        if (!properties.isEnabled()) throw badRequest();
        try {
            String timestamp = Instant.now().toString();
            Map<String, Object> aadMap = new LinkedHashMap<>();
            aadMap.put("keyId", keyId); aadMap.put("requestId", requestId);
            aadMap.put("timestamp", timestamp); aadMap.put("path", path);
            byte[] aad = objectMapper.writeValueAsBytes(aadMap);
            byte[] key = new byte[32]; new SecureRandom().nextBytes(key);
            byte[] iv = new byte[12]; new SecureRandom().nextBytes(iv);
            Cipher aes = Cipher.getInstance("AES/GCM/NoPadding");
            aes.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
            aes.updateAAD(aad);
            byte[] cipherAndTag = aes.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            int tagLength = 16;
            Cipher rsa = Cipher.getInstance("RSA/ECB/OAEPPadding");
            rsa.init(Cipher.ENCRYPT_MODE, publicKey, new OAEPParameterSpec(
                    "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT));
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("version", 1); out.put("keyId", keyId); out.put("algorithm", ALGORITHM);
            out.put("requestId", requestId); out.put("timestamp", timestamp); out.put("path", path);
            out.put("iv", Base64.getEncoder().encodeToString(iv));
            out.put("encryptedKey", Base64.getEncoder().encodeToString(rsa.doFinal(key)));
            out.put("ciphertext", Base64.getEncoder().encodeToString(
                    java.util.Arrays.copyOfRange(cipherAndTag, 0, cipherAndTag.length - tagLength)));
            out.put("authTag", Base64.getEncoder().encodeToString(
                    java.util.Arrays.copyOfRange(cipherAndTag, cipherAndTag.length - tagLength, cipherAndTag.length)));
            return out;
        } catch (Exception e) {
            throw new IllegalStateException("认证请求加密失败", e);
        }
    }

    public String fingerprint(PublicKey key) throws Exception {
        return "SHA-256:" + HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(key.getEncoded()));
    }

    private String readKey(String value) throws java.io.IOException {
        if (value.startsWith("file:")) return java.nio.file.Files.readString(java.nio.file.Path.of(value.substring(5)));
        return value;
    }

    private byte[] decodePem(String pem, String type) {
        String normalized = pem.replace("-----BEGIN " + type + "-----", "")
                .replace("-----END " + type + "-----", "").replaceAll("\\s", "");
        return Base64.getDecoder().decode(normalized);
    }

    private UnauthorizedException badRequest() {
        return new UnauthorizedException("认证请求无效", HttpStatus.BAD_REQUEST);
    }
}
