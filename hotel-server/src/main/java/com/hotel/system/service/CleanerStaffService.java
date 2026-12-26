package com.hotel.system.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.hotel.system.booking.StayDates;
import com.hotel.system.common.BusinessException;
import com.hotel.system.dto.StaffRequest.*;
import com.hotel.system.util.ValidateUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import com.hotel.system.mapper.CleanerMapper;
import com.hotel.system.mapper.StaffRoleMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(isolation = Isolation.READ_COMMITTED)
public class CleanerStaffService {
    private final CleanerMapper cleaners;
    private final StaffRoleMapper roles;
    private final CleanerDirectory directory;
    private final CleanerAuditService audit;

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
        var result = cleaners.lookup(phone(input));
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
        if (input.status()!=null && !List.of(0,1).contains(input.status()))
            throw new BusinessException("无效在职状态");
        String name = text(input.name(),50,false);
        String number = text(input.cleanerNo(),24,false);
        String phone = text(input.phone(),11,false);
        if (!phone.isEmpty()) phone = phone(phone);
        long total = cleaners.countFiltered(input.status(), name, phone, number);
        var rows = cleaners.profiles(input.status(), name, phone, number, size, (page-1L)*size);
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
        for (var counts : cleaners.counts(byUser.keySet())) {
            byUser.get(((Number) counts.get("userId")).longValue()).putAll(counts);
        }
    }

    public Map<String,Object> detail(long id) {
        var rows = cleaners.detail(id);
        if (rows.isEmpty()) throw new BusinessException(404,"档案不存在");
        counts(rows);
        var row = rows.get(0);
        row.put("history",history(id,1,10));
        return row;
    }

    public Page<Map<String,Object>> history(long id,int page,int size) {
        validatePage(page,size);
        long total = cleaners.countEvents(id);
        var rows = cleaners.history(id, size, (page-1L)*size);
        return new Page<Map<String,Object>>(page,size,total).setRecords(rows);
    }

    private void lock(Long uid) {
        directory.lockUsers(uid);
        directory.require(CleanerDirectory.STAFF);
    }

    private void grant(long uid) {
        try {
            roles.grant(uid,directory.roleId());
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
            cleaners.hire(uid,employeeNo(uid),text(input.name(),50,true),text(input.remark(),255,false),LocalDate.now(StayDates.ZONE));
        } catch (DuplicateKeyException ex) {
            throw new BusinessException(409,"账号或工号已存在");
        }
        grant(uid);
        long id = cleaners.staffId(uid);
        audit.staff("hire","保洁入职",id,uid,0);
        return detail(id);
    }

    private long current(long id,Long version,int expected) {
        if (version==null || version<0) throw new BusinessException("请刷新档案后重试");
        var ids = cleaners.owners(id);
        if (ids.isEmpty()) throw new BusinessException(404,"档案不存在");
        long uid = ids.get(0);
        lock(uid);
        if (cleaners.lockCurrent(id,uid,expected,version).isEmpty()) throw new BusinessException(409,"档案已变化，请刷新");
        return uid;
    }

    private void changed(int rows) {
        if (rows!=1) throw new BusinessException(409,"档案或角色已变化，请核对");
    }

    public Map<String,Object> edit(long id,Edit input) {
        long uid = current(id,input.version(),1);
        changed(cleaners.edit(text(input.name(),50,true),text(input.remark(),255,false),id,input.version()));
        audit.staff("edit","修改保洁档案",id,uid,input.version()+1);
        return detail(id);
    }

    public Map<String,Object> change(long id,Long version,boolean rehire) {
        long uid = current(id,version,rehire ? 0 : 1);
        var pending = cleaners.lockPending(uid);
        if (!pending.isEmpty()) throw new BusinessException(409,String.format(
                "尚有 %d 条未完成任务，待开始 %d 条、进行中 %d 条、异常 %d 条。请先完成或交接。",
                pending.size(),Collections.frequency(pending,2),Collections.frequency(pending,3),Collections.frequency(pending,5)));
        var today = LocalDate.now(StayDates.ZONE);
        if (rehire) {
            if (cleaners.activeAccount(uid).isEmpty())
                throw new BusinessException(409,"账号不可用");
            grant(uid);
            changed(cleaners.rehire(today,id,version));
        } else {
            changed(roles.revoke(uid,directory.roleId()));
            changed(cleaners.leave(today,id,version));
        }
        audit.staff(rehire?"rehire":"leave",rehire?"保洁复职":"保洁离职",id,uid,version+1);
        return detail(id);
    }
}
