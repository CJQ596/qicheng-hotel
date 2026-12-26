package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.dto.AssignUserRoleDTO;
import com.hotel.system.entity.Role;
import com.hotel.system.entity.User;
import com.hotel.system.entity.UserRole;
import com.hotel.system.mapper.RoleMapper;
import com.hotel.system.mapper.UserMapper;
import com.hotel.system.mapper.UserRoleMapper;
import com.hotel.system.service.UserRoleService;
import com.hotel.system.vo.UserRoleVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hotel.system.service.CleanerDirectory;
import org.springframework.jdbc.core.JdbcTemplate;
import com.hotel.system.util.UserContext;
import java.util.TreeSet;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserRoleServiceImpl extends ServiceImpl<UserRoleMapper, UserRole> implements UserRoleService {

    private final CleanerDirectory directory;
    private final JdbcTemplate db;
    private final UserMapper userMapper;
    private final RoleMapper roleMapper;

    @Override
    @Transactional
    public void assignRoles(AssignUserRoleDTO dto) {
        Long uid = dto.getUserId();
        if (uid == null || uid.equals(UserContext.getUserId()))
            throw new BusinessException(403,"不能修改自己的角色");
        directory.lockUsers(uid);
        var before = new TreeSet<>(db.queryForList(
                "SELECT role_id FROM user_role WHERE user_id=? FOR UPDATE",Long.class,uid));
        var after = new TreeSet<Long>();
        if (dto.getRoleIds()!=null) for (Long id : dto.getRoleIds()) {
            if (id==null || !after.add(id)) throw new BusinessException("角色列表无效");
        }
        long worker = directory.roleId();
        if (before.contains(worker)!=after.contains(worker))
            throw new BusinessException(409,"请到保洁人员页面办理入职或离职");
        var ids = new TreeSet<>(before);
        ids.addAll(after);
        for (long id : ids) {
            if (before.contains(id)==after.contains(id)) continue;
            if (db.queryForList("SELECT id FROM role WHERE id=? FOR UPDATE",id).isEmpty())
                throw new BusinessException(409,"角色已变化");
            if (!db.queryForList("SELECT p.id FROM permission p JOIN role_permission rp ON p.id=rp.perm_id "+
                    "WHERE rp.role_id=? AND p.perm_key='clean:staff:manage' FOR SHARE",id).isEmpty())
                directory.require(CleanerDirectory.STAFF);
            if (after.contains(id)) db.update("INSERT INTO user_role(user_id,role_id) VALUES(?,?)",uid,id);
            else db.update("DELETE FROM user_role WHERE user_id=? AND role_id=?",uid,id);
        }
    }

    @Override
    public UserRoleVO getUserRoles(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        UserRoleVO vo = new UserRoleVO();
        vo.setUserId(userId);
        vo.setUsername(user.getUsername());
        vo.setPhone(user.getPhone());

        List<UserRole> userRoles = list(
            new LambdaQueryWrapper<UserRole>().eq(UserRole::getUserId, userId)
        );
        List<Long> roleIds = userRoles.stream().map(UserRole::getRoleId).collect(Collectors.toList());
        vo.setRoleIds(roleIds);

        if (!roleIds.isEmpty()) {
            List<Role> roles = roleMapper.selectBatchIds(roleIds);
            vo.setRoleNames(roles.stream().map(Role::getRoleName).collect(Collectors.toList()));
        } else {
            vo.setRoleNames(Collections.emptyList());
        }
        return vo;
    }

    @Override
    public List<Long> getRoleIdsByUserId(Long userId) {
        List<UserRole> userRoles = list(
            new LambdaQueryWrapper<UserRole>().eq(UserRole::getUserId, userId)
        );
        return userRoles.stream().map(UserRole::getRoleId).collect(Collectors.toList());
    }
}
