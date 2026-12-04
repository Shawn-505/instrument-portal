package com.instrument.web.controller.api;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.instrument.common.core.redis.RedisCache;
import com.instrument.portal.mapper.CatalogRevisionMapper;

@Component
public class CatalogReadCache
{
    private static final Logger log = LoggerFactory.getLogger(CatalogReadCache.class);
    private static final int TTL_SECONDS = 30;

    private final CatalogRevisionMapper revision;
    private final RedisCache redis;
    private final ObjectMapper json;

    public CatalogReadCache(CatalogRevisionMapper revision, RedisCache redis, ObjectMapper json)
    {
        this.revision = revision;
        this.redis = redis;
        this.json = json;
    }

    public <T> T get(String entry, TypeReference<T> type, Supplier<T> loader)
    {
        String key = "portal_catalog:" + revision.current() + ":" + entry;
        try
        {
            String cached = redis.getCacheObject(key);
            if (cached != null)
            {
                return json.readValue(cached, type);
            }
        }
        catch (RuntimeException | JsonProcessingException error)
        {
            log.warn("官网目录缓存读取失败，回源查询 {}", entry);
        }
        T value = loader.get();
        try
        {
            redis.setCacheObject(key, json.writeValueAsString(value), TTL_SECONDS, TimeUnit.SECONDS);
        }
        catch (RuntimeException | JsonProcessingException error)
        {
            log.warn("官网目录缓存写入失败 {}", entry);
        }
        return value;
    }
}
