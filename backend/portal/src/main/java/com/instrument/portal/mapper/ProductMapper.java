package com.instrument.portal.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.instrument.portal.domain.Product;
import com.instrument.portal.domain.ProductFields;
import com.instrument.portal.domain.ProductFilter;
import com.instrument.portal.domain.ProductImage;

public interface ProductMapper
{
    String COLUMNS = "p.id, p.category_id, p.name, p.sub_title, "
        + "(select a.id from portal_asset a where a.object_key = p.product_image) as main_asset_id, p.sort_num, p.status, "
        + "p.published_at, p.unpublished_at, p.remark, p.version, p.create_time, p.update_time";

    String FILTER = """
        <if test="filter.categoryIds != null">
            <choose>
                <when test="filter.categoryIds.isEmpty()">and 1 = 0</when>
                <otherwise>
                    and p.category_id in
                    <foreach collection="filter.categoryIds" item="id" open="(" separator="," close=")">#{id}</foreach>
                </otherwise>
            </choose>
        </if>
        <if test="filter.name != null and filter.name != ''">and locate(#{filter.name}, p.name) &gt; 0</if>
        <if test="filter.status != null">and p.status = #{filter.status}</if>
        <if test="filter.start != null">and p.create_time &gt;= #{filter.start}</if>
        <if test="filter.end != null">and p.create_time &lt; #{filter.end}</if>
        """;

    String PUBLIC_FROM = " from portal_product p join visible_category v on v.id = p.category_id "
        + "where p.del_flag = '0' and p.status = 1 ";
    String PUBLIC_ORDER = " order by p.sort_num asc, p.published_at desc, p.id desc ";

    @Select("select " + COLUMNS + " from portal_product p where p.id = #{id} and p.del_flag = '0'")
    Product find(@Param("id") long id);

    @Select("<script>select " + COLUMNS + " from portal_product p where p.del_flag = '0' " + FILTER
        + " order by p.create_time desc, p.id desc limit #{filter.pageSize} offset #{filter.offset}</script>")
    List<Product> listAdmin(@Param("filter") ProductFilter filter);

    @Select("<script>select count(*) from portal_product p where p.del_flag = '0' " + FILTER + "</script>")
    long countAdmin(@Param("filter") ProductFilter filter);

    @Select("<script>" + CatalogSql.VISIBLE_CATEGORIES + "select " + COLUMNS + PUBLIC_FROM + FILTER + PUBLIC_ORDER
        + " limit #{filter.pageSize} offset #{filter.offset}</script>")
    List<Product> listPublic(@Param("filter") ProductFilter filter);

    @Select("<script>" + CatalogSql.VISIBLE_CATEGORIES + "select count(*) " + PUBLIC_FROM + FILTER + "</script>")
    long countPublic(@Param("filter") ProductFilter filter);

    @Select(CatalogSql.VISIBLE_CATEGORIES + """
        , ranked_products as (
            select p.*, row_number() over (partition by v.root_id order by p.published_at desc, p.id desc) as rn
        """ + PUBLIC_FROM + ") select " + COLUMNS + " from ranked_products p where p.rn <= 4 "
        + "order by p.published_at desc, p.id desc")
    List<Product> homeProducts();

    @Select(CatalogSql.VISIBLE_CATEGORIES + "select " + COLUMNS + PUBLIC_FROM
        + " and p.category_id = #{categoryId} and p.id <> #{excludeId} " + PUBLIC_ORDER + "limit 4")
    List<Product> related(@Param("categoryId") long categoryId, @Param("excludeId") long excludeId);

    @Select("""
        <script>
        select product_id, asset_id from portal_product_image where del_flag = '0' and product_id in
        <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
        order by product_id, order_num, id
        </script>
        """)
    List<ProductImage> images(@Param("ids") List<Long> ids);

    @Select("""
        select exists(select 1 from portal_product where category_id = #{fields.categoryId}
            and name = #{fields.name} and del_flag = '0' and id != #{excludeId})
        """)
    boolean sameName(@Param("fields") ProductFields fields, @Param("excludeId") long excludeId);

    @Insert("""
        insert into portal_product (category_id, name, sub_title, product_image, sort_num, remark,
            create_by, create_time, update_time)
        values (#{fields.categoryId}, #{fields.name}, #{fields.subTitle},
            (select object_key from portal_asset where id = #{fields.mainAssetId}), #{fields.sortNum},
            #{fields.remark}, #{operator}, utc_timestamp(6), utc_timestamp(6))
        """)
    void insert(@Param("fields") ProductFields fields, @Param("operator") String operator);

    @Select("select last_insert_id()")
    long lastId();

    @Update("""
        update portal_product set category_id = #{fields.categoryId}, name = #{fields.name},
            sub_title = #{fields.subTitle}, product_image = (select object_key from portal_asset where id = #{fields.mainAssetId}),
            sort_num = #{fields.sortNum},
            remark = #{fields.remark}, version = version + 1, update_by = #{operator}, update_time = utc_timestamp(6)
        where id = #{id} and version = #{version} and del_flag = '0'
        """)
    int update(@Param("id") long id, @Param("version") long version, @Param("fields") ProductFields fields,
        @Param("operator") String operator);

    @Update("""
        update portal_product set status = #{status}, version = version + 1,
            published_at = if(#{status} = 1, utc_timestamp(6), published_at),
            unpublished_at = if(#{status} = 2, utc_timestamp(6), unpublished_at),
            update_by = #{operator}, update_time = utc_timestamp(6)
        where id = #{id} and version = #{version} and del_flag = '0'
        """)
    int status(@Param("id") long id, @Param("version") long version, @Param("status") int status,
        @Param("operator") String operator);

    @Insert("""
        insert into portal_product_status_log (product_id, before_status, after_status, operator_id,
            create_by, create_time, update_time)
        values (#{id}, #{before}, #{after}, #{operatorId}, #{operator}, utc_timestamp(6), utc_timestamp(6))
        """)
    void recordStatus(@Param("id") long id, @Param("before") int before, @Param("after") int after,
        @Param("operatorId") long operatorId, @Param("operator") String operator);

    @Update("""
        update portal_product_image set del_flag = '2', update_by = #{operator}, update_time = utc_timestamp(6)
        where product_id = #{id} and del_flag = '0'
        """)
    void clearImages(@Param("id") long id, @Param("operator") String operator);

    @Insert("""
        insert into portal_product_image (product_id, asset_id, order_num, create_by, create_time, update_time)
        values (#{id}, #{assetId}, #{orderNum}, #{operator}, utc_timestamp(6), utc_timestamp(6))
        """)
    void insertImage(@Param("id") long id, @Param("assetId") long assetId, @Param("orderNum") int orderNum,
        @Param("operator") String operator);

    @Update("""
        update portal_product set del_flag = '2', version = version + 1, update_by = #{operator},
            update_time = utc_timestamp(6) where id = #{id} and del_flag = '0'
        """)
    int delete(@Param("id") long id, @Param("operator") String operator);
}
