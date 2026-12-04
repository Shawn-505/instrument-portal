package com.instrument.portal.mapper;

final class CatalogSql
{
    static final String VISIBLE_CATEGORIES = """
        with recursive visible_category(id, root_id) as (
            select id, id from portal_category where parent_id = 0 and status = 0 and del_flag = '0'
            union all
            select c.id, v.root_id from portal_category c join visible_category v on v.id = c.parent_id
            where c.status = 0 and c.del_flag = '0'
        )
        """;

    private CatalogSql()
    {
    }
}
