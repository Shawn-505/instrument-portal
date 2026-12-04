package com.instrument.common.utils;

import com.instrument.common.exception.ApiException;

public final class PasswordPolicy
{
    private PasswordPolicy()
    {
    }

    public static void validate(String password)
    {
        if (password == null || password.length() < 8 || password.length() > 20
                || password.codePoints().anyMatch(Character::isWhitespace))
        {
            throw new ApiException(400, "BAD_REQUEST", "密码须为 8–20 位且不含空白字符");
        }
        int types = 0;
        types += password.codePoints().anyMatch(Character::isLowerCase) ? 1 : 0;
        types += password.codePoints().anyMatch(Character::isUpperCase) ? 1 : 0;
        types += password.codePoints().anyMatch(Character::isDigit) ? 1 : 0;
        types += password.codePoints().anyMatch(ch -> !Character.isLetterOrDigit(ch)) ? 1 : 0;
        if (types < 3)
        {
            throw new ApiException(400, "BAD_REQUEST", "密码须包含大小写字母、数字和特殊符号中的至少三类");
        }
    }
}
