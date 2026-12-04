package com.instrument.portal.domain;

import java.util.List;

public record ProductFields(long categoryId, String name, String subTitle, long mainAssetId, List<Long> detailAssetIds,
        Integer sortNum, String remark, boolean confirmDuplicateName)
{
}
