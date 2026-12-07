package com.instrument.portal.domain;

import java.time.LocalDateTime;

public record VisitorMessage(long id, String guestName, String phoneCiphertext, String maskedPhone,
    String company, Long productId, String productName, String sourcePage, String submitIp, String content,
    int status, String handleRemark, Long handleBy, String handleByName, LocalDateTime handleTime, LocalDateTime createTime)
{
    public String sourceType()
    {
        return sourcePage != null && sourcePage.startsWith("/products/") ? "PRODUCT_DETAIL" : "CONTACT";
    }
}
