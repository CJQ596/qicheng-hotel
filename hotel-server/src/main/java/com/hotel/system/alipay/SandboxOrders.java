package com.hotel.system.alipay;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.hotel.system.booking.OrderHolds;
import com.hotel.system.booking.StayDates;
import com.hotel.system.common.BusinessException;
import com.hotel.system.entity.Payment;
import com.hotel.system.entity.RoomOrder;
import com.hotel.system.mapper.RoomOrderMapper;
import com.hotel.system.service.MemberPointsService;
import com.hotel.system.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

import static com.hotel.system.enums.OrderStatusEnum.*;
import static com.hotel.system.enums.PayStatusEnum.*;

@Slf4j
@Service
@Profile("alipay-sandbox & !prod")
@RequiredArgsConstructor
public class SandboxOrders {
    private static final String CHANNEL = "ALIPAY_SANDBOX";
    private final SandboxGateway gateway;
    private final RoomOrderMapper orders;
    private final PaymentService payments;
    private final MemberPointsService points;
    private final OrderHolds holds;
    private final TransactionTemplate tx;

    private record Entry(RoomOrder order, Payment payment) {
        boolean waiting() {
            return WAIT_PAY.getCode().equals(order.getOrderStatus()) && UNPAID.getCode().equals(order.getPayStatus());
        }
        boolean expired() {
            return !order.getCreateTime().plusMinutes(30).isAfter(LocalDateTime.now(StayDates.ZONE));
        }
    }

    private Entry lock(Long id, Long user, boolean allowSimulation) {
        RoomOrder order = orders.selectOne(Wrappers.<RoomOrder>lambdaQuery().eq(RoomOrder::getId, id)
                .eq(RoomOrder::getUserId, user).last("FOR UPDATE"));
        if (order == null) throw new BusinessException(404, "订单不存在");
        Payment payment = payments.latestForUpdate(order.getOrderNo());
        if (payment == null || !user.equals(payment.getUserId()) || !payment.getStatus().equals(order.getPayStatus())
                || (!CHANNEL.equals(payment.getPayType()) && !(allowSimulation && "SIMULATION".equals(payment.getPayType())))
                || payment.getPointsUsed() != 0 || payment.getPayAmount().compareTo(order.getPayPrice()) != 0) {
            throw new BusinessException(409, "请核对支付渠道及流水");
        }
        return new Entry(order, payment);
    }

    public Map<String, String> checkout(Long id, Long user) {
        return tx.execute(status -> {
            Entry entry = lock(id, user, true);
            Payment payment = entry.payment;
            if (!entry.waiting() || entry.expired() || payment.getPayAmount().signum() <= 0) {
                throw new BusinessException(409, "订单不可支付");
            }
            if (!CHANNEL.equals(payment.getPayType())) {
                payment.setPayType(CHANNEL);
                // 副本间订单序列可能相同。待支付时保存唯一商户单号，入账时换成支付宝交易号。
                payment.setTransactionId("QC" + UUID.randomUUID().toString().replace("-", ""));
                savePayment(payment);
            }
            return gateway.checkout(payment.getTransactionId(), payment.getPayAmount(),
                    entry.order.getCreateTime().plusMinutes(30));
        });
    }

    public void refund(Long id, Long user) {
        tx.executeWithoutResult(status -> {
            Entry entry = lock(id, user, false);
            RoomOrder order = entry.order;
            if (REFUNDED.getCode().equals(order.getPayStatus()) || REFUNDING.getCode().equals(order.getPayStatus())) return;
            if (!(PAID_CONFIRM.getCode().equals(order.getOrderStatus()) || CONFIRMED.getCode().equals(order.getOrderStatus()))
                    || !PAID.getCode().equals(order.getPayStatus())) {
                throw new BusinessException(409, "仅待入住的已支付订单可退款");
            }
            // 先原子收回赠分并禁止入住。积分不足时整笔回滚，绝不先向支付宝退款。
            points.reversePayment(user, 0, entry.payment.getPayAmount().intValue(), order.getOrderNo());
            entry.payment.setStatus(REFUNDING.getCode());
            savePayment(entry.payment);
            order.setPayStatus(REFUNDING.getCode());
            saveOrder(order);
        });
        sync(id, user, false);
    }

    // 网络请求不占用数据库行锁。回写时再次锁单并复核，重复刷新只结算一次。
    public void sync(Long id, Long user, boolean cancel) {
        Entry snapshot = tx.execute(status -> lock(id, user, false));
        Payment payment = snapshot.payment;
        String reference = payment.getTransactionId();
        if (REFUNDING.getCode().equals(payment.getStatus())) {
            if (gateway.refund(reference, payment.getPayAmount())) {
                tx.executeWithoutResult(status -> {
                    Entry current = lock(id, user, false);
                    if (!REFUNDING.getCode().equals(current.payment.getStatus())
                            || !reference.equals(current.payment.getTransactionId())) return;
                    holds.releaseNights(current.order);
                    current.order.setOrderStatus(REFUND.getCode());
                    current.order.setPayStatus(REFUNDED.getCode());
                    saveOrder(current.order);
                    current.payment.setStatus(REFUNDED.getCode());
                    current.payment.setRefundTime(LocalDateTime.now(StayDates.ZONE));
                    savePayment(current.payment);
                });
            }
            return;
        }
        if (!snapshot.waiting()) return;
        // 按请求发出前的时间判断，给网关建单与状态传播留出余量。
        boolean pastGrace = LocalDateTime.now(StayDates.ZONE).isAfter(snapshot.order.getCreateTime().plusMinutes(31));
        var trade = gateway.query(reference, payment.getPayAmount());
        switch (trade.state()) {
            case MISSING -> {
                // 表单可能仍在浏览器中，支付宝尚未建单时不能提前释放房量。
                if (!pastGrace) {
                    if (cancel) throw new BusinessException(409, "支付宝尚未建单，暂不能取消。请关闭收银台，付款时限结束后系统将自动核实并释放房量。");
                    return;
                }
            }
            case WAITING -> {
                if (!cancel && !snapshot.expired()) return;
                gateway.close(reference);
            }
            case PAID, CLOSED -> { }
        }
        tx.executeWithoutResult(status -> {
            Entry current = lock(id, user, false);
            if (!current.waiting() || !reference.equals(current.payment.getTransactionId())) return;
            RoomOrder order = current.order;
            if (trade.state() == SandboxGateway.State.PAID) {
                order.setOrderStatus(PAID_CONFIRM.getCode());
                order.setPayStatus(PAID.getCode());
                order.setPayTime(LocalDateTime.now(StayDates.ZONE));
                payments.markPaid(order.getOrderNo(), trade.tradeNo());
                points.initUserMember(user);
                points.earnPoints(user, payment.getPayAmount().intValue(), "订单支付赠送积分 " + order.getOrderNo());
            } else {
                order.setOrderStatus(CANCEL.getCode());
                order.setCancelTime(LocalDateTime.now(StayDates.ZONE));
                holds.releaseNights(order);
            }
            saveOrder(order);
        });
    }

    private void saveOrder(RoomOrder order) {
        order.setUpdateTime(LocalDateTime.now(StayDates.ZONE));
        if (orders.updateById(order) != 1) throw new BusinessException(409, "更新订单失败");
    }

    private void savePayment(Payment payment) {
        if (!payments.updateById(payment)) throw new BusinessException(409, "更新支付流水失败");
    }

    @Scheduled(fixedDelay = 30000, initialDelay = 15000)
    public void reconcile() {
        for (RoomOrder order : orders.pendingSandboxOrders()) {
            try {
                sync(order.getId(), order.getUserId(), false);
            } catch (RuntimeException ex) {
                log.warn("沙箱交易待核实，订单 id={}，稍后重试", order.getId());
            }
        }
    }
}
