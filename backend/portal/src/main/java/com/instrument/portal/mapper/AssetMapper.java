package com.instrument.portal.mapper;

import java.util.List;
import java.util.Set;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.instrument.portal.domain.PortalAsset;

public interface AssetMapper
{
    @Insert("""
        insert into portal_asset (object_key, purpose, mime_type, size_bytes, uploader_id,
            create_by, create_time, update_time)
        values (#{asset.objectKey}, #{asset.purpose}, #{asset.mimeType}, #{asset.sizeBytes}, #{asset.uploaderId},
            #{operator}, utc_timestamp(6), utc_timestamp(6))
        """)
    void insert(@Param("asset") PortalAsset asset, @Param("operator") String operator);

    @Select("select last_insert_id()")
    long lastId();

    @Select("""
        select id, object_key, purpose, mime_type, size_bytes, uploader_id from portal_asset
        where id = #{id} and state = 'READY' and del_flag = '0'
        """)
    PortalAsset find(@Param("id") long id);

    @Update("""
        <script>
        update portal_asset a set a.state = 'DELETE_PENDING', a.update_by = #{operator},
            a.update_time = utc_timestamp(6)
        where a.state = 'READY' and a.del_flag = '0'
        and a.purpose in ('PRODUCT_MAIN', 'PRODUCT_DETAIL') and a.id in
        <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
        and not exists (select 1 from portal_product p where p.product_image = a.object_key and p.del_flag = '0')
        and not exists (
            select 1 from portal_product_image i join portal_product p on p.id = i.product_id
            where i.asset_id = a.id and i.del_flag = '0' and p.del_flag = '0'
        )
        and not exists (select 1 from portal_category c where c.cover_image = a.object_key and c.del_flag = '0')
        </script>
        """)
    int markUnreferencedForDeletion(@Param("ids") Set<Long> ids, @Param("operator") String operator);

    @Select("""
        <script>
        select id, object_key, purpose, mime_type, size_bytes, uploader_id from portal_asset
        where state = 'DELETE_PENDING'
        <if test="ids != null">
            and id in
            <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
        </if>
        order by id
        </script>
        """)
    List<PortalAsset> findPendingDeletion(@Param("ids") Set<Long> ids);

    @Delete("delete from portal_asset where id = #{id} and object_key = #{key} and state = 'DELETE_PENDING'")
    void deletePending(@Param("id") long id, @Param("key") String key);

    @Select(CatalogSql.VISIBLE_CATEGORIES + """
        select a.id, a.object_key, a.purpose, a.mime_type, a.size_bytes, a.uploader_id from portal_asset a
        where a.id = #{id} and a.state = 'READY' and a.del_flag = '0'
        and (
            a.purpose = 'CATEGORY_COVER' and exists (
                select 1 from portal_category c join visible_category v on v.id = c.id
                where c.cover_image = a.object_key
            ) or a.purpose = 'PRODUCT_MAIN' and exists (
                select 1 from portal_product p join visible_category v on v.id = p.category_id
                where p.product_image = a.object_key and p.status = 1 and p.del_flag = '0'
            ) or a.purpose = 'PRODUCT_DETAIL' and exists (
                select 1 from portal_product_image i join portal_product p on p.id = i.product_id
                join visible_category v on v.id = p.category_id
                where i.asset_id = a.id and i.del_flag = '0' and p.status = 1 and p.del_flag = '0'
            )
        )
        """)
    PortalAsset findPublic(@Param("id") long id);
}
