package com.instrument.common.core.domain;

import java.util.Map;

/** JSON envelope shared by the gateway APIs. */
public record ApiResponse<T>(int code, String msg, T data)
{
    public static <T> ApiResponse<T> ok(T data)
    {
        return new ApiResponse<>(200, "操作成功", data);
    }

    public static ApiResponse<Map<String, Object>> ok()
    {
        return ok(Map.of());
    }
}
