package com.cloudtodo.android

import com.cloudtodo.android.data.remote.AuthCryptoClient
import com.cloudtodo.android.data.remote.dto.AuthRequest
import com.cloudtodo.android.data.remote.dto.CryptoKeyDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.SignatureException
import java.security.spec.MGF1ParameterSpec
import java.time.Instant
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource

class AuthCryptoClientTest {
    private val rsa = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
    private val publicPem = "-----BEGIN PUBLIC KEY-----\n" +
        Base64.getEncoder().encodeToString(rsa.public.encoded) + "\n-----END PUBLIC KEY-----\n"
    private val key = CryptoKeyDto(
        keyId = "key-20261202",
        algorithm = AuthCryptoClient.KEY_ALGORITHM,
        publicKey = publicPem,
        publicKeyFingerprint = AuthCryptoClient.fingerprint(rsa.public),
        issuedAt = "2026-12-01T00:00:00Z",
        expiresAt = "2026-12-02T23:59:59Z",
    )

    @Test
    fun `公钥指纹匹配时接受 X509 PEM`() {
        val verified = AuthCryptoClient.verifyKey(key, Instant.parse("2026-12-02T12:00:00Z"))
        assertEquals(key.keyId, verified.keyId)
        assertEquals(rsa.public, verified.publicKey)
    }

    @Test
    fun `指纹不匹配时拒绝公钥`() {
        val forged = key.copy(publicKeyFingerprint = "SHA-256:" + "00".repeat(32))
        assertThrows(IllegalArgumentException::class.java) {
            AuthCryptoClient.verifyKey(forged, Instant.parse("2026-12-02T12:00:00Z"))
        }
    }

    @Test
    fun `过期公钥和不支持的算法均被拒绝`() {
        assertThrows(IllegalArgumentException::class.java) {
            AuthCryptoClient.verifyKey(key, Instant.parse("2026-12-03T00:00:00Z"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            AuthCryptoClient.verifyKey(key.copy(algorithm = "RSA"), Instant.parse("2026-12-02T12:00:00Z"))
        }
    }

    @Test
    fun `登录注册请求加解密往返且信封字段符合协议`() {
        listOf(AuthCryptoClient.AUTH_PATH_LOGIN, AuthCryptoClient.AUTH_PATH_REGISTER).forEach { path ->
            val auth = AuthRequest("user@example.com", "P@ss\"中文\\word", "测试用户")
            val envelope = AuthCryptoClient.encrypt(
                auth, path,
                AuthCryptoClient.VerifiedCryptoKey(key.keyId, rsa.public, Instant.parse(key.expiresAt)),
                "2026-12-02T12:00:00Z", "11111111-2222-3333-4444-555555555555",
            )
            assertEquals(1, envelope.version)
            assertEquals(AuthCryptoClient.ENVELOPE_ALGORITHM, envelope.algorithm)
            assertEquals(path, envelope.path)
            assertEquals(12, Base64.getDecoder().decode(envelope.iv).size)
            assertEquals(16, Base64.getDecoder().decode(envelope.authTag).size)
            assertEquals(256, Base64.getDecoder().decode(envelope.encryptedKey).size)
            val plaintext = AuthCryptoClient.decrypt(envelope, rsa.private)
            assertEquals("{\"email\":\"user@example.com\",\"password\":\"P@ss\\\"中文\\\\word\",\"displayName\":\"测试用户\"}", plaintext)
        }
    }

    @Test
    fun `认证 AAD 路径带前导斜杠`() {
        assertEquals("/api/auth/login", AuthCryptoClient.AUTH_PATH_LOGIN)
        assertEquals("/api/auth/register", AuthCryptoClient.AUTH_PATH_REGISTER)
    }

    @Test
    fun `AAD 严格字段顺序并正确转义`() {
        assertEquals(
            "{\"keyId\":\"k\\\"1\",\"requestId\":\"r\",\"timestamp\":\"t\",\"path\":\"p\"}",
            AuthCryptoClient.buildAad("k\"1", "r", "t", "p"),
        )
    }

    @Test
    fun `密文或 AAD 篡改均拒绝`() {
        val verified = AuthCryptoClient.VerifiedCryptoKey(key.keyId, rsa.public, Instant.parse(key.expiresAt))
        val original = AuthCryptoClient.encrypt(
            AuthRequest("user@example.com", "secret"), AuthCryptoClient.AUTH_PATH_LOGIN, verified,
        )
        val changedBytes = Base64.getDecoder().decode(original.ciphertext)
        changedBytes[0] = (changedBytes[0].toInt() xor 1).toByte()
        val changedCiphertext = original.copy(ciphertext = Base64.getEncoder().encodeToString(changedBytes))
        assertThrows(SignatureException::class.java) { AuthCryptoClient.decrypt(changedCiphertext, rsa.private) }
        assertThrows(SignatureException::class.java) {
            AuthCryptoClient.decrypt(original.copy(path = AuthCryptoClient.AUTH_PATH_REGISTER), rsa.private)
        }
        assertThrows(SignatureException::class.java) {
            AuthCryptoClient.decrypt(original.copy(timestamp = "2026-12-02T12:00:01Z"), rsa.private)
        }
    }

    @Test
    fun `两次加密使用不同随机密钥和 IV`() {
        val verified = AuthCryptoClient.VerifiedCryptoKey(key.keyId, rsa.public, Instant.parse(key.expiresAt))
        val auth = AuthRequest("user@example.com", "secret")
        val first = AuthCryptoClient.encrypt(auth, AuthCryptoClient.AUTH_PATH_LOGIN, verified)
        val second = AuthCryptoClient.encrypt(auth, AuthCryptoClient.AUTH_PATH_LOGIN, verified)
        assertFalse(first.iv == second.iv)
        assertFalse(first.encryptedKey == second.encryptedKey)
        assertFalse(first.requestId == second.requestId)
    }

    @Test
    fun `RSA 解包使用 SHA256 和 MGF1 SHA256`() {
        val verified = AuthCryptoClient.VerifiedCryptoKey(key.keyId, rsa.public, Instant.parse(key.expiresAt))
        val envelope = AuthCryptoClient.encrypt(
            AuthRequest("user@example.com", "secret"), AuthCryptoClient.AUTH_PATH_LOGIN, verified,
        )
        val cipher = Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding")
        cipher.init(
            Cipher.DECRYPT_MODE, rsa.private,
            OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpec.DEFAULT),
        )
        assertEquals(32, cipher.doFinal(Base64.getDecoder().decode(envelope.encryptedKey)).size)
    }
}
