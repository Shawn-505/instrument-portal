package com.instrument.web.controller.api;

import java.util.List;
import java.util.Map;
import java.util.Set;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.DisabledException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.instrument.common.annotation.Log;
import com.instrument.common.core.domain.AjaxResult;
import com.instrument.common.core.domain.ApiResponse;
import com.instrument.common.core.domain.entity.SysUser;
import com.instrument.common.core.domain.model.LoginUser;
import com.instrument.common.core.redis.RedisCache;
import com.instrument.common.enums.BusinessType;
import com.instrument.common.enums.UserStatus;
import com.instrument.common.exception.ApiException;
import com.instrument.common.exception.ServiceException;
import com.instrument.common.exception.user.BlackListException;
import com.instrument.common.exception.user.CaptchaException;
import com.instrument.common.exception.user.CaptchaExpireException;
import com.instrument.common.exception.user.UserNotExistsException;
import com.instrument.common.exception.user.UserPasswordNotMatchException;
import com.instrument.common.exception.user.UserPasswordRetryLimitExceedException;
import com.instrument.common.utils.SecurityUtils;
import com.instrument.common.utils.ApiIds;
import com.instrument.framework.security.handle.LogoutSuccessHandlerImpl;
import com.instrument.framework.web.service.AccountPasswordService;
import com.instrument.framework.web.service.SysLoginService;
import com.instrument.framework.web.service.SysPermissionService;
import com.instrument.framework.web.service.SysPasswordService;
import com.instrument.system.domain.vo.RouterVo;
import com.instrument.system.service.ISysMenuService;
import com.instrument.system.service.ISysUserService;
import com.instrument.web.controller.common.CaptchaController;

@RestController
@RequestMapping("/api/admin")
public class AdminSessionController
{
    private final CaptchaController captcha;
    private final SysLoginService login;
    private final LogoutSuccessHandlerImpl logout;
    private final AccountPasswordService passwords;
    private final ISysUserService users;
    private final SysPermissionService permissions;
    private final ISysMenuService menus;
    private final RedisCache redis;

    public AdminSessionController(CaptchaController captcha, SysLoginService login, LogoutSuccessHandlerImpl logout,
            AccountPasswordService passwords, ISysUserService users, SysPermissionService permissions,
            ISysMenuService menus, RedisCache redis)
    {
        this.captcha = captcha;
        this.login = login;
        this.logout = logout;
        this.passwords = passwords;
        this.users = users;
        this.permissions = permissions;
        this.menus = menus;
        this.redis = redis;
    }

    @ModelAttribute
    void disableCaching(HttpServletResponse response)
    {
        response.setHeader("Cache-Control", "no-store");
    }

    @GetMapping("/captchaImage")
    public ApiResponse<Captcha> captchaImage(HttpServletRequest request, HttpServletResponse response) throws java.io.IOException
    {
        String key = "admin_captcha_rate:" + request.getRemoteAddr();
        if (redis.incrementWindow(key, 60) > 30)
        {
            throw new ApiException(429, "RATE_LIMITED", "请求验证码过于频繁",
                Map.of("retryAfter", Math.max(redis.getExpire(key), 1)));
        }
        AjaxResult result = captcha.getCode(response);
        if (!result.isSuccess())
        {
            throw new ApiException(500, "INTERNAL_ERROR", "验证码生成失败");
        }
        return ApiResponse.ok(new Captcha(Boolean.TRUE.equals(result.get("captchaEnabled")),
            (String) result.get("uuid"), (String) result.get("img")));
    }

    @PostMapping("/login")
    public ResponseEntity<? extends ApiResponse<?>> login(@Valid @RequestBody LoginRequest request)
    {
        try
        {
            return ResponseEntity.ok(ApiResponse.ok(login.loginSession(
                request.username(), request.password(), request.code(), request.uuid())));
        }
        catch (CaptchaException | CaptchaExpireException error)
        {
            throw new ApiException(400, "CAPTCHA_INVALID", "验证码错误或过期");
        }
        catch (UserPasswordRetryLimitExceedException error)
        {
            long retryAfter = Math.max(1, redis.getExpire(SysPasswordService.passwordRetryKey(request.username())));
            return ResponseEntity.status(429).header("Retry-After", Long.toString(retryAfter))
                .body(new ApiException(429, "TOO_MANY_LOGIN_ATTEMPTS", "登录尝试过于频繁").response());
        }
        catch (DisabledException error)
        {
            throw new ApiException(401, "ACCOUNT_DISABLED", "账号已停用");
        }
        catch (UserPasswordNotMatchException | UserNotExistsException | BlackListException error)
        {
            throw new ApiException(401, "INVALID_CREDENTIALS", "账号或密码错误");
        }
    }

    @PostMapping("/logout")
    public ApiResponse<Map<String, Object>> logout()
    {
        logout.revoke(SecurityUtils.getLoginUser());
        return ApiResponse.ok();
    }

    @GetMapping("/getInfo")
    public ApiResponse<CurrentUser> getInfo()
    {
        LoginUser session = SecurityUtils.getLoginUser();
        SysUser user = session.getUser();
        UserInfo info = new UserInfo(user.getUserId().toString(), user.getUserName(), user.getNickName(),
            user.getDeptId() == null ? null : user.getDeptId().toString(), user.getAvatar());
        return ApiResponse.ok(new CurrentUser(info, permissions.getRolePermission(user), session.getPermissions(),
            user.isMustChangePassword()));
    }

    @GetMapping("/getRouters")
    public ApiResponse<List<RouterVo>> getRouters()
    {
        return ApiResponse.ok(menus.buildMenus(menus.selectMenuTreeByUserId(SecurityUtils.getUserId())));
    }

    @PutMapping("/system/user/profile/updatePwd")
    @Log(title = "个人信息", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    public ApiResponse<Map<String, Object>> changePassword(@Valid @RequestBody ChangePassword request)
    {
        passwords.change(SecurityUtils.getLoginUser(), request.oldPassword(), request.newPassword());
        return ApiResponse.ok();
    }

    @PutMapping("/system/user/resetPwd")
    @PreAuthorize("@ss.hasPermi('system:user:resetPwd')")
    @Log(title = "用户管理", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    public ApiResponse<Map<String, Object>> resetPassword(@Valid @RequestBody ResetPassword request)
    {
        long userId = ApiIds.parse(request.userId());
        if (SecurityUtils.isAdmin(userId))
        {
            throw new ApiException(403, "FORBIDDEN", "内置管理员账号受保护");
        }
        try
        {
            users.checkUserDataScope(userId);
        }
        catch (ServiceException error)
        {
            throw new ApiException(403, "FORBIDDEN", "没有权限访问该用户");
        }
        SysUser target = users.selectUserById(userId);
        if (target == null || UserStatus.DELETED.getCode().equals(target.getDelFlag()) || passwords.reset(target) != 1)
        {
            throw new ApiException(404, "NOT_FOUND", "用户不存在");
        }
        return ApiResponse.ok(Map.of("affected", 1));
    }

    public record LoginRequest(@NotBlank @Pattern(regexp = "[A-Za-z0-9_]{4,30}") String username,
                               @NotBlank @Size(max = 20) String password,
                               @Size(max = 100) String uuid, @Size(max = 16) String code)
    {
    }

    public record ChangePassword(@NotBlank @Size(max = 20) String oldPassword,
                                 @NotBlank @Size(min = 8, max = 20) String newPassword)
    {
    }

    public record ResetPassword(@NotBlank @Pattern(regexp = "[1-9][0-9]{0,18}") String userId)
    {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Captcha(boolean captchaEnabled, String uuid, String img)
    {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record UserInfo(String userId, String userName, String nickName, String deptId, String avatar)
    {
    }

    public record CurrentUser(UserInfo user, Set<String> roles, Set<String> permissions, boolean mustChangePassword)
    {
    }
}
