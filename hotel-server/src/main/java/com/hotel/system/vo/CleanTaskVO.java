package com.hotel.system.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class CleanTaskVO {

    private Long id;
    private Long version;
    private String cleanerNo;

    private Long roomId;
    private Integer floor;

    private String roomNum;

    private Long cleanerId;

    private String cleanerName;

    private Integer status;

    private String statusDesc;

    private LocalDateTime assignTime;

    private LocalDateTime startTime;

    private LocalDateTime finishTime;

    private String errorDesc;

    private LocalDateTime createTime;
}
