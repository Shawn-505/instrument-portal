package com.instrument.portal.domain;

import java.time.LocalDateTime;

public record Product(long id, long categoryId, String name, String subTitle, long mainAssetId, int sortNum, int status,
        LocalDateTime publishedAt, LocalDateTime unpublishedAt, String remark, long version,
        LocalDateTime createTime, LocalDateTime updateTime)
{
}
