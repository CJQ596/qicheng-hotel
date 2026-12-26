package com.hotel.system.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.hotel.system.entity.Payment;

import java.math.BigDecimal;

public interface PaymentService extends IService<Payment> {

    void createPayment(String orderNo, Long userId, BigDecimal orderAmount,
                       BigDecimal payAmount, Integer pointsUsed);

    Payment getByOrderNo(String orderNo);

    /** 调用方须先在同一事务中锁定或更新订单行。 */
    default Payment latestForUpdate(String orderNo) {
        return lambdaQuery().eq(Payment::getOrderNo, orderNo)
                .orderByDesc(Payment::getId).last("LIMIT 1 FOR UPDATE").one();
    }

    void markPaid(String orderNo, String transactionId);

    void markRefunded(String orderNo);
}
