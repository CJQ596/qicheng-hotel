package com.hotel.system.dto;

public record CleanTaskTransferDTO(Long taskId, Long fromUserId, Long toUserId, Integer expectedStatus,
                                   Long version, Boolean stopConfirmed) {}
