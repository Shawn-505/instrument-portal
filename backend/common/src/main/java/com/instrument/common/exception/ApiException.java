package com.instrument.common.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import com.instrument.common.core.domain.ApiResponse;

public class ApiException extends RuntimeException
{
    private final int status;
    private final Map<String, Object> data;

    public ApiException(int status, String reason, String message)
    {
        this(status, reason, message, Map.of());
    }

    public ApiException(int status, String reason, String message, Map<String, ?> details)
    {
        super(message);
        this.status = status;
        Map<String, Object> error = new LinkedHashMap<>(details);
        error.put("reason", reason);
        this.data = Map.copyOf(error);
    }

    public int getStatus()
    {
        return status;
    }

    public ApiResponse<Map<String, Object>> response()
    {
        return new ApiResponse<>(status, getMessage(), data);
    }
}
