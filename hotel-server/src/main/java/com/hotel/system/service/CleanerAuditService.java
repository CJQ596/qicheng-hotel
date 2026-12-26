package com.hotel.system.service;

import com.hotel.system.common.BusinessException;
import com.hotel.system.util.UserContext;
import com.hotel.system.booking.StayDates;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class CleanerAuditService {
    private final JdbcTemplate db;

    public void staff(String action, String title, long id, long target, long version) {
        write(action, title, "JSON_OBJECT('staffId',?,'targetUserId',?,'version',?)", id, target, version);
    }

    public void dispatch(String action, String title, long task, Long from, Long to, int status,
                         long version, LocalDateTime started) {
        write(action, title, """
            JSON_OBJECT('taskId',?,'fromUserId',?,'toUserId',?,'fromStatus',?,'toStatus',2,
                        'version',?,'previousStart',?)
            """, task, from, to, status, version,
                started == null ? null : started.atZone(StayDates.ZONE).toEpochSecond());
    }

    private void write(String action, String title, String json, Object... values) {
        var args = new java.util.ArrayList<Object>();
        args.add(title);
        args.add("cleaner." + action);
        java.util.Collections.addAll(args, values);
        args.add(LocalDateTime.now(StayDates.ZONE));
        args.add(UserContext.getUserId());
        int rows = db.update("INSERT INTO sys_log(user_id,username,operation,method,params,create_time) " +
                "SELECT id,username,?,?," + json + ",? FROM user WHERE id=?", args.toArray());
        if (rows != 1) throw new BusinessException(409, "操作记录写入失败");
    }
}
