package com.instrument.portal.mapper;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

public interface CatalogRevisionMapper
{
    @Select("select revision from portal_catalog_revision where id = 1 for update")
    long lock();

    @Select("select revision from portal_catalog_revision where id = 1")
    long current();

    @Update("""
        update portal_catalog_revision set revision = revision + 1, update_by = #{operator},
            update_time = utc_timestamp(6) where id = 1
        """)
    void increment(@Param("operator") String operator);
}
