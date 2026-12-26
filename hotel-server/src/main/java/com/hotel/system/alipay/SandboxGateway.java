package com.hotel.system.alipay;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hotel.system.booking.StayDates;
import com.hotel.system.common.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static java.nio.charset.StandardCharsets.UTF_8;

/** 只允许访问支付宝沙箱。浏览器仅接收已签名的网页支付表单。 */
@Component
@Profile("alipay-sandbox & !prod")
public class SandboxGateway {
    private static final URI GATEWAY = URI.create("https://openapi-sandbox.dl.alipaydev.com/gateway.do?charset=utf-8");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .version(HttpClient.Version.HTTP_1_1).build();
    private final ObjectMapper json = new ObjectMapper().enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
    private final String appId;
    private final PrivateKey key;
    private final PublicKey alipay;

    public SandboxGateway(@Value("${app.alipay.sandbox.app-id}") String appId,
                          @Value("${app.alipay.sandbox.app-private-key}") String privateKey,
                          @Value("${app.alipay.sandbox.alipay-public-key}") String publicKey)
            throws GeneralSecurityException {
        this.appId = appId;
        KeyFactory rsa = KeyFactory.getInstance("RSA");
        key = rsa.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(privateKey)));
        alipay = rsa.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(publicKey)));
    }

    public Map<String, String> checkout(String number, BigDecimal amount, LocalDateTime deadline) {
        return signed("alipay.trade.page.pay", Map.of("out_trade_no", number, "total_amount", amount.toPlainString(),
                "subject", "栖程酒店客房预订（沙箱）", "product_code", "FAST_INSTANT_TRADE_PAY",
                "time_expire", TIME.format(deadline)));
    }

    enum State { MISSING, WAITING, PAID, CLOSED }
    record Trade(State state, String tradeNo) {}

    Trade query(String number, BigDecimal amount) {
        JsonNode body = execute("alipay.trade.query", Map.of("out_trade_no", number));
        if ("40004".equals(body.path("code").asText()) && "ACQ.TRADE_NOT_EXIST".equals(body.path("sub_code").asText())) {
            return new Trade(State.MISSING, null);
        }
        require(success(body) && number.equals(body.path("out_trade_no").asText()) && matches(body, "total_amount", amount));
        String trade = body.path("trade_no").asText("");
        require(!trade.isBlank());
        return new Trade(switch (body.path("trade_status").asText()) {
            case "TRADE_SUCCESS", "TRADE_FINISHED" -> State.PAID;
            case "WAIT_BUYER_PAY" -> State.WAITING;
            case "TRADE_CLOSED" -> State.CLOSED;
            default -> throw uncertain();
        }, trade);
    }

    void close(String number) {
        JsonNode body = execute("alipay.trade.close", Map.of("out_trade_no", number));
        require(success(body) && number.equals(body.path("out_trade_no").asText()));
    }

    // 同一交易只做一次全额退款。超时重试必须复用原请求号和金额。
    boolean refund(String trade, BigDecimal amount) {
        String request = "REF" + trade;
        JsonNode body = execute("alipay.trade.refund", Map.of("trade_no", trade,
                "out_request_no", request, "refund_amount", amount.toPlainString()));
        if (success(body) && trade.equals(body.path("trade_no").asText()) && matches(body, "refund_fee", amount)
                && "Y".equals(body.path("fund_change").asText())) return true;
        JsonNode result = execute("alipay.trade.fastpay.refund.query", Map.of("trade_no", trade, "out_request_no", request));
        return success(result) && trade.equals(result.path("trade_no").asText())
                && request.equals(result.path("out_request_no").asText())
                && "REFUND_SUCCESS".equals(result.path("refund_status").asText())
                && matches(result, "refund_amount", amount);
    }

    private boolean success(JsonNode body) {
        return "10000".equals(body.path("code").asText());
    }

    private boolean matches(JsonNode body, String field, BigDecimal expected) {
        try {
            return expected.compareTo(new BigDecimal(body.path(field).asText(""))) == 0;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private Map<String, String> signed(String method, Map<String, String> business) {
        try {
            Map<String, String> params = new TreeMap<>(Map.of("app_id", appId, "charset", "utf-8",
                    "format", "json", "method", method, "version", "1.0", "sign_type", "RSA2",
                    "timestamp", TIME.format(LocalDateTime.now(StayDates.ZONE)),
                    "biz_content", json.writeValueAsString(business)));
            String content = params.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue())
                    .collect(Collectors.joining("&"));
            Signature signer = Signature.getInstance("SHA256withRSA");
            signer.initSign(key);
            signer.update(content.getBytes(UTF_8));
            params.put("sign", Base64.getEncoder().encodeToString(signer.sign()));
            params.remove("charset"); // 已在网关 URL 中指定
            return params;
        } catch (Exception ex) {
            throw new BusinessException(500, "沙箱签名失败，请检查本机配置");
        }
    }

    JsonNode execute(String method, Map<String, String> business) {
        String form = signed(method, business).entrySet().stream()
                .map(e -> e.getKey() + "=" + URLEncoder.encode(e.getValue(), UTF_8)).collect(Collectors.joining("&"));
        HttpRequest request = HttpRequest.newBuilder(GATEWAY).timeout(Duration.ofSeconds(9))
                .header("Content-Type", "application/x-www-form-urlencoded;charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        try {
            var response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
            require(response.statusCode() == 200);
            return verified(method, response.body());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw uncertain();
        } catch (java.io.IOException ex) {
            throw uncertain();
        }
    }

    // 对原始 JSON 字节验签，避免重新序列化改变字段顺序、转义或小数位。
    JsonNode verified(String method, byte[] bytes) {
        String name = method.replace('.', '_') + "_response";
        try (JsonParser parser = json.createParser(bytes)) {
            JsonNode root = json.readTree(bytes);
            Signature verifier = Signature.getInstance("SHA256withRSA");
            verifier.initVerify(alipay);
            require(parser.nextToken() == JsonToken.START_OBJECT);
            while (parser.nextToken() == JsonToken.FIELD_NAME) {
                boolean found = name.equals(parser.currentName());
                parser.nextToken();
                int start = (int) parser.currentTokenLocation().getByteOffset();
                parser.skipChildren();
                if (found) {
                    require(parser.currentToken() == JsonToken.END_OBJECT);
                    verifier.update(bytes, start, (int) parser.currentLocation().getByteOffset() - start);
                    require(verifier.verify(Base64.getDecoder().decode(root.path("sign").asText())));
                    return root.get(name);
                }
            }
        } catch (Exception ex) {
            throw uncertain();
        }
        throw uncertain();
    }

    private static void require(boolean valid) {
        if (!valid) throw uncertain();
    }

    private static BusinessException uncertain() {
        return new BusinessException(502, "暂时无法核实支付宝沙箱结果，请稍后刷新订单");
    }
}
