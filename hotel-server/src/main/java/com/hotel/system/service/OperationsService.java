package com.hotel.system.service;

import com.hotel.system.booking.StayDates;
import com.hotel.system.mapper.OperationsMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class OperationsService {
    private final OperationsMapper mapper;
    private final CleanerDirectory directory;

    public Map<String, Object> overview() {
        LocalDate today = LocalDate.now(StayDates.ZONE);
        var metrics = mapper.overview(today, today, today, today.plusDays(1));
        metrics.put("trend", mapper.trend(today, today.plusDays(7)));
        return metrics;
    }

    public List<Map<String, Object>> typeOptions() {
        return mapper.typeOptions();
    }

    public List<Map<String, Object>> rooms() {
        return mapper.rooms();
    }

    public Map<String, Object> dispatch() {
        return Map.of("rooms", mapper.dispatchRooms(), "staff", directory.list());
    }

    public List<Map<String, Object>> members() {
        return mapper.members();
    }

    public List<Map<String, Object>> accounts(String search) {
        return mapper.accounts(search);
    }
}
