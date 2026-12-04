package com.instrument.common.core.domain;

import java.util.List;

public record ApiPage<T>(int code, String msg, List<T> data, long total)
{
    public static <T> ApiPage<T> ok(List<T> data, long total)
    {
        return new ApiPage<>(200, "操作成功", data, total);
    }
}
