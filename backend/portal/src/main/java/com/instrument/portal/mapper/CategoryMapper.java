package com.instrument.portal.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.instrument.portal.domain.Category;
import com.instrument.portal.domain.CategoryFields;

public interface CategoryMapper
{
    @Select("""
        select c.id, c.parent_id, c.category_name as name, c.node_type, c.order_num, c.icon,
            a.id as cover_asset_id, c.status, c.remark, c.create_time, c.update_time
        from portal_category c left join portal_asset a on a.object_key = c.cover_image
        where c.del_flag = '0'
        order by c.order_num, c.create_time, c.id
        """)
    List<Category> list();

    @Insert("""
        insert into portal_category (parent_id, category_name, node_type, order_num, icon, cover_image, remark,
            create_by, create_time, update_time)
        values (#{parentId}, #{fields.name}, #{fields.nodeType}, #{orderNum}, #{fields.icon},
            (select object_key from portal_asset where id = #{fields.coverAssetId}),
            #{fields.remark}, #{operator}, utc_timestamp(6), utc_timestamp(6))
        """)
    void insert(@Param("parentId") long parentId, @Param("fields") CategoryFields fields,
        @Param("orderNum") int orderNum, @Param("operator") String operator);

    @Select("select last_insert_id()")
    long lastId();

    @Update("""
        update portal_category set category_name = #{fields.name}, node_type = #{fields.nodeType}, order_num = #{orderNum},
            icon = #{fields.icon}, cover_image = (select object_key from portal_asset where id = #{fields.coverAssetId}),
            remark = #{fields.remark},
            update_by = #{operator}, update_time = utc_timestamp(6) where id = #{id} and del_flag = '0'
        """)
    int update(@Param("id") long id, @Param("fields") CategoryFields fields,
        @Param("orderNum") int orderNum, @Param("operator") String operator);

    @Update("""
        update portal_category set status = #{status}, update_by = #{operator}, update_time = utc_timestamp(6)
        where id = #{id} and del_flag = '0'
        """)
    int status(@Param("id") long id, @Param("status") int status, @Param("operator") String operator);

    @Update("""
        update portal_category set parent_id = #{parentId}, order_num = #{orderNum}, update_by = #{operator},
            update_time = utc_timestamp(6) where id = #{id} and del_flag = '0'
        """)
    void position(@Param("id") long id, @Param("parentId") long parentId, @Param("orderNum") int orderNum,
        @Param("operator") String operator);

    @Update("""
        update portal_category set del_flag = '2', update_by = #{operator}, update_time = utc_timestamp(6)
        where id = #{id} and del_flag = '0'
        """)
    int delete(@Param("id") long id, @Param("operator") String operator);

    @Select("select count(*) from portal_product where category_id = #{id} and del_flag = '0'")
    int countProducts(@Param("id") long id);

    @Select("""
        select exists(select 1 from portal_asset where id = #{id} and purpose = 'CATEGORY_COVER'
            and state = 'READY' and del_flag = '0')
        """)
    boolean validCover(@Param("id") long id);
}
