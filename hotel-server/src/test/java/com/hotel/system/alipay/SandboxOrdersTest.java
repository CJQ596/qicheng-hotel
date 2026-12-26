package com.hotel.system.alipay;

import com.hotel.system.booking.OrderHolds;
import com.hotel.system.booking.StayDates;
import com.hotel.system.common.BusinessException;
import com.hotel.system.entity.Payment;
import com.hotel.system.entity.RoomOrder;
import com.hotel.system.mapper.RoomOrderMapper;
import com.hotel.system.service.MemberPointsService;
import com.hotel.system.service.PaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SandboxOrdersTest {
    private final SandboxGateway gateway = mock(SandboxGateway.class);
    private final RoomOrderMapper orders = mock(RoomOrderMapper.class);
    private final PaymentService payments = mock(PaymentService.class);
    private final MemberPointsService points = mock(MemberPointsService.class);
    private final OrderHolds holds = mock(OrderHolds.class);
    private final SandboxOrders service = new SandboxOrders(gateway, orders, payments, points, holds,
            new TransactionTemplate(mock(PlatformTransactionManager.class)));
    private final RoomOrder order = new RoomOrder();
    private final Payment payment = new Payment();
    private final BigDecimal amount = new BigDecimal("298.00");

    @BeforeEach
    void prepare() {
        order.setUserId(1L);
        order.setOrderNo("O");
        order.setPayPrice(amount);
        order.setOrderStatus(1);
        order.setPayStatus(0);
        order.setCreateTime(LocalDateTime.now(StayDates.ZONE));
        payment.setUserId(1L);
        payment.setPayType("ALIPAY_SANDBOX");
        payment.setTransactionId("T");
        payment.setPayAmount(amount);
        payment.setPointsUsed(0);
        payment.setStatus(0);
        when(orders.selectOne(any())).thenReturn(order);
        when(orders.updateById(order)).thenReturn(1);
        when(payments.latestForUpdate("O")).thenReturn(payment);
        when(payments.updateById(payment)).thenReturn(true);
    }

    @Test
    void noTradeDoesNotReleaseWhileSignedFormIsValid() {
        when(gateway.query("T", amount)).thenReturn(new SandboxGateway.Trade(SandboxGateway.State.MISSING, null));
        assertThrows(BusinessException.class, () -> service.sync(5L, 1L, true));
        verifyNoInteractions(holds);
        order.setCreateTime(order.getCreateTime().minusMinutes(32));
        service.sync(5L, 1L, false);
        assertEquals(6, order.getOrderStatus());
        verify(holds).releaseNights(order);
    }

    @Test
    void failedCloseRetainsInventoryAndLatePaymentWins() {
        when(gateway.query("T", amount)).thenReturn(new SandboxGateway.Trade(SandboxGateway.State.WAITING, "A"),
                new SandboxGateway.Trade(SandboxGateway.State.PAID, "A"));
        doThrow(new BusinessException("close failed")).when(gateway).close("T");
        assertThrows(BusinessException.class, () -> service.sync(5L, 1L, true));
        assertEquals(1, order.getOrderStatus());
        service.sync(5L, 1L, true);
        assertEquals(2, order.getOrderStatus());
        verify(payments).markPaid("O", "A");
        verify(points).earnPoints(eq(1L), eq(298), anyString());
        verifyNoInteractions(holds);
    }

    @Test
    void uncertainRefundCanRecoverWithoutDoubleReversal() {
        order.setOrderStatus(2);
        order.setPayStatus(1);
        payment.setStatus(1);
        when(gateway.refund("T", amount)).thenReturn(false, true);
        service.refund(5L, 1L);
        assertEquals(3, order.getPayStatus());
        verifyNoInteractions(holds);
        service.sync(5L, 1L, false);
        service.refund(5L, 1L);
        assertEquals(7, order.getOrderStatus());
        assertEquals(2, payment.getStatus());
        verify(points).reversePayment(1L, 0, 298, "O");
        verify(holds).releaseNights(order);
        verify(gateway, times(2)).refund("T", amount);
    }
}
