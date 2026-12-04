package com.instrument.portal.service;

import java.util.Arrays;
import java.util.Base64;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.instrument.common.exception.ApiException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MessagePrivacyTest
{
    @Test
    @DisplayName("VIS-01 电话密文随机化且可解密，查询指纹按用途隔离")
    void contactCiphertextHasRandomNonceAndIndependentLookup()
    {
        var privacy = new MessagePrivacy(key((byte) 3), key((byte) 4));
        String number = "02155550123";
        String first = privacy.encrypt(number);
        String second = privacy.encrypt(number);

        assertThat(first).startsWith("v1.").isNotEqualTo(second).doesNotContain(number);
        assertThat(privacy.decrypt(first)).isEqualTo(number);
        assertThat(privacy.decrypt(second)).isEqualTo(number);
        assertThat(privacy.digest("message-phone", number)).hasSize(64)
            .isEqualTo(privacy.digest("message-phone", number)).isNotEqualTo(privacy.digest("message-ip", number));
    }

    @Test
    @DisplayName("VIS-01 加密和检索共用同一密钥时拒绝处理")
    void sameKeyForBothPurposesDoesNotEnableMessageStorage()
    {
        String shared = key((byte) 3);
        var privacy = new MessagePrivacy(shared, shared);

        assertThat(assertThrows(ApiException.class, privacy::ensureConfigured).getStatus()).isEqualTo(503);
    }

    private String key(byte value)
    {
        byte[] bytes = new byte[32];
        Arrays.fill(bytes, value);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
