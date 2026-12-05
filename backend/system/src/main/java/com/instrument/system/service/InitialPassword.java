package com.instrument.system.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import com.instrument.common.exception.ApiException;

@Component
public class InitialPassword
{
    private static final String DEFAULT_PASSWORD = "123456";

    private final String value;

    public InitialPassword(@Value("${user.password.initial-password:}") String value)
    {
        this.value = value == null || value.isBlank() ? DEFAULT_PASSWORD : value;
    }

    public String value()
    {
        if (value.length() < 5 || value.length() > 20)
        {
            throw new ApiException(409, "CONFLICT", "系统初始密码配置无效");
        }
        return value;
    }
}
