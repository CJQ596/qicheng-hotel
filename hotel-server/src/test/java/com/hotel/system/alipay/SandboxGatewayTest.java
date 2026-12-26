package com.hotel.system.alipay;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hotel.system.common.BusinessException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SandboxGatewayTest {
    @Test
    void verifiesOriginalBytesAndRejectsTampering() throws Exception {
        var keys = KeyPairGenerator.getInstance("RSA").generateKeyPair();
        var encoder = Base64.getEncoder();
        var gateway = new SandboxGateway("test", encoder.encodeToString(keys.getPrivate().getEncoded()),
                encoder.encodeToString(keys.getPublic().getEncoded()));
        String body = "{ \"msg\":\"成功\",\"code\":\"10000\"}";
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(keys.getPrivate());
        signer.update(body.getBytes(UTF_8));
        String response = "{\"alipay_trade_query_response\":" + body
                + ",\"sign\":\"" + encoder.encodeToString(signer.sign()) + "\"}";
        assertEquals("10000", gateway.verified("alipay.trade.query", response.getBytes(UTF_8)).get("code").asText());
        assertThrows(BusinessException.class, () -> gateway.verified("alipay.trade.query",
                response.replace("10000", "40004").getBytes(UTF_8)));
        assertThrows(BusinessException.class, () -> gateway.verified("alipay.trade.refund", response.getBytes(UTF_8)));
    }

    @Test
    void checksTradeAndAmountAndRequiresExplicitRefundSuccess() {
        var gateway = mock(SandboxGateway.class, CALLS_REAL_METHODS);
        var json = new ObjectMapper();
        var result = json.createObjectNode().put("code", "10000").put("trade_status", "TRADE_SUCCESS")
                .put("out_trade_no", "a").put("trade_no", "123").put("total_amount", "1.00");
        doReturn(result).when(gateway).execute(anyString(), anyMap());
        assertThrows(BusinessException.class, () -> gateway.query("b", BigDecimal.ONE));
        assertThrows(BusinessException.class, () -> gateway.query("a", BigDecimal.TEN));
        assertEquals(SandboxGateway.State.PAID, gateway.query("a", BigDecimal.ONE).state());
        result.put("out_request_no", "REF123").put("refund_amount", "1.00");
        assertFalse(gateway.refund("123", BigDecimal.ONE));
        result.put("refund_status", "REFUND_SUCCESS");
        assertTrue(gateway.refund("123", BigDecimal.ONE));
        verify(gateway, times(2)).execute("alipay.trade.refund",
                Map.of("trade_no", "123", "out_request_no", "REF123", "refund_amount", "1"));
    }
}
