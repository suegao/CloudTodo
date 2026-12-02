package com.cloudtodo;

import com.cloudtodo.config.AuthCryptoProperties;
import com.cloudtodo.service.AuthCryptoService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** 加密认证端到端与防篡改、防重放测试。 */
@SpringBootTest
@AutoConfigureMockMvc
class AuthCryptoFlowTest extends ApiTestBase {
    private static String publicPem;
    private static String privatePem;
    private static String fingerprint;

    @BeforeAll
    static void keys() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair();
        publicPem = pem("PUBLIC KEY", pair.getPublic().getEncoded());
        privatePem = pem("PRIVATE KEY", pair.getPrivate().getEncoded());
        fingerprint = "SHA-256:" + java.util.HexFormat.of().formatHex(
                java.security.MessageDigest.getInstance("SHA-256").digest(pair.getPublic().getEncoded()));
    }

    @DynamicPropertySource
    static void crypto(DynamicPropertyRegistry registry) {
        registry.add("app.auth-crypto.enabled", () -> "true");
        registry.add("app.auth-crypto.public-key", () -> publicPem);
        registry.add("app.auth-crypto.private-key", () -> privatePem);
        registry.add("app.auth-crypto.fingerprint", () -> fingerprint);
        registry.add("app.auth-crypto.rate-limit-enabled", () -> "false");
    }

    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private AuthCryptoService crypto;

    @Test
    void roundTripAndKeyEndpoint() throws Exception {
        String body = "{\"email\":\"round@test.com\",\"password\":\"pass1234\"}";
        Map<String, Object> envelope = crypto.encrypt(body, "default", "unit-1", "/api/auth/login");
        assertEquals(body, crypto.decrypt(mapper.writeValueAsString(envelope), "default", "/api/auth/login"));
        mvc.perform(get("/api/auth/crypto-key"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keyId").value("default"))
                .andExpect(jsonPath("$.algorithm").value(AuthCryptoService.ALGORITHM))
                .andExpect(jsonPath("$.publicKey").value(publicPem))
                .andExpect(jsonPath("$.publicKeyFingerprint").value(fingerprint))
                .andExpect(jsonPath("$.issuedAt").isString())
                .andExpect(jsonPath("$.expiresAt").isString());
    }

    @Test
    void encryptedLoginAndRegister() throws Exception {
        String email = randomEmail();
        String register = request("/api/auth/register", Map.of("email", email, "password", "pass1234", "displayName", "加密用户"), "register-1");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(register))
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.email").value(email));
        String login = request("/api/auth/login", Map.of("email", email, "password", "pass1234"), "login-1");
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(login))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").isString());
    }

    @Test
    void rejectsPlainTextAndReplay() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a@test.com\",\"password\":\"x\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("认证请求无效"));
        String envelope = request("/api/auth/login", Map.of("email", "a@test.com", "password", "x"), "repeat-1");
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(envelope))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(envelope))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsTamperExpiryAndPath() throws Exception {
        Map<String, Object> tampered = crypto.encrypt("{}", "default", "tamper-1", "/api/auth/login");
        tampered.put("ciphertext", Base64.getEncoder().encodeToString(new byte[16]));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(tampered)))
                .andExpect(status().isBadRequest());
        Map<String, Object> expired = crypto.encrypt("{}", "default", "expired-1", "/api/auth/login");
        expired.put("timestamp", java.time.Instant.now().minusSeconds(120).toString());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(expired)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(crypto.encrypt("{}", "default", "path-1", "/api/auth/register"))))
                .andExpect(status().isBadRequest());
    }

    private String request(String path, Map<String, Object> body, String requestId) throws Exception {
        return mapper.writeValueAsString(crypto.encrypt(mapper.writeValueAsString(body), "default", requestId, path));
    }

    private static String pem(String type, byte[] der) {
        String base64 = Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(der);
        return "-----BEGIN " + type + "-----\n" + base64 + "\n-----END " + type + "-----\n";
    }
}
