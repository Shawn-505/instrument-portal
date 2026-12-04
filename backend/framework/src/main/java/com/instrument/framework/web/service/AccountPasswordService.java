package com.instrument.framework.web.service;

import org.springframework.stereotype.Service;
import com.instrument.common.core.domain.entity.SysUser;
import com.instrument.common.core.domain.model.LoginUser;
import com.instrument.common.exception.ApiException;
import com.instrument.common.utils.PasswordPolicy;
import com.instrument.common.utils.SecurityUtils;
import com.instrument.system.service.ISysConfigService;
import com.instrument.system.service.ISysUserService;

@Service
public class AccountPasswordService
{
    private final ISysUserService users;
    private final ISysConfigService config;

    public AccountPasswordService(ISysUserService users, ISysConfigService config)
    {
        this.users = users;
        this.config = config;
    }

    public void change(LoginUser session, String oldPassword, String newPassword)
    {
        PasswordPolicy.validate(newPassword);
        SysUser user = session.getUser();
        if (oldPassword == null || !SecurityUtils.matchesPassword(oldPassword, user.getPassword()))
        {
            throw new ApiException(400, "BAD_REQUEST", "旧密码错误");
        }
        if (oldPassword.equals(newPassword))
        {
            throw new ApiException(400, "BAD_REQUEST", "新密码不能与旧密码相同");
        }
        if (users.changePassword(session.getUserId(), SecurityUtils.encryptPassword(newPassword), session.getSessionVersion()) != 1)
        {
            throw new ApiException(409, "CONFLICT", "账号已变更，请重新登录");
        }
    }

    public int reset(SysUser target)
    {
        String initialPassword = config.selectConfigByKey("sys.user.initPassword");
        if (initialPassword == null || initialPassword.length() < 5 || initialPassword.length() > 20)
        {
            throw new ApiException(409, "CONFLICT", "系统初始密码配置无效");
        }
        target.setPassword(SecurityUtils.encryptPassword(initialPassword));
        return users.resetPwd(target);
    }

}
