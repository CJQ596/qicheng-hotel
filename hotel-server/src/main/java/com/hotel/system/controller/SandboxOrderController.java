package com.hotel.system.controller;

import com.hotel.system.alipay.SandboxOrders;
import com.hotel.system.common.R;
import com.hotel.system.service.RoomOrderService;
import com.hotel.system.util.UserContext;
import com.hotel.system.vo.OrderDetailVO;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@Profile("alipay-sandbox & !prod")
@RequestMapping("/user/order/sandbox/{id}")
@RequiredArgsConstructor
public class SandboxOrderController {
    private final SandboxOrders sandbox;
    private final RoomOrderService orders;

    @PostMapping("/checkout")
    public R<Map<String, String>> checkout(@PathVariable Long id) {
        return R.success(sandbox.checkout(id, UserContext.getUserId()));
    }

    @PostMapping("/sync")
    public R<OrderDetailVO> sync(@PathVariable Long id) {
        Long user = UserContext.getUserId();
        sandbox.sync(id, user, false);
        return R.success(orders.getOrderDetail(id, user));
    }

    @PostMapping("/cancel")
    public R<OrderDetailVO> cancel(@PathVariable Long id) {
        Long user = UserContext.getUserId();
        sandbox.sync(id, user, true);
        return R.success(orders.getOrderDetail(id, user));
    }

    @PostMapping("/refund")
    public R<OrderDetailVO> refund(@PathVariable Long id) {
        Long user = UserContext.getUserId();
        sandbox.refund(id, user);
        return R.success(orders.getOrderDetail(id, user));
    }
}
