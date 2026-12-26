package com.hotel.system.service;

import com.hotel.system.common.BusinessException;
import com.hotel.system.util.UserContext;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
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
    private final JdbcTemplate db;

    // c 和 u 分别为档案和账号。只认专属角色，不能用其他角色的同名权限替代。
    public static final String ELIGIBLE = """
        c.status=1 AND u.status=1 AND u.is_deleted=0 AND EXISTS (
          SELECT 1 FROM user_role ur JOIN role r ON r.id=ur.role_id
          JOIN role_permission rp ON rp.role_id=r.id JOIN permission p ON p.id=rp.perm_id
          WHERE ur.user_id=u.id AND r.role_name='保洁人员' AND p.perm_key='clean:task:my'
          AND NOT EXISTS (SELECT 1 FROM role_permission x WHERE x.role_id=r.id AND x.perm_id<>p.id))
        """;
    private static final String FROM = " FROM cleaner c JOIN user u ON u.id=c.user_id WHERE " + ELIGIBLE;

    public List<Map<String,Object>> list() {
        return db.queryForList("SELECT u.id,CONCAT(c.name,' · ',c.cleaner_no) label" + FROM + " ORDER BY c.id");
    }

    public boolean eligible(Long id) {
        return db.queryForObject("SELECT COUNT(*)" + FROM + " AND u.id=?", Long.class, id) == 1;
    }

    public void lockUsers(Long... ids) {
        var ordered = new TreeSet<Long>();
        for (Long id : ids) {
            if (id == null || id <= 0) throw new BusinessException("请选择有效账号");
            ordered.add(id);
        }
        for (Long id : ordered) {
            if (db.queryForList("SELECT id FROM user WHERE id=? FOR UPDATE", id).isEmpty())
                throw new BusinessException(404, "账号不存在");
        }
        for (Long id : ordered)
            db.queryForList("SELECT id FROM cleaner WHERE user_id=? FOR UPDATE", id);
    }

    public long roleId() {
        var ids = db.queryForList("""
            SELECT r.id FROM role r JOIN role_permission rp ON rp.role_id=r.id
            JOIN permission p ON rp.perm_id=p.id WHERE r.role_name=? AND p.perm_key=?
            AND (SELECT COUNT(*) FROM role_permission WHERE role_id=r.id)=1
            """, Long.class, ROLE, MY);
        if (ids.size()!=1) throw new BusinessException(409, "保洁角色配置异常，请先核对");
        return ids.get(0);
    }

    public Set<String> management(Long userId) {
        return new HashSet<>(db.queryForList("""
            SELECT p.perm_key FROM user u JOIN user_role ur ON u.id=ur.user_id
            JOIN role_permission rp ON ur.role_id=rp.role_id JOIN permission p ON rp.perm_id=p.id
            WHERE u.id=? AND u.status=1 AND u.is_deleted=0 AND p.perm_key IN (?,?)
            """, String.class, userId, STAFF, DISPATCH));
    }

    public void require(String key) {
        if (!management(UserContext.getUserId()).contains(key))
            throw new BusinessException(403, "无操作权限");
    }

    public void requireWorker() {
        if (!eligible(UserContext.getUserId())) throw new BusinessException(403, "当前无保洁工作资格");
    }
}
