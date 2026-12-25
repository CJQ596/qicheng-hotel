package com.hotel.system.controller;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.hotel.system.common.R;
import com.hotel.system.entity.RoomType;
import com.hotel.system.service.RoomInventoryService;
import com.hotel.system.service.RoomTypeService;
import com.hotel.system.vo.RoomAvailabilityVO;
import com.hotel.system.vo.RoomTypeDetailVO;
import com.hotel.system.vo.RoomTypeVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Tag(name = "用户端-房型浏览")
@RestController
@RequestMapping("/user/roomType")
public class UserRoomTypeController {

    @Autowired
    private RoomTypeService roomTypeService;

    @Autowired
    private RoomInventoryService roomInventoryService;

    @Operation(summary = "房型列表（可按出租类型筛选、价格排序；传日期则返回该区间可订量）")
    @GetMapping("/list")
    public R<List<RoomTypeVO>> list(
            @RequestParam(required = false) String rentType,
            @RequestParam(required = false, defaultValue = "price_asc") String sort,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut) {

        LambdaQueryWrapper<RoomType> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RoomType::getStatus, 1);

        if (rentType != null && !rentType.isEmpty()) {
            wrapper.eq(RoomType::getRentType, rentType);
        }

        if ("price_desc".equals(sort)) {
            wrapper.orderByDesc(RoomType::getPrice);
        } else {
            wrapper.orderByAsc(RoomType::getPrice);
        }

        List<RoomType> typeList = roomTypeService.list(wrapper);
        List<RoomTypeVO> voList = new ArrayList<>();

        // 带日期时按真实日库存算可订量；不带日期时退化为可售房间总数
        Map<Long, Integer> remainMap = roomInventoryService.minRemainBatch(
                typeList.stream().map(RoomType::getId).toList(), checkIn, checkOut);

        for (RoomType type : typeList) {
            RoomTypeVO vo = new RoomTypeVO();
            vo.setId(type.getId());
            vo.setTypeName(type.getTypeName());
            vo.setPrice(type.getPrice());
            vo.setArea(type.getArea());
            vo.setBedNum(type.getBedNum());
            vo.setRentType(type.getRentType());
            vo.setCoverImage(type.getCoverImage());
            vo.setIntro(type.getIntro());
            vo.setAvailableCount(remainMap.getOrDefault(type.getId(), 0));
            voList.add(vo);
        }

        return R.success(voList);
    }

    @Operation(summary = "房型详情（可选日期，返回该区间可订量与逐日库存）")
    @GetMapping("/detail/{id}")
    public R<RoomTypeDetailVO> detail(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut) {
        RoomType type = roomTypeService.getById(id);
        if (type == null || !Integer.valueOf(1).equals(type.getStatus())) {
            throw new BusinessException(404, "房型不存在或已下架");
        }

        RoomTypeDetailVO vo = new RoomTypeDetailVO();

        vo.setId(type.getId());
        vo.setTypeName(type.getTypeName());
        vo.setPrice(type.getPrice());
        vo.setArea(type.getArea());
        vo.setBedNum(type.getBedNum());
        vo.setRentType(type.getRentType());
        vo.setCoverImage(type.getCoverImage());
        vo.setIntro(type.getIntro());

        if (checkIn != null || checkOut != null) {
            RoomAvailabilityVO availability = roomInventoryService.availability(id, checkIn, checkOut);
            vo.setAvailableCount(availability.getMinAvailable());
            vo.setDays(availability.getDays());
        } else {
            vo.setAvailableCount(roomInventoryService.countSellableRooms(id));
        }

        // 评论数和评分暂为 0（Step 10 评论模块完成后回填）
        vo.setCommentCount(0);
        vo.setAvgScore(0.0);

        return R.success(vo);
    }

    @Operation(summary = "查询房型在指定日期区间的逐日库存")
    @GetMapping("/availability")
    public R<RoomAvailabilityVO> availability(
            @RequestParam Long roomTypeId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut) {
        RoomType type = roomTypeService.getById(roomTypeId);
        if (type == null || !Integer.valueOf(1).equals(type.getStatus())) {
            throw new BusinessException(404, "房型不存在或已下架");
        }
        return R.success(roomInventoryService.availability(roomTypeId, checkIn, checkOut));
    }

}
