package com.hotel.system.booking;

import com.hotel.system.common.BusinessException;
import com.hotel.system.entity.OrderRoomHold;
import com.hotel.system.entity.RoomOrder;
import com.hotel.system.mapper.OrderRoomHoldMapper;
import com.hotel.system.mapper.RoomTypeInventoryMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@RequiredArgsConstructor
public class OrderHolds {
    private final OrderRoomHoldMapper holdMapper;
    private final RoomTypeInventoryMapper inventoryMapper;

    @Transactional(propagation = Propagation.MANDATORY)
    public void releaseNights(RoomOrder order) {
        List<OrderRoomHold> holds = holdMapper.selectByOrderNo(order.getOrderNo());
        if (holds.size() != order.getDays()) {
            throw new BusinessException(409, "间夜占用记录不完整，请联系前台核查");
        }
        for (int i = 0; i < holds.size(); i++) {
            OrderRoomHold hold = holds.get(i);
            if (!order.getRoomTypeId().equals(hold.getRoomTypeId())
                    || !order.getCheckIn().plusDays(i).equals(hold.getBizDate())
                    || inventoryMapper.release(hold.getRoomTypeId(), hold.getBizDate()) != 1) {
                throw new BusinessException(409, "间夜库存异常，请联系前台核查");
            }
        }
        if (holdMapper.deleteByOrderNo(order.getOrderNo()) != holds.size()) {
            throw new BusinessException(409, "占用明细发生变化，取消失败");
        }
    }
}
