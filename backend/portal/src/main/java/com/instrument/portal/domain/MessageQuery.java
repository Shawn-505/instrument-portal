package com.instrument.portal.domain;

import java.time.LocalDateTime;
import com.instrument.common.core.domain.BaseEntity;

public class MessageQuery extends BaseEntity
{
    private final String guestName;
    private final String phoneLookup;
    private final String productName;
    private final Integer status;
    private final LocalDateTime start;
    private final LocalDateTime end;

    public MessageQuery(String guestName, String phoneLookup, String productName, Integer status,
            LocalDateTime start, LocalDateTime end)
    {
        this.guestName = guestName;
        this.phoneLookup = phoneLookup;
        this.productName = productName;
        this.status = status;
        this.start = start;
        this.end = end;
    }

    public static MessageQuery scope()
    {
        return new MessageQuery(null, null, null, null, null, null);
    }

    public String getGuestName() { return guestName; }
    public String getPhoneLookup() { return phoneLookup; }
    public String getProductName() { return productName; }
    public Integer getStatus() { return status; }
    public LocalDateTime getStart() { return start; }
    public LocalDateTime getEnd() { return end; }
}
