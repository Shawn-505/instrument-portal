package com.instrument.portal.service;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;
import com.instrument.common.exception.ApiException;

@Component
public class MessageGate
{
    private static final Logger log = LoggerFactory.getLogger(MessageGate.class);
    private static final String PREFIX = "portal_msg:{visitor}:";
    public static final int CAPTCHA_SECONDS = 120;

    private static final RedisScript<Long> CAPTCHA_LIMIT = RedisScript.of("""
        local count = redis.call('INCR', KEYS[1])
        if count == 1 then redis.call('EXPIRE', KEYS[1], 60) end
        if count > tonumber(ARGV[1]) then return math.max(1, redis.call('TTL', KEYS[1])) end
        return 0
        """, Long.class);

    private static final RedisScript<String> RESERVE = RedisScript.of("""
        local answer = redis.call('GET', KEYS[1])
        if not answer then return 'CAPTCHA_INVALID' end
        redis.call('DEL', KEYS[1])
        if string.upper(answer) ~= string.upper(ARGV[1]) then return 'CAPTCHA_INVALID' end
        if redis.call('EXISTS', KEYS[2]) == 1 then return 'DUPLICATE_MESSAGE' end

        local time = redis.call('TIME')
        local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)
        local wait_ms = 0
        for i = 3, 4 do
            redis.call('ZREMRANGEBYSCORE', KEYS[i], '-inf', now - 3600000)
            local entries = redis.call('ZRANGE', KEYS[i], 0, -1, 'WITHSCORES')
            if #entries >= 10 then wait_ms = math.max(wait_ms, tonumber(entries[2]) + 3600000 - now) end
            if #entries > 0 then wait_ms = math.max(wait_ms, tonumber(entries[#entries]) + 60000 - now) end
        end
        if wait_ms > 0 then return 'RATE_LIMITED:' .. math.ceil(wait_ms / 1000) end

        redis.call('SET', KEYS[2], ARGV[2], 'EX', 60)
        for i = 3, 4 do
            redis.call('ZADD', KEYS[i], now, ARGV[2])
            redis.call('EXPIRE', KEYS[i], 3600)
        end
        return 'OK'
        """, String.class);

    private static final RedisScript<Long> RELEASE = RedisScript.of("""
        if redis.call('GET', KEYS[1]) == ARGV[1] then redis.call('DEL', KEYS[1]) end
        redis.call('ZREM', KEYS[2], ARGV[1])
        redis.call('ZREM', KEYS[3], ARGV[1])
        return 1
        """, Long.class);

    private final StringRedisTemplate redis;

    public MessageGate(StringRedisTemplate redis)
    {
        this.redis = redis;
    }

    public void limitCaptcha(String ipKey, int requestsPerMinute)
    {
        Long wait;
        try
        {
            wait = redis.execute(CAPTCHA_LIMIT, List.of(PREFIX + "captcha-rate:" + ipKey), Integer.toString(requestsPerMinute));
        }
        catch (RuntimeException error)
        {
            throw unavailable();
        }
        if (wait == null)
        {
            throw unavailable();
        }
        if (wait > 0)
        {
            throw limited(wait);
        }
    }

    public void challenge(String id, String value)
    {
        try
        {
            redis.opsForValue().set(captchaKey(id), value, Duration.ofSeconds(CAPTCHA_SECONDS));
        }
        catch (RuntimeException error)
        {
            throw unavailable();
        }
    }

    public Reservation reserve(String captcha, String answer, String duplicateKey, String ipKey, String phoneKey)
    {
        String token = UUID.randomUUID().toString();
        List<String> keys = List.of(PREFIX + "dup:" + duplicateKey, PREFIX + "ip:" + ipKey, PREFIX + "phone:" + phoneKey);
        String result;
        try
        {
            result = redis.execute(RESERVE, List.of(captchaKey(captcha), keys.get(0), keys.get(1), keys.get(2)), answer, token);
        }
        catch (RuntimeException error)
        {
            throw unavailable();
        }
        if ("OK".equals(result))
        {
            return new Reservation(keys, token);
        }
        if ("CAPTCHA_INVALID".equals(result))
        {
            throw new ApiException(400, "CAPTCHA_INVALID", "验证码错误或已过期，请刷新");
        }
        if ("DUPLICATE_MESSAGE".equals(result))
        {
            throw new ApiException(409, "DUPLICATE_MESSAGE", "请勿重复提交");
        }
        if (result != null && result.startsWith("RATE_LIMITED:"))
        {
            throw limited(Long.parseLong(result.substring("RATE_LIMITED:".length())));
        }
        throw unavailable();
    }

    public void release(Reservation reservation)
    {
        try
        {
            redis.execute(RELEASE, reservation.keys(), reservation.token());
        }
        catch (RuntimeException error)
        {
            log.warn("无法释放已回滚留言的限流额度");
        }
    }

    private String captchaKey(String id)
    {
        return PREFIX + "captcha:" + id;
    }

    private ApiException limited(long seconds)
    {
        return new ApiException(429, "RATE_LIMITED", "提交过于频繁，请稍后再试", Map.of("retryAfter", seconds));
    }

    private ApiException unavailable()
    {
        return new ApiException(503, "TEMPORARILY_UNAVAILABLE", "留言服务暂时不可用");
    }

    public record Reservation(List<String> keys, String token)
    {
    }
}
