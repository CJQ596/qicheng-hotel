package com.hotel.system.service;

import com.hotel.system.common.BusinessException;
import com.hotel.system.util.UserContext;
import lombok.RequiredArgsConstructor;
import com.hotel.system.mapper.CleanerMapper;
import org.springframework.stereotype.Service;

import java.util.*;

@Service
@RequiredArgsConstructor
public class CleanerDirectory {
    public static final String STAFF = "clean:staff:manage";
    public static final String DISPATCH = "clean:task:manage";
    public static final String MY = "clean:task:my";
    public static final String ROLE = "保洁人员";
    public static final String ADMIN = "超级管理员";
    private final CleanerMapper cleaners;

    public List<Map<String,Object>> list() {
        return cleaners.options();
    }

    public boolean eligible(Long id) {
        return cleaners.eligibleCount(id) == 1;
    }

    public void lockUsers(Long... ids) {
        var ordered = new TreeSet<Long>();
        for (Long id : ids) {
            if (id == null || id <= 0) throw new BusinessException("请选择有效账号");
            ordered.add(id);
        }
        for (Long id : ordered) {
            if (cleaners.lockUser(id).isEmpty())
                throw new BusinessException(404, "账号不存在");
        }
        for (Long id : ordered)
            cleaners.lockProfile(id);
    }

    public long roleId() {
        var ids = cleaners.exclusiveRoleIds(ROLE, MY);
        if (ids.size()!=1) throw new BusinessException(409, "保洁角色配置异常，请先核对");
        return ids.get(0);
    }

    public Set<String> management(Long userId) {
        return cleaners.management(userId, STAFF, DISPATCH);
    }

    public void require(String key) {
        if (!management(UserContext.getUserId()).contains(key))
            throw new BusinessException(403, "无操作权限");
    }

    public void requireWorker() {
        if (!eligible(UserContext.getUserId())) throw new BusinessException(403, "当前无保洁工作资格");
    }
}
