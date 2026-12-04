package com.instrument.framework.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import com.alibaba.fastjson2.JSON;
import com.instrument.common.exception.ApiException;

public final class ApiSecurityResponse
{
    private ApiSecurityResponse()
    {
    }

    public static String path(HttpServletRequest request)
    {
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    public static boolean isApi(HttpServletRequest request)
    {
        String path = path(request);
        return path.startsWith("/api/admin/") || path.startsWith("/api/public/");
    }

    public static void write(HttpServletResponse response, ApiException error) throws IOException
    {
        response.setStatus(error.getStatus());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader("Cache-Control", "no-store");
        response.getWriter().write(JSON.toJSONString(error.response()));
    }
}
