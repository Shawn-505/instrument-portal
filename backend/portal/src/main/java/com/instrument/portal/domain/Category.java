package com.instrument.portal.domain;

import java.time.LocalDateTime;

public record Category(long id, long parentId, String name, String nodeType, int orderNum, String icon,
        Long coverAssetId, int status, String remark, LocalDateTime createTime, LocalDateTime updateTime)
{
}
