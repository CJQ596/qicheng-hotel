package com.hotel.system.controller;

import com.hotel.system.common.R;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class UserHotelController {

    public record HotelInfo(String name, String address, String phone) {}

    private final HotelInfo info;

    public UserHotelController(@Value("${hotel.info.name}") String name,
                               @Value("${hotel.info.address}") String address,
                               @Value("${hotel.info.phone}") String phone) {
        info = new HotelInfo(name, address, phone);
    }

    @Operation(summary = "获取酒店公开信息")
    @GetMapping("/user/hotel")
    public R<HotelInfo> getInfo() {
        return R.success(info);
    }
}
