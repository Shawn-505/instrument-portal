package com.instrument.framework.web.service;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import com.instrument.common.constant.CacheConstants;
import com.instrument.common.core.domain.entity.SysUser;
import com.instrument.common.core.domain.model.LoginUser;
import com.instrument.common.core.redis.RedisCache;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TokenServiceTest
{
    private static final int SESSION_MINUTES = 30;

    @Mock
    private RedisCache redis;

    @Spy
    @InjectMocks
    private TokenService tokens;

    private final MockHttpServletRequest request = new MockHttpServletRequest();
    private final LoginUser user = loginUser();

    @BeforeEach
    void configure()
    {
        ReflectionTestUtils.setField(tokens, "header", "Authorization");
        ReflectionTestUtils.setField(tokens, "secret", "test-session-signing-key");
        ReflectionTestUtils.setField(tokens, "expireTime", SESSION_MINUTES);
    }

    @Test
    @DisplayName("BASE-05 已签发的 Bearer 令牌从 Redis 恢复会话")
    void signedTokenLoadsCachedSession()
    {
        issueToken();
        when(redis.getCacheObject(cacheKey())).thenReturn(user);

        assertSame(user, tokens.getLoginUser(request));
        assertEquals(Duration.ofMinutes(SESSION_MINUTES).toMillis(), user.getExpireTime() - user.getLoginTime());
        verify(redis).setCacheObject(cacheKey(), user, SESSION_MINUTES, TimeUnit.MINUTES);
    }

    @Test
    @DisplayName("BASE-06 缓存缺失的令牌不会恢复身份，撤销按会话键删除")
    void missingSessionCannotAuthenticate()
    {
        issueToken();

        assertNull(tokens.getLoginUser(request));
        tokens.delLoginUser(user.getToken());
        verify(redis).deleteObject(cacheKey());
    }

    @Test
    @DisplayName("BASE-07 签名不匹配时不读取会话缓存")
    void invalidSignatureDoesNotLookUpSession()
    {
        issueToken();
        ReflectionTestUtils.setField(tokens, "secret", "another-test-signing-key");

        assertNull(tokens.getLoginUser(request));
        verify(redis, never()).getCacheObject(any());
    }

    @Test
    @DisplayName("BASE-08 会话剩余时间较少时续期")
    void sessionNearExpiryIsRefreshed()
    {
        user.setToken("session-id");
        long previousExpiry = System.currentTimeMillis() + Duration.ofMinutes(5).toMillis();
        user.setExpireTime(previousExpiry);

        tokens.verifyToken(user);

        assertTrue(user.getExpireTime() > previousExpiry);
        verify(redis).updateCacheObject(cacheKey(), user, SESSION_MINUTES, TimeUnit.MINUTES);
        verify(redis, never()).setCacheObject(cacheKey(), user, SESSION_MINUTES, TimeUnit.MINUTES);
    }

    @Test
    @DisplayName("BASE-08 剩余时间充足时不写入 Redis")
    void freshSessionIsNotRefreshed()
    {
        user.setExpireTime(Long.MAX_VALUE);

        tokens.verifyToken(user);

        verifyNoInteractions(redis);
    }

    @Test
    void startupRequiresConfiguredSigningSecret()
    {
        ReflectionTestUtils.setField(tokens, "secret", " ");

        assertThrows(IllegalStateException.class, tokens::requireSigningSecret);
    }

    private void issueToken()
    {
        doNothing().when(tokens).setUserAgent(user);
        request.addHeader("Authorization", "Bearer " + tokens.createToken(user));
    }

    private String cacheKey()
    {
        return CacheConstants.LOGIN_TOKEN_KEY + user.getToken();
    }

    private static LoginUser loginUser()
    {
        SysUser user = new SysUser(20L);
        user.setUserName("test_operator");
        return new LoginUser(user, Set.of("system:user:list"));
    }
}
