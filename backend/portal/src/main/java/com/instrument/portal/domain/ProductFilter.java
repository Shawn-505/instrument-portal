package com.instrument.portal.domain;

import java.time.LocalDateTime;
import java.util.List;

public record ProductFilter(List<Long> categoryIds, String name, Integer status,
        LocalDateTime start, LocalDateTime end, int pageSize, long offset)
{
}
