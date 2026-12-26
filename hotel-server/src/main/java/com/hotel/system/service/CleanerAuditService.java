package com.hotel.system.service;

import com.hotel.system.common.BusinessException;
import com.hotel.system.util.UserContext;
import com.hotel.system.booking.StayDates;
import lombok.RequiredArgsConstructor;
import com.hotel.system.mapper.CleanerAuditMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class CleanerAuditService {
    private final CleanerAuditMapper audit;

    public void staff(String action, String title, long id, long target, long version) {
        check(audit.staff(title, "cleaner." + action, id, target, version,
                LocalDateTime.now(StayDates.ZONE), UserContext.getUserId()));
    }

    public void dispatch(String action, String title, long task, Long from, Long to, int status,
                         long version, LocalDateTime started) {
        Long previous = started == null ? null : started.atZone(StayDates.ZONE).toEpochSecond();
        check(audit.dispatch(title, "cleaner." + action, task, from, to, status, version, previous,
                LocalDateTime.now(StayDates.ZONE), UserContext.getUserId()));
    }

    private void check(int rows) {
        if (rows != 1) throw new BusinessException(409, "操作记录写入失败");
    }
}
