package com.hotel.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class Cleaner {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String cleanerNo;
    private String name;
    private Integer status;
    private LocalDate hireDate;
    private LocalDate leaveDate;
    private String remark;
    private Long version;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
