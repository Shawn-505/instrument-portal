package com.instrument.common.utils;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;
import com.instrument.common.exception.ApiException;

public final class ApiIds
{
    private static final Pattern ID = Pattern.compile("[1-9][0-9]{0,18}");

    private ApiIds()
    {
    }

    public static long parse(String value)
    {
        if (value == null || !ID.matcher(value).matches())
        {
            throw new ApiException(400, "BAD_REQUEST", "ID 必须为正整数");
        }
        try
        {
            return Long.parseLong(value);
        }
        catch (NumberFormatException error)
        {
            throw new ApiException(400, "BAD_REQUEST", "ID 超出允许范围");
        }
    }

    public static List<Long> parseDistinct(List<String> values)
    {
        if (values == null || values.isEmpty())
        {
            throw new ApiException(400, "BAD_REQUEST", "至少选择一条记录");
        }
        List<Long> ids = values.stream().map(ApiIds::parse).toList();
        if (new LinkedHashSet<>(ids).size() != ids.size())
        {
            throw new ApiException(400, "BAD_REQUEST", "记录 ID 不能重复");
        }
        return ids;
    }
}
