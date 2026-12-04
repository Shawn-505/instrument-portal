package com.instrument.portal.domain;

public record MessageSubmission(String guestName, String phoneCiphertext, String phoneLookup, String maskedPhone,
    String company, Long productId, String productName, String sourceType, String submitIp, String content,
    String privacyVersion, long deptId)
{
}
