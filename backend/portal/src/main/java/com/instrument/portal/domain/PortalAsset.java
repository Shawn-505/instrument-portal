package com.instrument.portal.domain;

public record PortalAsset(long id, String objectKey, Purpose purpose, String mimeType, long sizeBytes, long uploaderId)
{
    public enum Purpose
    {
        CATEGORY_COVER, PRODUCT_MAIN, PRODUCT_DETAIL
    }

    public static String adminUrl(long id)
    {
        return "/api/admin/assets/images/" + id;
    }

    public static String publicUrl(long id)
    {
        return "/api/public/assets/images/" + id;
    }
}
