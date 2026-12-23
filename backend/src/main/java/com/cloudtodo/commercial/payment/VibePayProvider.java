package com.cloudtodo.commercial.payment;

import com.cloudtodo.commercial.entity.Order;
import com.cloudtodo.commercial.entity.OrderChannel;
import com.cloudtodo.commercial.entity.Product;
import com.cloudtodo.exception.BadRequestException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * 支付宝 VibePay（标准 Alipay OpenAPI RSA2 基础收款抽象）条件装配实现。
 * 仅当 cloudtodo.payment.vibepay.enabled=true 时注入容器。
 * 实测联调前需核对网关端点、method/product_code、应用私钥/支付宝公钥与 notify_url。
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "cloudtodo.payment.vibepay", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class VibePayProvider implements PaymentProvider {

    private static final String METHOD_PAGE_PAY = "alipay.trade.page.pay";
    private static final String METHOD_REFUND = "alipay.trade.refund";
    private static final String PRODUCT_CODE = "FAST_INSTANT_TRADE_PAY";
    private static final String TRADE_SUCCESS = "TRADE_SUCCESS";
    private static final String TRADE_FINISHED = "TRADE_FINISHED";
    /** 支付宝接口成功码 */
    private static final String ALIPAY_SUCCESS_CODE = "10000";
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId ALIPAY_ZONE = ZoneId.of("Asia/Shanghai");
    private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(10);

    private final VibePayProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(HTTP_TIMEOUT).build();

    @Override
    public OrderChannel channel() {
        return OrderChannel.VIBEPAY;
    }

    @Override
    public PaymentCreateResult createPayment(Order order, Product product) {
        validateConfig();
        try {
            Map<String, Object> biz = new LinkedHashMap<>();
            biz.put("out_trade_no", order.getOrderNo());
            biz.put("product_code", PRODUCT_CODE);
            biz.put("total_amount", centsToYuan(order.getAmountCents()));
            biz.put("subject", product.getName());
            String bizContent = objectMapper.writeValueAsString(biz);

            TreeMap<String, String> params = new TreeMap<>();
            params.put("app_id", properties.getAppId());
            params.put("method", METHOD_PAGE_PAY);
            params.put("format", "JSON");
            params.put("charset", "utf-8");
            params.put("sign_type", properties.getSignType());
            params.put("timestamp", TS_FMT.format(LocalDateTime.now(ALIPAY_ZONE)));
            params.put("version", "1.0");
            if (StringUtils.hasText(properties.getNotifyUrl())) {
                params.put("notify_url", properties.getNotifyUrl());
            }
            if (StringUtils.hasText(properties.getReturnUrl())) {
                params.put("return_url", properties.getReturnUrl());
            }
            params.put("biz_content", bizContent);

            String signContent = buildSignContent(params);
            String sign = signRsa2(signContent, properties.getPrivateKey());
            params.put("sign", sign);

            String query = params.entrySet().stream()
                    .map(e -> urlEncode(e.getKey()) + "=" + urlEncode(e.getValue()))
                    .collect(Collectors.joining("&"));
            String payUrl = properties.getGatewayUrl() + "?" + query;
            return new PaymentCreateResult(payUrl, null, "请在跳转页面完成支付宝付款");
        } catch (Exception e) {
            log.error("构造 VibePay 支付请求失败 orderNo={}", order.getOrderNo(), e);
            throw new IllegalStateException("构造 VibePay 支付请求失败: " + e.getMessage(), e);
        }
    }

    @Override
    public PaymentVerifyResult verifyWebhook(Map<String, String> params, String rawBody, Map<String, String> headers) {
        if (params == null || params.isEmpty()) {
            return invalid();
        }
        String sign = params.get("sign");
        if (!StringUtils.hasText(sign) || !StringUtils.hasText(properties.getAlipayPublicKey())) {
            return invalid();
        }
        // 防跨商户重放：异步通知的 app_id 必须与本应用一致
        String notifiedAppId = params.get("app_id");
        if (StringUtils.hasText(notifiedAppId) && !notifiedAppId.equals(properties.getAppId())) {
            log.warn("VibePay 回调 app_id 不匹配 notified={} expected={}", notifiedAppId, properties.getAppId());
            return invalid();
        }
        // 可选：配置了 seller_id 时同样校验收款账号
        String notifiedSellerId = params.get("seller_id");
        if (StringUtils.hasText(properties.getSellerId()) && StringUtils.hasText(notifiedSellerId)
                && !notifiedSellerId.equals(properties.getSellerId())) {
            log.warn("VibePay 回调 seller_id 不匹配 notified={} expected={}", notifiedSellerId, properties.getSellerId());
            return invalid();
        }

        TreeMap<String, String> sorted = new TreeMap<>();
        for (Map.Entry<String, String> entry : params.entrySet()) {
            String key = entry.getKey();
            String val = entry.getValue();
            if ("sign".equals(key) || "sign_type".equals(key) || !StringUtils.hasText(val)) {
                continue;
            }
            sorted.put(key, val);
        }
        boolean valid = verifyRsa2(buildSignContent(sorted), sign, properties.getAlipayPublicKey());
        if (!valid) {
            log.warn("VibePay 回调验签失败 outTradeNo={}", params.get("out_trade_no"));
            return invalid();
        }
        String tradeStatus = params.get("trade_status");
        boolean paid = TRADE_SUCCESS.equals(tradeStatus) || TRADE_FINISHED.equals(tradeStatus);
        String orderNo = params.get("out_trade_no");
        String tradeNo = params.get("trade_no");
        Long amountCents;
        try {
            amountCents = parseYuanToCents(params.get("total_amount"));
        } catch (RuntimeException e) {
            // 金额格式异常不得抛 500 给支付网关（会触发无意义重试），按验签失败处理
            log.warn("VibePay 回调金额格式非法 total_amount={} outTradeNo={}",
                    params.get("total_amount"), orderNo);
            return invalid();
        }
        return new PaymentVerifyResult(true, paid, orderNo, tradeNo, amountCents, tradeStatus);
    }

    /** 原路退款（alipay.trade.refund）：失败时返回 failed，由调用方决定是否回滚订单状态 */
    @Override
    public PaymentRefundResult refund(Order order, long amountCents, String reason) {
        if (!StringUtils.hasText(properties.getAlipayPublicKey())) {
            return PaymentRefundResult.failed("VibePay 配置不完整（缺少 alipay-public-key），无法校验退款响应");
        }
        if (amountCents <= 0) {
            return PaymentRefundResult.failed("退款金额必须大于 0");
        }
        try {
            Map<String, Object> biz = new LinkedHashMap<>();
            biz.put("out_trade_no", order.getOrderNo());
            biz.put("refund_amount", centsToYuan(amountCents));
            // 幂等键：同一订单重复提交退款时，支付宝返回同一笔退款结果，避免重复出金
            biz.put("out_request_no", order.getOrderNo());
            if (StringUtils.hasText(reason)) {
                String trimmed = reason.trim();
                biz.put("refund_reason", trimmed.length() > 256 ? trimmed.substring(0, 256) : trimmed);
            }
            String bizContent = objectMapper.writeValueAsString(biz);

            TreeMap<String, String> params = new TreeMap<>();
            params.put("app_id", properties.getAppId());
            params.put("method", METHOD_REFUND);
            params.put("format", "JSON");
            params.put("charset", "utf-8");
            params.put("sign_type", properties.getSignType());
            params.put("timestamp", TS_FMT.format(LocalDateTime.now(ALIPAY_ZONE)));
            params.put("version", "1.0");
            params.put("biz_content", bizContent);
            params.put("sign", signRsa2(buildSignContent(params), properties.getPrivateKey()));

            String form = params.entrySet().stream()
                    .map(e -> urlEncode(e.getKey()) + "=" + urlEncode(e.getValue()))
                    .collect(Collectors.joining("&"));
            HttpRequest request = HttpRequest.newBuilder(URI.create(properties.getGatewayUrl()))
                    .timeout(HTTP_TIMEOUT)
                    .header("Content-Type", "application/x-www-form-urlencoded;charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            String body = response.body();
            if (response.statusCode() != 200 || !StringUtils.hasText(body)) {
                log.error("VibePay 退款接口 HTTP 异常 orderNo={} status={}", order.getOrderNo(), response.statusCode());
                return PaymentRefundResult.failed("退款网关返回 HTTP " + response.statusCode());
            }
            String node = extractRawJsonObject(body, "alipay_trade_refund_response");
            String sign = extractJsonStringField(body, "sign");
            if (!StringUtils.hasText(node) || !StringUtils.hasText(sign)) {
                log.error("VibePay 退款响应结构异常 orderNo={} body={}", order.getOrderNo(), body);
                return PaymentRefundResult.failed("退款响应结构异常");
            }
            if (!verifyRsa2(node, sign, properties.getAlipayPublicKey())) {
                log.error("VibePay 退款响应验签失败 orderNo={}", order.getOrderNo());
                return PaymentRefundResult.failed("退款响应验签失败");
            }
            JsonNode json = objectMapper.readTree(node);
            String code = json.path("code").asText(null);
            if (!ALIPAY_SUCCESS_CODE.equals(code)) {
                String message = json.path("sub_msg").asText(json.path("msg").asText("退款失败"));
                log.warn("VibePay 退款失败 orderNo={} code={} message={}", order.getOrderNo(), code, message);
                return PaymentRefundResult.failed("支付宝退款失败: " + message + " (code=" + code + ")");
            }
            String refundFee = json.path("refund_fee").asText(null);
            log.info("VibePay 退款成功 orderNo={} refundFee={}", order.getOrderNo(), refundFee);
            return PaymentRefundResult.success(json.path("trade_no").asText(null));
        } catch (Exception e) {
            log.error("调用 VibePay 退款接口异常 orderNo={}", order.getOrderNo(), e);
            return PaymentRefundResult.failed("退款请求异常: " + e.getMessage());
        }
    }

    private void validateConfig() {
        if (!StringUtils.hasText(properties.getAppId())
                || !StringUtils.hasText(properties.getPrivateKey())
                || !StringUtils.hasText(properties.getAlipayPublicKey())) {
            throw new BadRequestException("VibePay 配置不完整（缺少 app-id / private-key / alipay-public-key）");
        }
    }

    private static PaymentVerifyResult invalid() {
        return new PaymentVerifyResult(false, false, null, null, null, null);
    }

    public static String centsToYuan(long cents) {
        return BigDecimal.valueOf(cents).divide(BigDecimal.valueOf(100), 2, RoundingMode.UNNECESSARY).toPlainString();
    }

    public static Long parseYuanToCents(String yuan) {
        if (!StringUtils.hasText(yuan)) {
            return null;
        }
        return new BigDecimal(yuan.trim())
                .multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.UNNECESSARY)
                .longValueExact();
    }

    public static String buildSignContent(Map<String, String> sortedParams) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : sortedParams.entrySet()) {
            if (!StringUtils.hasText(e.getValue())) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append('&');
            }
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        return sb.toString();
    }

    public static String signRsa2(String content, String privateKeyPem) throws Exception {
        PrivateKey privateKey = parsePrivateKey(privateKeyPem);
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(privateKey);
        signature.update(content.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(signature.sign());
    }

    public static boolean verifyRsa2(String content, String signBase64, String publicKeyPem) {
        try {
            PublicKey publicKey = parsePublicKey(publicKeyPem);
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initVerify(publicKey);
            signature.update(content.getBytes(StandardCharsets.UTF_8));
            return signature.verify(Base64.getDecoder().decode(signBase64));
        } catch (Exception e) {
            log.warn("VibePay RSA2 验签异常: {}", e.getMessage());
            return false;
        }
    }

    /** 提取原始 JSON 对象文本（保持字节原样，供验签使用）；找不到返回 null */
    static String extractRawJsonObject(String body, String key) {
        int keyIdx = body.indexOf("\"" + key + "\"");
        if (keyIdx < 0) {
            return null;
        }
        int start = body.indexOf('{', keyIdx);
        if (start < 0) {
            return null;
        }
        int depth = 0;
        boolean inString = false;
        for (int i = start; i < body.length(); i++) {
            char c = body.charAt(i);
            if (inString) {
                if (c == '\\') {
                    i++;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
            } else if (c == '{') {
                depth++;
            } else if (c == '}') {
                depth--;
                if (depth == 0) {
                    return body.substring(start, i + 1);
                }
            }
        }
        return null;
    }

    /** 提取顶层字符串字段值（不依赖 JSON 解析，避免序列化改变原始文本） */
    static String extractJsonStringField(String body, String key) {
        int keyIdx = body.indexOf("\"" + key + "\"");
        if (keyIdx < 0) {
            return null;
        }
        int colon = body.indexOf(':', keyIdx + key.length() + 2);
        if (colon < 0) {
            return null;
        }
        int quoteStart = body.indexOf('"', colon + 1);
        if (quoteStart < 0) {
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = quoteStart + 1; i < body.length(); i++) {
            char c = body.charAt(i);
            if (c == '\\' && i + 1 < body.length()) {
                sb.append(c).append(body.charAt(i + 1));
                i++;
                continue;
            }
            if (c == '"') {
                return sb.toString();
            }
            sb.append(c);
        }
        return null;
    }

    private static PrivateKey parsePrivateKey(String raw) throws Exception {
        String cleaned = stripPem(raw, "PRIVATE KEY", "RSA PRIVATE KEY");
        byte[] der = Base64.getDecoder().decode(cleaned);
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
    }

    private static PublicKey parsePublicKey(String raw) throws Exception {
        String cleaned = stripPem(raw, "PUBLIC KEY");
        byte[] der = Base64.getDecoder().decode(cleaned);
        return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
    }

    private static String stripPem(String raw, String... labels) {
        String s = raw == null ? "" : raw;
        for (String label : labels) {
            s = s.replace("-----BEGIN " + label + "-----", "")
                    .replace("-----END " + label + "-----", "");
        }
        return s.replaceAll("\\s+", "");
    }

    private static String urlEncode(String val) {
        return URLEncoder.encode(val, StandardCharsets.UTF_8);
    }
}
