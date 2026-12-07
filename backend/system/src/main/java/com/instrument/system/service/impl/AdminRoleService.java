package com.instrument.system.service.impl;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.instrument.common.constant.Constants;
import com.instrument.common.constant.UserConstants;
import com.instrument.common.core.domain.entity.SysDept;
import com.instrument.common.core.domain.entity.SysMenu;
import com.instrument.common.core.domain.entity.SysRole;
import com.instrument.common.enums.UserStatus;
import com.instrument.common.exception.ApiException;
import com.instrument.common.exception.ServiceException;
import com.instrument.common.utils.SecurityUtils;
import com.instrument.system.mapper.SysRoleMapper;
import com.instrument.system.service.ISysDeptService;
import com.instrument.system.service.ISysMenuService;
import com.instrument.system.service.ISysRoleService;

@Service
public class AdminRoleService
{
    private final ISysRoleService roles;
    private final ISysMenuService menus;
    private final ISysDeptService departments;
    private final SysRoleMapper roleMapper;

    public AdminRoleService(ISysRoleService roles, ISysMenuService menus, ISysDeptService departments,
            SysRoleMapper roleMapper)
    {
        this.roles = roles;
        this.menus = menus;
        this.departments = departments;
        this.roleMapper = roleMapper;
    }

    public SysRole find(long id)
    {
        SysRole role = roles.selectRoleById(id);
        if (role == null || UserStatus.DELETED.getCode().equals(role.getDelFlag()))
        {
            throw new ApiException(404, "NOT_FOUND", "角色不存在");
        }
        try
        {
            roles.checkRoleDataScope(id);
        }
        catch (ServiceException error)
        {
            throw new ApiException(403, "FORBIDDEN", "没有权限访问该角色");
        }
        return role;
    }

    @Transactional
    public long create(SysRole role)
    {
        ensureUnique(role);
        checkMenus(Arrays.asList(role.getMenuIds()));
        checkScope(role.getDataScope(), role.getDeptIds());
        role.setCreateBy(SecurityUtils.getUsername());
        try
        {
            roles.insertRole(role);
            roles.authDataScope(role);
        }
        catch (DuplicateKeyException error)
        {
            throw duplicate();
        }
        return role.getRoleId();
    }

    @Transactional
    public int update(SysRole input)
    {
        long id = input.getRoleId();
        if (input.getDataScope() != null)
        {
            checkScope(input.getDataScope(), input.getDeptIds());
        }
        preserveTreeSettings(input, findMutable(id));
        ensureUnique(input);
        if (input.getMenuIds() != null)
        {
            Set<Long> requested = new HashSet<>(Arrays.asList(input.getMenuIds()));
            Set<Long> current = new HashSet<>(menus.selectMenuListByRoleId(id));
            Set<Long> changed = new HashSet<>(requested);
            changed.removeAll(current);
            current.removeAll(requested);
            changed.addAll(current);
            checkMenus(changed);
        }
        input.setUpdateBy(SecurityUtils.getUsername());
        try
        {
            if (input.getMenuIds() == null)
            {
                roles.updateRoleStatus(input);
            }
            else
            {
                roles.updateRole(input);
            }
            if (input.getDataScope() != null)
            {
                roles.authDataScope(input);
            }
        }
        catch (DuplicateKeyException error)
        {
            throw duplicate();
        }
        return 1;
    }

    @Transactional
    public int changeStatus(SysRole input)
    {
        preserveTreeSettings(input, findMutable(input.getRoleId()));
        input.setUpdateBy(SecurityUtils.getUsername());
        return roles.updateRoleStatus(input);
    }

    @Transactional
    public int changeScope(SysRole input)
    {
        checkScope(input.getDataScope(), input.getDeptIds());
        preserveTreeSettings(input, findMutable(input.getRoleId()));
        input.setUpdateBy(SecurityUtils.getUsername());
        roles.authDataScope(input);
        return 1;
    }

    @Transactional
    public int delete(List<Long> ids)
    {
        ids.stream().sorted().forEach(this::lockMutable);
        for (Long id : ids)
        {
            find(id);
            if (roles.countUserRoleByRoleId(id) != 0)
            {
                throw new ApiException(409, "CONFLICT", "角色仍在使用，请先解除绑定");
            }
        }
        return roles.deleteRoleByIds(ids.toArray(Long[]::new));
    }

    private SysRole findMutable(long id)
    {
        lockMutable(id);
        return find(id);
    }

    private void lockMutable(long id)
    {
        if (SysRole.isAdmin(id))
        {
            throw new ApiException(403, "FORBIDDEN", "内置管理员角色受保护");
        }
        if (roleMapper.lockRole(id) == null)
        {
            throw new ApiException(404, "NOT_FOUND", "角色不存在");
        }
    }

    private void preserveTreeSettings(SysRole input, SysRole current)
    {
        input.setMenuCheckStrictly(current.isMenuCheckStrictly());
        input.setDeptCheckStrictly(current.isDeptCheckStrictly());
    }

    private void ensureUnique(SysRole role)
    {
        if (!roles.checkRoleNameUnique(role) || !roles.checkRoleKeyUnique(role))
        {
            throw duplicate();
        }
    }

    private ApiException duplicate()
    {
        return new ApiException(409, "CONFLICT", "角色名称或权限字符已存在");
    }

    private void checkMenus(Collection<Long> menuIds)
    {
        if (menuIds.isEmpty())
        {
            return;
        }
        Set<Long> allowed = menus.selectMenuList(SecurityUtils.getUserId()).stream()
            .filter(menu -> !menu.requiresSuperAdmin())
            .filter(menu -> SecurityUtils.isAdmin() || menu.getPerms() == null || menu.getPerms().isBlank()
                || SecurityUtils.hasPermi(menu.getPerms()))
            .map(SysMenu::getMenuId).collect(Collectors.toSet());
        if (!allowed.containsAll(menuIds))
        {
            throw new ApiException(403, "FORBIDDEN", "所选菜单不在可授权范围内");
        }
    }

    private void checkScope(String scope, Long[] departmentIds)
    {
        if (Constants.Dept.DATA_SCOPE_CUSTOM.equals(scope))
        {
            if (departmentIds.length == 0)
            {
                throw new ApiException(400, "BAD_REQUEST", "自定义数据范围须选择部门");
            }
            for (Long departmentId : Arrays.stream(departmentIds).sorted().toList())
            {
                SysDept department = departments.lockDept(departmentId);
                if (department == null || !UserConstants.DEPT_NORMAL.equals(department.getStatus()))
                {
                    throw new ApiException(400, "BAD_REQUEST", "自定义数据范围须使用启用的部门");
                }
                try
                {
                    departments.checkDeptDataScope(departmentId);
                }
                catch (ServiceException error)
                {
                    throw new ApiException(403, "FORBIDDEN", "所选部门不在可授权范围内");
                }
            }
        }
        if (Constants.Dept.DATA_SCOPE_ALL.equals(scope) && !SecurityUtils.isAdmin()
                && SecurityUtils.getLoginUser().getUser().getRoles().stream().noneMatch(role ->
                    UserConstants.ROLE_NORMAL.equals(role.getStatus())
                    && Constants.Dept.DATA_SCOPE_ALL.equals(role.getDataScope())
                    && role.getPermissions() != null
                    && role.getPermissions().stream().anyMatch(Set.of("system:role:add", "system:role:edit")::contains)))
        {
            throw new ApiException(403, "FORBIDDEN", "全部数据范围超出可授权范围");
        }
    }
}
