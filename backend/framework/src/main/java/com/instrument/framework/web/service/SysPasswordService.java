package com.instrument.framework.web.service;

import java.util.concurrent.TimeUnit;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import com.instrument.common.constant.CacheConstants;
import com.instrument.common.core.domain.entity.SysUser;
import com.instrument.common.core.redis.RedisCache;
import com.instrument.common.exception.user.UserPasswordNotMatchException;
import com.instrument.common.exception.user.UserPasswordRetryLimitExceedException;
import com.instrument.common.utils.SecurityUtils;
import com.instrument.framework.security.context.AuthenticationContextHolder;

/**
 * 登录密码方法
 * 
 * @author instrument
 */
@Component
public class SysPasswordService
{
    @Autowired
    private RedisCache redisCache;

    @Value(value = "${user.password.maxRetryCount}")
    private int maxRetryCount;

    @Value(value = "${user.password.lockTime}")
    private int lockTime;

    /**
     * 登录账户密码错误次数缓存键名
     * 
     * @param username 用户名
     * @return 缓存键key
     */
    public static String passwordRetryKey(String username)
    {
        return CacheConstants.PWD_ERR_CNT_KEY + username.toLowerCase(Locale.ROOT);
    }

    public void validate(SysUser user)
    {
        Authentication usernamePasswordAuthenticationToken = AuthenticationContextHolder.getContext();
        String username = usernamePasswordAuthenticationToken.getName();
        String password = usernamePasswordAuthenticationToken.getCredentials().toString();

        Integer retryCount = redisCache.getCacheObject(passwordRetryKey(username));

        if (retryCount == null)
        {
            retryCount = 0;
        }

        if (retryCount >= Integer.valueOf(maxRetryCount).intValue())
        {
            throw new UserPasswordRetryLimitExceedException(maxRetryCount, lockTime);
        }

        if (!matches(user, password))
        {
            retryCount = retryCount + 1;
            redisCache.setCacheObject(passwordRetryKey(username), retryCount, lockTime, TimeUnit.MINUTES);
            throw new UserPasswordNotMatchException();
        }
        else
        {
            clearLoginRecordCache(username);
        }
    }

    public boolean matches(SysUser user, String rawPassword)
    {
        return SecurityUtils.matchesPassword(rawPassword, user.getPassword());
    }

    public void clearLoginRecordCache(String loginName)
    {
        if (redisCache.hasKey(passwordRetryKey(loginName)))
        {
            redisCache.deleteObject(passwordRetryKey(loginName));
        }
    }
}
