package com.instrument.framework.web.service;

import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.util.ReflectionTestUtils;
import com.instrument.common.constant.CacheConstants;
import com.instrument.common.core.domain.entity.SysUser;
import com.instrument.common.core.redis.RedisCache;
import com.instrument.common.exception.user.UserPasswordNotMatchException;
import com.instrument.common.exception.user.UserPasswordRetryLimitExceedException;
import com.instrument.common.utils.SecurityUtils;
import com.instrument.framework.security.context.AuthenticationContextHolder;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SysPasswordServiceTest
{
    private static final String USERNAME = "test_operator";
    private static final String PASSWORD = "TestPass123!";
    private static final String CACHE_KEY = CacheConstants.PWD_ERR_CNT_KEY + USERNAME;
    private static final int RETRY_LIMIT = 3;
    private static final int LOCK_MINUTES = 10;

    @Mock
    private RedisCache redis;

    @InjectMocks
    private SysPasswordService passwords;

    private final SysUser user = new SysUser();

    @BeforeEach
    void configure()
    {
        user.setPassword(SecurityUtils.encryptPassword(PASSWORD));
        ReflectionTestUtils.setField(passwords, "maxRetryCount", RETRY_LIMIT);
        ReflectionTestUtils.setField(passwords, "lockTime", LOCK_MINUTES);
    }

    @AfterEach
    void clearContext()
    {
        AuthenticationContextHolder.clearContext();
    }

    @Test
    @DisplayName("BASE-09 首次密码错误写入带有效期的计数")
    void wrongPasswordStartsRetryCount()
    {
        credentials("wrong-password");

        assertThrows(UserPasswordNotMatchException.class, () -> passwords.validate(user));

        verify(redis).setCacheObject(CACHE_KEY, 1, LOCK_MINUTES, TimeUnit.MINUTES);
    }

    @Test
    @DisplayName("BASE-09 已有错误计数时继续累加")
    void wrongPasswordIncrementsRetryCount()
    {
        credentials("wrong-password");
        when(redis.getCacheObject(CACHE_KEY)).thenReturn(2);

        assertThrows(UserPasswordNotMatchException.class, () -> passwords.validate(user));

        verify(redis).setCacheObject(CACHE_KEY, RETRY_LIMIT, LOCK_MINUTES, TimeUnit.MINUTES);
    }

    @Test
    @DisplayName("BASE-10 达到锁定阈值后正确密码也被拒绝")
    void lockedAccountRejectsCorrectPassword()
    {
        credentials(PASSWORD);
        when(redis.getCacheObject(CACHE_KEY)).thenReturn(RETRY_LIMIT);

        assertThrows(UserPasswordRetryLimitExceedException.class, () -> passwords.validate(user));

        verify(redis).getCacheObject(CACHE_KEY);
        verifyNoMoreInteractions(redis);
    }

    @Test
    @DisplayName("BASE-11 阈值内密码校验成功后清空错误计数")
    void correctPasswordClearsRetryCount()
    {
        credentials(PASSWORD);
        when(redis.getCacheObject(CACHE_KEY)).thenReturn(1);
        when(redis.hasKey(CACHE_KEY)).thenReturn(true);

        passwords.validate(user);

        verify(redis).deleteObject(CACHE_KEY);
    }

    private void credentials(String password)
    {
        AuthenticationContextHolder.setContext(new UsernamePasswordAuthenticationToken(USERNAME, password));
    }
}
