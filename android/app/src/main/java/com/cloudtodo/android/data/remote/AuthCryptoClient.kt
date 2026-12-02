package com.cloudtodo.android.data.remote

import com.cloudtodo.android.data.remote.dto.AuthRequest
import com.cloudtodo.android.data.remote.dto.CryptoKeyDto
import com.cloudtodo.android.data.remote.dto.EncryptedAuthRequest
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import kotlinx.serialization.json.JsonPrimitive
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.SignatureException
import java.security.spec.MGF1ParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.time.Instant
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec

/**
 * 登录/注册请求加密：先取公钥并校验 SHA-256 指纹，再生成一次性 AES 密钥加密凭据。
 * HTTPS 证书校验沿用 OkHttp 默认实现；本类不参与信任链配置，也不记录明文或密钥。
 */
class AuthCryptoClient(
    private val api: ApiService,
    private val json: Json,
) {
    suspend fun encrypt(request: AuthRequest, path: String): EncryptedAuthRequest {
        val key = fetchVerifiedKey()
        val timestamp = Instant.now().toString()
        return encrypt(request, path, key, timestamp, UUID_FACTORY.get())
    }

    suspend fun fetchVerifiedKey(): VerifiedCryptoKey = verifyKey(api.getCryptoKey(), Instant.now())

    /**
     * 仅 crypto-key 的 HTTP 404 表示服务端未启用加密，允许回退明文。
     * 网络故障、公钥/指纹校验失败等均抛出，绝不静默降级泄露认证凭据。
     */
    suspend fun encryptOrNullIfDisabled(request: AuthRequest, path: String): EncryptedAuthRequest? = try {
        encrypt(request, path)
    } catch (e: HttpException) {
        if (e.code() == 404) null else throw e
    }

    companion object {
        const val KEY_ALGORITHM = "RSA-OAEP-256"
        const val ENVELOPE_ALGORITHM = "AES-256-GCM+RSA-OAEP-256"
        const val AUTH_PATH_LOGIN = "/api/auth/login"
        const val AUTH_PATH_REGISTER = "/api/auth/register"

        private const val RSA_TRANSFORMATION = "RSA/ECB/OAEPWithSHA-256AndMGF1Padding"
        private val OAEP_SPEC = OAEPParameterSpec(
            "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpec.DEFAULT,
        )
        private val secureRandom = SecureRandom()
        private val UUID_FACTORY = { java.util.UUID.randomUUID().toString() }

        /** 指纹比较使用固定时间算法，避免在比较过程中泄露匹配前缀长度。 */
        internal fun verifyKey(key: CryptoKeyDto, now: Instant = Instant.now()): VerifiedCryptoKey {
            require(key.algorithm == KEY_ALGORITHM) { "不支持的公钥算法：${key.algorithm}" }
            require(key.keyId.isNotBlank()) { "公钥响应缺少 keyId" }
            val expiresAt = runCatching { Instant.parse(key.expiresAt) }.getOrElse {
                throw IllegalArgumentException("公钥过期时间格式不正确", it)
            }
            require(now.isBefore(expiresAt)) { "服务器公钥已过期，请稍后重试" }
            val publicKey = parsePublicKey(key.publicKey)
            val fingerprint = fingerprint(publicKey)
            require(messageDigestEquals(fingerprint, key.publicKeyFingerprint)) {
                "服务器公钥指纹校验失败，已拒绝加密认证凭据"
            }
            return VerifiedCryptoKey(key.keyId, publicKey, expiresAt)
        }

        internal fun parsePublicKey(pem: String): PublicKey {
            val normalized = pem.replace("\\r", "").replace("\\n", "\n")
            val body = buildString {
                val start = normalized.indexOf("-----BEGIN PUBLIC KEY-----")
                require(start >= 0) { "公钥不是 X.509 PEM 格式" }
                val end = normalized.indexOf("-----END PUBLIC KEY-----", start)
                require(end > start) { "公钥 PEM 缺少结束标记" }
                append(normalized.substring(start + "-----BEGIN PUBLIC KEY-----".length, end))
            }.filterNot { it.isWhitespace() }
            val der = Base64.getDecoder().decode(body)
            val key = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(der))
            require(key.algorithm == "RSA") { "公钥不是 RSA 密钥" }
            return key
        }

        internal fun fingerprint(publicKey: PublicKey): String {
            val hex = MessageDigest.getInstance("SHA-256").digest(publicKey.encoded)
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            return "SHA-256:$hex"
        }

        private fun messageDigestEquals(expected: String, supplied: String): Boolean {
            val a = expected.toByteArray(StandardCharsets.UTF_8)
            val b = supplied.toByteArray(StandardCharsets.UTF_8)
            return MessageDigest.isEqual(a, b)
        }

        /** 返回新生成的随机 requestId，测试可注入固定值验证信封字段。 */
        internal fun encrypt(
            request: AuthRequest,
            path: String,
            key: VerifiedCryptoKey,
            timestamp: String = Instant.now().toString(),
            requestId: String = UUID_FACTORY.get(),
        ): EncryptedAuthRequest {
            require(path == AUTH_PATH_LOGIN || path == AUTH_PATH_REGISTER) { "不支持的认证路径：$path" }
            require(key.keyId.isNotBlank()) { "公钥 keyId 不能为空" }
            val aesKey = ByteArray(32).also(secureRandom::nextBytes)
            val iv = ByteArray(12).also(secureRandom::nextBytes)
            val aad = buildAad(key.keyId, requestId, timestamp, path).toByteArray(StandardCharsets.UTF_8)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(128, iv))
            cipher.updateAAD(aad)
            val encrypted = cipher.doFinal(json.encodeToString(AuthRequest.serializer(), request).toByteArray(StandardCharsets.UTF_8))
            val wrapped = Cipher.getInstance(RSA_TRANSFORMATION).run {
                init(Cipher.ENCRYPT_MODE, key.publicKey, OAEP_SPEC)
                doFinal(aesKey)
            }
            return EncryptedAuthRequest(
                keyId = key.keyId,
                requestId = requestId,
                timestamp = timestamp,
                path = path,
                iv = Base64.getEncoder().encodeToString(iv),
                encryptedKey = Base64.getEncoder().encodeToString(wrapped),
                ciphertext = Base64.getEncoder().encodeToString(encrypted.copyOfRange(0, encrypted.size - 16)),
                authTag = Base64.getEncoder().encodeToString(encrypted.copyOfRange(encrypted.size - 16, encrypted.size)),
            )
        }

        /** AAD 必须由字段名字面量和 JSON 转义值按协议顺序手工拼接，禁止依赖 serializer 顺序。 */
        internal fun buildAad(keyId: String, requestId: String, timestamp: String, path: String): String =
            "{\"keyId\":${JsonPrimitive(keyId)},\"requestId\":${JsonPrimitive(requestId)}," +
                "\"timestamp\":${JsonPrimitive(timestamp)},\"path\":${JsonPrimitive(path)}}"

        /** 仅供 JVM 测试还原信封，服务端用相同 AAD 和 RSA 私钥完成解密。 */
        internal fun decrypt(
            envelope: EncryptedAuthRequest,
            privateKey: PrivateKey,
            expectedKeyId: String = envelope.keyId,
        ): String {
            require(envelope.version == 1) { "不支持的信封版本" }
            require(envelope.algorithm == ENVELOPE_ALGORITHM) { "不支持的信封算法" }
            require(envelope.keyId == expectedKeyId) { "信封 keyId 不匹配" }
            val aesKey = Cipher.getInstance(RSA_TRANSFORMATION).run {
                init(Cipher.DECRYPT_MODE, privateKey, OAEP_SPEC)
                doFinal(Base64.getDecoder().decode(envelope.encryptedKey))
            }
            require(aesKey.size == 32) { "解包后的 AES 密钥长度不是 32 字节" }
            val iv = Base64.getDecoder().decode(envelope.iv)
            val tag = Base64.getDecoder().decode(envelope.authTag)
            require(iv.size == 12) { "GCM IV 长度不是 12 字节" }
            require(tag.size == 16) { "GCM 认证标签长度不是 16 字节" }
            val ciphertext = Base64.getDecoder().decode(envelope.ciphertext) + tag
            val aad = buildAad(envelope.keyId, envelope.requestId, envelope.timestamp, envelope.path)
                .toByteArray(StandardCharsets.UTF_8)
            return try {
                val plaintext = Cipher.getInstance("AES/GCM/NoPadding").run {
                    init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(tag.size * 8, iv))
                    updateAAD(aad)
                    doFinal(ciphertext)
                }
                String(plaintext, StandardCharsets.UTF_8)
            } catch (e: Exception) {
                throw SignatureException("认证信封校验失败：内容或 AAD 已被篡改").initCause(e)
            }
        }
    }
}

data class VerifiedCryptoKey(
    val keyId: String,
    val publicKey: PublicKey,
    val expiresAt: Instant,
)
