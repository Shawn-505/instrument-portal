package com.instrument.framework.security.handle;

import java.io.IOException;
import java.io.Serializable;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import com.alibaba.fastjson2.JSON;
import com.instrument.common.constant.HttpStatus;
import com.instrument.common.core.domain.AjaxResult;
import com.instrument.common.exception.ApiException;
import com.instrument.common.utils.ServletUtils;
import com.instrument.common.utils.StringUtils;
import com.instrument.framework.security.ApiSecurityResponse;

/**
 * 认证失败处理类 返回未授权
 * 
 * @author instrument
 */
@Component
public class AuthenticationEntryPointImpl implements AuthenticationEntryPoint, Serializable
{
    private static final long serialVersionUID = -8970718410437077606L;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException e)
            throws IOException
    {
        if (ApiSecurityResponse.isApi(request))
        {
            ApiSecurityResponse.write(response, new ApiException(401, "UNAUTHENTICATED", "请登录后重试"));
            return;
        }
        int code = HttpStatus.UNAUTHORIZED;
        String msg = StringUtils.format("请求访问：{}，认证失败，无法访问系统资源", request.getRequestURI());
        ServletUtils.renderString(response, JSON.toJSONString(AjaxResult.error(code, msg)));
    }
}
