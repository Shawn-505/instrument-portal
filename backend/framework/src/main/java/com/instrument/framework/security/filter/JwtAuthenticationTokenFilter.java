package com.instrument.framework.security.filter;

import java.io.IOException;
import java.util.Set;
import java.util.Objects;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import com.alibaba.fastjson2.JSON;
import com.instrument.common.core.domain.AjaxResult;
import com.instrument.common.core.domain.entity.SysUser;
import com.instrument.common.core.domain.model.LoginUser;
import com.instrument.common.enums.UserStatus;
import com.instrument.common.exception.ApiException;
import com.instrument.common.utils.SecurityUtils;
import com.instrument.common.utils.ServletUtils;
import com.instrument.framework.security.ApiSecurityResponse;
import com.instrument.framework.web.service.SysPermissionService;
import com.instrument.framework.web.service.TokenService;
import com.instrument.system.service.ISysUserService;

/**
 * token过滤器 验证token有效性
 * 
 * @author instrument
 */
@Component
public class JwtAuthenticationTokenFilter extends OncePerRequestFilter
{
    private static final Set<String> PASSWORD_CHANGE_PATHS = Set.of(
        "GET /getInfo", "GET /api/admin/getInfo",
        "PUT /system/user/profile/updatePwd", "PUT /api/admin/system/user/profile/updatePwd",
        "POST /logout", "POST /api/admin/logout");

    private static final Set<String> LOGIN_PATHS = Set.of(
        "GET /captchaImage", "GET /api/admin/captchaImage",
        "POST /login", "POST /api/admin/login");

    @Autowired
    private TokenService tokenService;

    @Autowired
    private ISysUserService users;

    @Autowired
    private SysPermissionService permissions;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException
    {
        String path = ApiSecurityResponse.path(request);
        String route = request.getMethod() + " " + path;
        if (!path.startsWith("/api/public/") && !LOGIN_PATHS.contains(route) && SecurityUtils.getAuthentication() == null)
        {
            LoginUser loginUser = tokenService.getLoginUser(request);
            if (loginUser != null && loadAccount(loginUser))
            {
                if (loginUser.getUser().isMustChangePassword() && !PASSWORD_CHANGE_PATHS.contains(route))
                {
                    String message = "请先修改初始密码";
                    if (ApiSecurityResponse.isApi(request))
                    {
                        ApiSecurityResponse.write(response, new ApiException(403, "PASSWORD_CHANGE_REQUIRED", message));
                    }
                    else
                    {
                        ServletUtils.renderString(response, JSON.toJSONString(AjaxResult.error(403, message)));
                    }
                    return;
                }
                Set<String> currentPermissions = permissions.getMenuPermission(loginUser.getUser());
                if (Objects.equals(currentPermissions, loginUser.getPermissions()))
                {
                    tokenService.verifyToken(loginUser);
                }
                else
                {
                    loginUser.setPermissions(currentPermissions);
                    tokenService.refreshToken(loginUser);
                }
                UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                    loginUser, null, loginUser.getAuthorities());
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            }
        }
        chain.doFilter(request, response);
    }

    private boolean loadAccount(LoginUser session)
    {
        SysUser current = users.selectUserById(session.getUserId());
        if (current == null || !UserStatus.OK.getCode().equals(current.getStatus())
                || UserStatus.DELETED.getCode().equals(current.getDelFlag())
                || current.getSessionVersion() != session.getSessionVersion())
        {
            tokenService.delLoginUser(session.getToken());
            return false;
        }
        session.setUser(current);
        session.setDeptId(current.getDeptId());
        return true;
    }
}
