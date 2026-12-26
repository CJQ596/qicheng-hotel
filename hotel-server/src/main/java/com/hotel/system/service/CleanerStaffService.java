package com.hotel.system.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.booking.StayDates;
import com.hotel.system.common.BusinessException;
import com.hotel.system.dto.StaffRequest.*;
import com.hotel.system.util.ValidateUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(isolation = Isolation.READ_COMMITTED)
public class CleanerStaffService {
    private final JdbcTemplate db;
    private final CleanerDirectory directory;
    private final CleanerAuditService audit;

    private static final String SOURCE = " FROM cleaner c JOIN user u ON c.user_id=u.id ";
    private static final String SELECT = """
        SELECT c.id staffId,u.id userId,c.cleaner_no cleanerNo,c.name,c.status,
               CONCAT(LEFT(u.phone,3),'****',RIGHT(u.phone,4)) maskedPhone,
               (u.status=1 AND u.is_deleted=0) accountAvailable,c.version,
               c.hire_date hireDate,c.leave_date leaveDate,
        """ + "(" + CleanerDirectory.ELIGIBLE + ") eligible";

    public static String employeeNo(long id) {
        return String.format(Locale.ROOT, "BJ%06d", id);
    }

    private static String text(String value, int limit, boolean required) {
        String s = value == null ? "" : value.strip();
        if (s.length()>limit || (required && s.isEmpty())) throw new BusinessException("请检查必填项及长度");
        return s;
    }

    private String phone(String value) {
        String number = text(value, 11, true);
        if (!ValidateUtil.isPhoneValid(number)) throw new BusinessException("请输入完整手机号");
        return number;
    }

    public Map<String,Object> lookup(String input) {
        var result = db.queryForList("""
            SELECT u.id userId,u.username nickname,CONCAT(LEFT(u.phone,3),'****',RIGHT(u.phone,4)) maskedPhone,
                   c.id staffId,c.cleaner_no cleanerNo,
                   CASE WHEN u.status<>1 OR u.is_deleted<>0 THEN 'UNAVAILABLE'
                        WHEN c.id IS NULL THEN 'AVAILABLE' WHEN c.status=1 THEN 'ACTIVE' ELSE 'LEFT' END AS matchType
            FROM user u LEFT JOIN cleaner c ON c.user_id=u.id WHERE u.phone=?
            """, phone(input));
        if (result.isEmpty()) return Map.of("match","UNREGISTERED");
        var user = result.get(0);
        if ("UNAVAILABLE".equals(user.get("matchType"))) return Map.of("match","UNAVAILABLE");
        user.put("match",user.remove("matchType"));
        return user;
    }

    public Page<Map<String,Object>> page(Search input) {
        int page = input.pageNum()==null ? 1 : input.pageNum();
        int size = input.pageSize()==null ? 10 : input.pageSize();
        validatePage(page,size);
        var where = new StringBuilder(" WHERE 1=1");
        var args = new ArrayList<Object>();
        if (input.status()!=null) {
            if (!List.of(0,1).contains(input.status())) throw new BusinessException("无效在职状态");
            where.append(" AND c.status=?");
            args.add(input.status());
        }
        if (!text(input.name(),50,false).isEmpty()) {
            where.append(" AND LOCATE(?,c.name)>0");
            args.add(input.name().strip());
        }
        if (!text(input.phone(),11,false).isEmpty()) {
            where.append(" AND u.phone=?");
            args.add(phone(input.phone()));
        }
        if (!text(input.cleanerNo(),24,false).isEmpty()) {
            where.append(" AND c.cleaner_no=?");
            args.add(input.cleanerNo().strip());
        }
        long total = db.queryForObject("SELECT COUNT(*)"+SOURCE+where,Long.class,args.toArray());
        args.add(size);
        args.add((page-1L)*size);
        var rows = db.queryForList(SELECT+SOURCE+where+" ORDER BY c.id DESC LIMIT ? OFFSET ?",args.toArray());
        counts(rows);
        return new Page<Map<String,Object>>(page,size,total).setRecords(rows);
    }

    private static void validatePage(int page, int size) {
        if (page<1 || size<1 || size>100) throw new BusinessException("分页参数无效");
    }

    private void counts(List<Map<String,Object>> rows) {
        if (rows.isEmpty()) return;
        var byUser = new HashMap<Long,Map<String,Object>>();
        for (var row : rows) {
            byUser.put(((Number)row.get("userId")).longValue(),row);
            for (String field : List.of("completedCount","unfinishedCount","exceptionCount","assignedCount","progressCount"))
                row.put(field,0);
        }
        db.query("""
            SELECT cleaner_id,COUNT(IF(status=4,1,NULL)),COUNT(IF(status IN (2,3,5),1,NULL)),
                   COUNT(IF(status=5,1,NULL)),COUNT(IF(status=2,1,NULL)),COUNT(IF(status=3,1,NULL))
            FROM clean_task WHERE cleaner_id IN (
            """ + String.join(",",Collections.nCopies(rows.size(),"?")) + ") GROUP BY cleaner_id", rs -> {
            var row = byUser.get(rs.getLong(1));
            row.put("completedCount",rs.getLong(2));
            row.put("unfinishedCount",rs.getLong(3));
            row.put("exceptionCount",rs.getLong(4));
            row.put("assignedCount",rs.getLong(5));
            row.put("progressCount",rs.getLong(6));
        },byUser.keySet().toArray());
    }

    public Map<String,Object> detail(long id) {
        var rows = db.queryForList(SELECT+",c.remark,c.create_time createTime,c.update_time updateTime"+
                SOURCE+" WHERE c.id=?",id);
        if (rows.isEmpty()) throw new BusinessException(404,"档案不存在");
        counts(rows);
        var row = rows.get(0);
        row.put("history",history(id,1,10));
        return row;
    }

    public Page<Map<String,Object>> history(long id,int page,int size) {
        validatePage(page,size);
        String where = """
            FROM sys_log WHERE method IN ('cleaner.import','cleaner.hire','cleaner.leave','cleaner.rehire')
            AND JSON_EXTRACT(IF(JSON_VALID(params),params,'{}'),'$.staffId')=?
            """;
        long total = db.queryForObject("SELECT COUNT(*) "+where,Long.class,id);
        var rows = db.queryForList("SELECT operation,create_time createTime "+where+
                " ORDER BY create_time DESC,id DESC LIMIT ? OFFSET ?",id,size,(page-1L)*size);
        return new Page<Map<String,Object>>(page,size,total).setRecords(rows);
    }

    private void lock(Long uid) {
        directory.lockUsers(uid);
        directory.require(CleanerDirectory.STAFF);
    }

    private void grant(long uid) {
        try {
            db.update("INSERT INTO user_role(user_id,role_id) VALUES(?,?)",uid,directory.roleId());
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(409,"已有保洁角色，请核对档案");
        }
    }

    public Map<String,Object> hire(Hire input) {
        Long uid = input.userId();
        lock(uid);
        var user = lookup(input.phone());
        if (!uid.equals(user.get("userId")) || !"AVAILABLE".equals(user.get("match")))
            throw new BusinessException(409,"账号不可用或已有档案，请重新查找或办理复职");
        try {
            db.update("INSERT INTO cleaner(user_id,cleaner_no,name,remark,status,hire_date) VALUES(?,?,?,?,1,?)",
                    uid,employeeNo(uid),text(input.name(),50,true),text(input.remark(),255,false),LocalDate.now(StayDates.ZONE));
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(409,"账号或工号已存在");
        }
        grant(uid);
        long id = db.queryForObject("SELECT id FROM cleaner WHERE user_id=?",Long.class,uid);
        audit.staff("hire","保洁入职",id,uid,0);
        return detail(id);
    }

    private long current(long id,Long version,int expected) {
        if (version==null || version<0) throw new BusinessException("请刷新档案后重试");
        var ids = db.queryForList("SELECT user_id FROM cleaner WHERE id=?",Long.class,id);
        if (ids.isEmpty()) throw new BusinessException(404,"档案不存在");
        long uid = ids.get(0);
        lock(uid);
        if (db.queryForList("SELECT id FROM cleaner WHERE id=? AND user_id=? AND status=? AND version=? FOR UPDATE",
                id,uid,expected,version).isEmpty()) throw new BusinessException(409,"档案已变化，请刷新");
        return uid;
    }

    private void changed(int rows) {
        if (rows!=1) throw new BusinessException(409,"档案或角色已变化，请核对");
    }

    public Map<String,Object> edit(long id,Edit input) {
        long uid = current(id,input.version(),1);
        changed(db.update("UPDATE cleaner SET name=?,remark=?,version=version+1 WHERE id=? AND version=?",
                text(input.name(),50,true),text(input.remark(),255,false),id,input.version()));
        audit.staff("edit","修改保洁档案",id,uid,input.version()+1);
        return detail(id);
    }

    public Map<String,Object> change(long id,Long version,boolean rehire) {
        long uid = current(id,version,rehire ? 0 : 1);
        var pending = db.queryForList("SELECT status FROM clean_task WHERE cleaner_id=? AND status IN (2,3,5) FOR UPDATE",
                Integer.class,uid);
        if (!pending.isEmpty()) throw new BusinessException(409,String.format(
                "尚有 %d 条未完成任务，待开始 %d 条、进行中 %d 条、异常 %d 条。请先完成或交接。",
                pending.size(),Collections.frequency(pending,2),Collections.frequency(pending,3),Collections.frequency(pending,5)));
        var today = LocalDate.now(StayDates.ZONE);
        if (rehire) {
            if (db.queryForList("SELECT id FROM user WHERE id=? AND status=1 AND is_deleted=0",uid).isEmpty())
                throw new BusinessException(409,"账号不可用");
            grant(uid);
            changed(db.update("UPDATE cleaner SET status=1,hire_date=?,leave_date=NULL,version=version+1 WHERE id=? AND version=?",
                    today,id,version));
        } else {
            changed(db.update("DELETE FROM user_role WHERE user_id=? AND role_id=?",uid,directory.roleId()));
            changed(db.update("UPDATE cleaner SET status=0,leave_date=?,version=version+1 WHERE id=? AND version=?",
                    today,id,version));
        }
        audit.staff(rehire?"rehire":"leave",rehire?"保洁复职":"保洁离职",id,uid,version+1);
        return detail(id);
    }
}
