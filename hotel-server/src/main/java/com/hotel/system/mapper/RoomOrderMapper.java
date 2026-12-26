package com.hotel.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.hotel.system.entity.RoomOrder;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import java.util.List;

@Mapper
public interface RoomOrderMapper extends BaseMapper<RoomOrder> {
    @Select("""
            SELECT o.* FROM room_order o JOIN payment p ON p.order_no = o.order_no
            WHERE p.pay_type = 'ALIPAY_SANDBOX'
              AND ((o.order_status = 1 AND p.status = 0) OR (o.pay_status = 3 AND p.status = 3))
            ORDER BY o.id
            """)
    List<RoomOrder> pendingSandboxOrders();
}
