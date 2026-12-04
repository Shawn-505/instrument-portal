package com.instrument.system.service.impl;

import java.util.List;
import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.instrument.common.constant.UserConstants;
import com.instrument.common.core.domain.entity.SysDept;
import com.instrument.common.core.domain.entity.SysRole;
import com.instrument.common.core.domain.entity.SysUser;
import com.instrument.common.enums.UserStatus;
import com.instrument.common.exception.ApiException;
import com.instrument.common.exception.ServiceException;
import com.instrument.common.utils.PasswordPolicy;
import com.instrument.common.utils.SecurityUtils;
import com.instrument.system.service.ISysConfigService;
import com.instrument.system.domain.vo.UserRoleRow;
import com.instrument.system.mapper.SysUserMapper;
import com.instrument.system.mapper.SysRoleMapper;
import com.instrument.system.service.ISysDeptService;
import com.instrument.system.service.ISysRoleService;
import com.instrument.system.service.ISysUserService;

@Service
public class AdminUserService
{
    private static final Pattern USER_NAME = Pattern.compile("[A-Za-z0-9_]{4,30}");

    private final ISysUserService users;
    private final ISysDeptService departments;
    private final ISysRoleService roles;
    private final ISysConfigService config;
    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;

    public AdminUserService(ISysUserService users, ISysDeptService departments, ISysRoleService roles,
            ISysConfigService config, SysUserMapper userMapper, SysRoleMapper roleMapper)
    {
        this.users = users;
        this.departments = departments;
        this.roles = roles;
        this.config = config;
        this.userMapper = userMapper;
        this.roleMapper = roleMapper;
    }

    public void loadRoles(List<SysUser> rows)
    {
        if (rows.isEmpty())
        {
            return;
        }
        var roleRows = userMapper.selectUserRoles(rows.stream().map(SysUser::getUserId).toList()).stream()
            .collect(Collectors.groupingBy(UserRoleRow::userId));
        for (SysUser user : rows)
        {
            user.setRoles(roleRows.getOrDefault(user.getUserId(), List.of()).stream().map(row -> {
                SysRole role = new SysRole(row.roleId());
                role.setRoleName(row.roleName());
                return role;
            }).toList());
        }
    }

    public SysUser find(long id)
    {
        SysUser user = users.selectUserById(id);
        if (user == null || UserStatus.DELETED.getCode().equals(user.getDelFlag()))
        {
            throw new ApiException(404, "NOT_FOUND", "用户不存在");
        }
        try
        {
            users.checkUserDataScope(id);
        }
        catch (ServiceException error)
        {
            throw new ApiException(403, "FORBIDDEN", "没有权限访问该用户");
        }
        return user;
    }

    @Transactional
    public long create(SysUser input)
    {
        PasswordPolicy.validate(input.getPassword());
        return insert(input);
    }

    @Transactional
    public long importNew(SysUser input)
    {
        String initialPassword = config.selectConfigByKey("sys.user.initPassword");
        if (initialPassword == null || initialPassword.length() < 5 || initialPassword.length() > 20)
        {
            throw new ApiException(409, "CONFLICT", "系统初始密码配置无效");
        }
        input.setPassword(initialPassword);
        input.setMustChangePassword(true);
        return insert(input);
    }

    private long insert(SysUser input)
    {
        if (input.getUserName() == null || !USER_NAME.matcher(input.getUserName()).matches())
        {
            throw new ApiException(400, "BAD_REQUEST", "账号须为 4–30 位字母、数字或下划线");
        }
        checkProfile(input);
        if (!users.checkUserNameUnique(input))
        {
            throw new ApiException(409, "CONFLICT", "账号已存在");
        }
        input.setCreateBy(SecurityUtils.getUsername());
        input.setPassword(SecurityUtils.encryptPassword(input.getPassword()));
        try
        {
            requireUpdated(users.insertUser(input));
        }
        catch (DuplicateKeyException error)
        {
            throw new ApiException(409, "CONFLICT", "账号已存在");
        }
        return input.getUserId();
    }

    @Transactional
    public int update(SysUser input)
    {
        SysUser current = findMutable(input.getUserId());
        checkCanDisable(input.getUserId(), input.getStatus());
        checkProfile(input);
        input.setUserName(current.getUserName());
        input.setUpdateBy(SecurityUtils.getUsername());
        return requireUpdated(users.updateUser(input));
    }

    @Transactional
    public int changeStatus(long id, String status)
    {
        checkCanDisable(id, status);
        SysUser current = findMutable(id);
        current.setStatus(status);
        return requireUpdated(users.updateUserStatus(current));
    }

    @Transactional
    public int disable(List<Long> ids)
    {
        List<SysUser> targets = ids.stream().sorted().map(id -> {
            checkCanDisable(id, UserStatus.DISABLE.getCode());
            return findMutable(id);
        }).toList();
        for (SysUser target : targets)
        {
            target.setStatus(UserStatus.DISABLE.getCode());
            requireUpdated(users.updateUserStatus(target));
        }
        return targets.size();
    }

    @Transactional
    public int delete(List<Long> ids)
    {
        for (Long id : ids.stream().sorted().toList())
        {
            if (id.equals(SecurityUtils.getUserId()))
            {
                throw new ApiException(409, "CONFLICT", "不能删除当前账号");
            }
            findMutable(id);
        }
        int affected = users.deleteUserByIds(ids.toArray(Long[]::new));
        if (affected != ids.size())
        {
            throw new ApiException(409, "CONFLICT", "用户已变更，请刷新后重试");
        }
        return affected;
    }

    @Transactional
    public int assignRoles(long id, Long[] roleIds)
    {
        findMutable(id);
        checkRoles(roleIds);
        users.insertUserAuth(id, roleIds);
        return 1;
    }

    private SysUser findMutable(long id)
    {
        if (SecurityUtils.isAdmin(id))
        {
            throw new ApiException(403, "FORBIDDEN", "内置管理员账号受保护");
        }
        if (userMapper.lockActiveUser(id) == null)
        {
            throw new ApiException(404, "NOT_FOUND", "用户不存在");
        }
        return find(id);
    }

    private void checkCanDisable(long id, String status)
    {
        if (Long.valueOf(id).equals(SecurityUtils.getUserId()) && UserStatus.DISABLE.getCode().equals(status))
        {
            throw new ApiException(409, "CONFLICT", "不能停用当前账号");
        }
    }

    private void checkProfile(SysUser user)
    {
        if (user.getNickName() == null || user.getNickName().isBlank() || user.getNickName().length() < 2
                || user.getNickName().length() > 30)
        {
            throw new ApiException(400, "BAD_REQUEST", "用户姓名须为 2–30 字");
        }
        SysDept department = departments.selectDeptById(user.getDeptId());
        if (department == null || !UserConstants.DEPT_NORMAL.equals(department.getStatus())
                || UserStatus.DELETED.getCode().equals(department.getDelFlag()))
        {
            throw new ApiException(400, "BAD_REQUEST", "请选择有效的部门");
        }
        try
        {
            departments.checkDeptDataScope(user.getDeptId());
        }
        catch (ServiceException error)
        {
            throw new ApiException(403, "FORBIDDEN", "没有权限访问该部门");
        }
        checkRoles(user.getRoleIds());
        if (user.getPhonenumber() != null && !user.getPhonenumber().isEmpty() && !users.checkPhoneUnique(user))
        {
            throw new ApiException(409, "CONFLICT", "手机号已存在");
        }
        if (user.getEmail() != null && !user.getEmail().isEmpty() && !users.checkEmailUnique(user))
        {
            throw new ApiException(409, "CONFLICT", "邮箱已存在");
        }
    }

    private void checkRoles(Long[] roleIds)
    {
        if (roleIds == null || roleIds.length == 0)
        {
            throw new ApiException(400, "BAD_REQUEST", "请至少选择一个启用角色");
        }
        for (Long id : Arrays.stream(roleIds).sorted().toList())
        {
            SysRole role = roleMapper.lockRole(id);
            if (role == null || role.isAdmin() || !UserConstants.ROLE_NORMAL.equals(role.getStatus()))
            {
                throw new ApiException(400, "BAD_REQUEST", "请选择启用且可分配的角色");
            }
        }
        try
        {
            roles.checkRoleDataScope(roleIds);
        }
        catch (ServiceException error)
        {
            throw new ApiException(403, "FORBIDDEN", "没有权限分配该角色");
        }
    }

    private int requireUpdated(int affected)
    {
        if (affected != 1)
        {
            throw new ApiException(409, "CONFLICT", "用户已变更，请刷新后重试");
        }
        return affected;
    }
}
