package com.hotel.system.dto;

import lombok.Data;

@Data
public class CleanTaskAssignDTO {

    private Long taskId;
    private Long version;
    private Long fromUserId;
    private Boolean handover;

    private Long cleanerId;
}
