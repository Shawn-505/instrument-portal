package com.instrument.portal.domain;

import java.time.LocalDateTime;

public record VisitorMessage(long id, String guestName, String phoneCiphertext, String maskedPhone,
    String company, Long productId, String productName, String sourcePage, String submitIp, String content,
    String privacyVersion, long deptId, int status, String handleRemark, Long handleBy, String handleByName,
    LocalDateTime handleTime, long version, LocalDateTime createTime)
{
    public String sourceType()
    {
        return sourcePage.startsWith("/products/") ? "PRODUCT_DETAIL" : "CONTACT";
    }
}
