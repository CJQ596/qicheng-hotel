package com.hotel.system.service.impl;
import com.hotel.system.common.BusinessException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.hotel.system.common.PageQuery;
import com.hotel.system.dto.AssignPermDTO;
import com.hotel.system.dto.RoleCreateDTO;
import com.hotel.system.dto.RoleUpdateDTO;
import com.hotel.system.entity.Permission;
import com.hotel.system.entity.Role;
import com.hotel.system.entity.RolePermission;
import com.hotel.system.entity.UserRole;
import com.hotel.system.mapper.PermissionMapper;
import com.hotel.system.mapper.RoleMapper;
import com.hotel.system.mapper.RolePermissionMapper;
import com.hotel.system.mapper.UserRoleMapper;
import com.hotel.system.service.RoleService;
import com.hotel.system.util.RedisUtil;
import com.hotel.system.vo.PermissionVO;
import com.hotel.system.vo.RoleVO;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.hotel.system.service.CleanerDirectory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RoleServiceImpl extends ServiceImpl<RoleMapper, Role> implements RoleService {

    private final RolePermissionMapper rolePermissionMapper;
    private final PermissionMapper permissionMapper;
    private final UserRoleMapper userRoleMapper;
    private final RedisUtil redisUtil;
    private final CleanerDirectory directory;
    private final JdbcTemplate db;

    private boolean managed(String name) {
        return CleanerDirectory.ROLE.equals(name) || CleanerDirectory.ADMIN.equals(name);
    }

    private void editable(Long id) {
        var names = db.queryForList("SELECT role_name FROM role WHERE id=? FOR UPDATE",String.class,id);
        if (names.isEmpty()) throw new BusinessException(404,"角色不存在");
        if (managed(names.get(0))) throw new BusinessException(409,"受管角色不可更改");
    }

    private void invalidate(Long id) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                try {
                    redisUtil.delete(ROLE_PERM_CACHE_PREFIX + id);
                } catch (RuntimeException ex) {
                    log.warn("权限缓存清理失败，角色 ID " + id + " " + ex.getClass().getSimpleName());
                }
            }
        });
    }

    private static final String ROLE_PERM_CACHE_PREFIX = "role:perm:single:";
    private static final long CACHE_TTL_SECONDS = 1800; // 30 min

    @Override
    public Page<RoleVO> pageRoles(PageQuery pageQuery) {
        Page<Role> page = page(new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize()));
        List<RoleVO> voList = page.getRecords().stream().map(role -> {
            RoleVO vo = new RoleVO();
            BeanUtils.copyProperties(role, vo);
            vo.setManaged(managed(role.getRoleName()));
            List<Long> permIds = getPermIdsByRoleId(role.getId());
            vo.setPermIds(permIds);
            return vo;
        }).collect(Collectors.toList());
        Page<RoleVO> voPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    @Override
    public List<RoleVO> listAll() {
        return list().stream().map(role -> {
            RoleVO vo = new RoleVO();
            BeanUtils.copyProperties(role, vo);
            vo.setManaged(managed(role.getRoleName()));
            return vo;
        }).collect(Collectors.toList());
    }

    @Override
    public RoleVO createRole(RoleCreateDTO dto) {
        if (managed(dto.getRoleName())) throw new BusinessException(409,"受管角色不可重复创建");
        Role role = new Role();
        role.setRoleName(dto.getRoleName());
        role.setRemark(dto.getRemark());
        save(role);
        RoleVO vo = new RoleVO();
        BeanUtils.copyProperties(role, vo);
        vo.setManaged(managed(role.getRoleName()));
        return vo;
    }

    @Override
    @Transactional
    public void updateRole(RoleUpdateDTO dto) {
        editable(dto.getId());
        if (managed(dto.getRoleName())) throw new BusinessException(409,"不能使用受管角色名");
        Role role = getById(dto.getId());
        if (role == null) {
            throw new BusinessException("角色不存在");
        }
        if (dto.getRoleName() != null) {
            role.setRoleName(dto.getRoleName());
        }
        if (dto.getRemark() != null) {
            role.setRemark(dto.getRemark());
        }
        updateById(role);
    }

    @Override
    @Transactional
    public void deleteRole(Long id) {
        editable(id);
        if (db.queryForObject("SELECT COUNT(*) FROM role_permission rp JOIN permission p ON p.id=rp.perm_id "+
                "WHERE rp.role_id=? AND p.perm_key=?",Integer.class,id,CleanerDirectory.STAFF)>0)
            directory.require(CleanerDirectory.STAFF);
        removeById(id);
        // 清理关联数据
        rolePermissionMapper.delete(new LambdaQueryWrapper<RolePermission>().eq(RolePermission::getRoleId, id));
        userRoleMapper.delete(new LambdaQueryWrapper<UserRole>().eq(UserRole::getRoleId, id));
        invalidate(id);
    }

    @Override
    @Transactional
    public void assignPermissions(AssignPermDTO dto) {
        editable(dto.getRoleId());
        var before = new HashSet<>(getPermIdsByRoleId(dto.getRoleId()));
        var after = new HashSet<Long>(dto.getPermIds()==null ? List.of() : dto.getPermIds());
        for (Permission perm : permissionMapper.selectList(null)) {
            if (before.contains(perm.getId()) == after.contains(perm.getId())) continue;
            if (CleanerDirectory.MY.equals(perm.getPermKey()) && after.contains(perm.getId()))
                throw new BusinessException(409,"请通过保洁人员页面办理入职");
            if (CleanerDirectory.STAFF.equals(perm.getPermKey())) directory.require(CleanerDirectory.STAFF);
        }
        // 清理旧权限
        rolePermissionMapper.delete(
            new LambdaQueryWrapper<RolePermission>().eq(RolePermission::getRoleId, dto.getRoleId())
        );
        // 插入新权限
        if (dto.getPermIds() != null && !dto.getPermIds().isEmpty()) {
            List<RolePermission> list = dto.getPermIds().stream().map(permId -> {
                RolePermission rp = new RolePermission();
                rp.setRoleId(dto.getRoleId());
                rp.setPermId(permId);
                return rp;
            }).collect(Collectors.toList());
            for (RolePermission rp : list) {
                rolePermissionMapper.insert(rp);
            }
        }
        // 清理 Redis 缓存
        invalidate(dto.getRoleId());
    }

    @Override
    public List<PermissionVO> getRolePermissions(Long roleId) {
        List<RolePermission> rpList = rolePermissionMapper.selectList(
            new LambdaQueryWrapper<RolePermission>().eq(RolePermission::getRoleId, roleId)
        );
        if (rpList.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> permIds = rpList.stream().map(RolePermission::getPermId).collect(Collectors.toList());
        List<Permission> perms = permissionMapper.selectBatchIds(permIds);
        return perms.stream().map(p -> {
            PermissionVO vo = new PermissionVO();
            BeanUtils.copyProperties(p, vo);
            return vo;
        }).collect(Collectors.toList());
    }

    @Override
    public Set<String> getRolePermKeys(Long roleId) {
        String cacheKey = ROLE_PERM_CACHE_PREFIX + roleId;
        Object cached = redisUtil.get(cacheKey);
        if (cached instanceof Set) {
            @SuppressWarnings("unchecked")
            Set<String> cachedSet = (Set<String>) cached;
            return cachedSet;
        }
        // 查库
        List<RolePermission> rpList = rolePermissionMapper.selectList(
            new LambdaQueryWrapper<RolePermission>().eq(RolePermission::getRoleId, roleId)
        );
        if (rpList.isEmpty()) {
            return Collections.emptySet();
        }
        List<Long> permIds = rpList.stream().map(RolePermission::getPermId).collect(Collectors.toList());
        List<Permission> perms = permissionMapper.selectBatchIds(permIds);
        Set<String> permKeys = perms.stream().map(Permission::getPermKey).collect(Collectors.toSet());
        // 缓存
        redisUtil.setWithExpire(cacheKey, (java.io.Serializable) permKeys, CACHE_TTL_SECONDS);
        return permKeys;
    }

    @Override
    public Set<String> getUserPermKeys(Long userId) {
        List<UserRole> userRoles = userRoleMapper.selectList(
            new LambdaQueryWrapper<UserRole>().eq(UserRole::getUserId, userId)
        );
        if (userRoles.isEmpty()) {
            return Collections.emptySet();
        }
        Set<String> allPermKeys = new HashSet<>();
        for (UserRole ur : userRoles) {
            allPermKeys.addAll(getRolePermKeys(ur.getRoleId()));
        }
        allPermKeys.removeAll(Set.of(CleanerDirectory.MY,CleanerDirectory.STAFF,CleanerDirectory.DISPATCH));
        allPermKeys.addAll(directory.management(userId));
        if (directory.eligible(userId)) allPermKeys.add(CleanerDirectory.MY);
        return allPermKeys;
    }

    private List<Long> getPermIdsByRoleId(Long roleId) {
        List<RolePermission> rpList = rolePermissionMapper.selectList(
            new LambdaQueryWrapper<RolePermission>().eq(RolePermission::getRoleId, roleId)
        );
        return rpList.stream().map(RolePermission::getPermId).collect(Collectors.toList());
    }
}
