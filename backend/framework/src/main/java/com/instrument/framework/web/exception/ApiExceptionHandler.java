package com.instrument.framework.web.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import com.instrument.common.core.domain.ApiResponse;
import com.instrument.common.exception.ApiException;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.instrument.web.controller.api")
public class ApiExceptionHandler
{
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiResponse<Map<String, Object>>> business(ApiException error)
    {
        var response = error.response();
        var builder = ResponseEntity.status(error.getStatus());
        if (error.getStatus() == 429 && response.data().get("retryAfter") instanceof Number seconds)
        {
            builder.header("Retry-After", seconds.toString());
        }
        return builder.body(response);
    }

    @ExceptionHandler(BindException.class)
    public ResponseEntity<ApiResponse<Map<String, Object>>> fields(BindException error)
    {
        Map<String, String> fields = new LinkedHashMap<>();
        error.getFieldErrors().forEach(field -> fields.putIfAbsent(field.getField(), field.getDefaultMessage()));
        return business(new ApiException(400, "BAD_REQUEST", "请检查请求参数", Map.of("fields", fields)));
    }

    @ExceptionHandler({ HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
        MissingServletRequestParameterException.class, MissingServletRequestPartException.class })
    public ResponseEntity<ApiResponse<Map<String, Object>>> invalidRequest()
    {
        return business(new ApiException(400, "BAD_REQUEST", "请检查请求参数"));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Map<String, Object>>> tooLarge()
    {
        return business(new ApiException(413, "FILE_TOO_LARGE", "文件超过大小限制"));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiResponse<Map<String, Object>>> unsupported()
    {
        return business(new ApiException(415, "UNSUPPORTED_MEDIA", "请求媒体类型不受支持"));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Map<String, Object>>> forbidden()
    {
        return business(new ApiException(403, "FORBIDDEN", "没有权限，请联系管理员授权"));
    }

    @ExceptionHandler(RedisConnectionFailureException.class)
    public ResponseEntity<ApiResponse<Map<String, Object>>> unavailable()
    {
        return business(new ApiException(503, "TEMPORARILY_UNAVAILABLE", "服务暂时不可用，请稍后再试"));
    }

    @ExceptionHandler({ DataAccessException.class, Exception.class })
    public ResponseEntity<ApiResponse<Map<String, Object>>> unexpected(Exception error)
    {
        log.error("接口处理失败，异常类型 {}", error.getClass().getSimpleName());
        return business(new ApiException(500, "INTERNAL_ERROR", "服务处理失败"));
    }
}
