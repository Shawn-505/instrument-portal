package com.instrument.portal.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;
import com.instrument.portal.domain.MessageQuery;
import com.instrument.portal.domain.MessageSubmission;
import com.instrument.portal.domain.VisitorMessage;

public interface VisitorMessageMapper
{
    String COLUMNS = """
        m.id, m.guest_name, m.phone_ciphertext, m.masked_phone, m.company, m.product_id, m.product_name,
        m.source_type, m.submit_ip, m.content, m.privacy_version, m.dept_id, m.status, m.handle_remark,
        m.handle_by, u.nick_name as handle_by_name, m.handle_time, m.version, m.create_time
        """;

    String FILTER = """
        <if test="query.guestName != null">and locate(#{query.guestName}, m.guest_name) &gt; 0</if>
        <if test="query.phoneLookup != null">and m.phone_lookup = #{query.phoneLookup}</if>
        <if test="query.productName != null">and locate(#{query.productName}, m.product_name) &gt; 0</if>
        <if test="query.status != null">and m.status = #{query.status}</if>
        <if test="query.start != null">and m.create_time &gt;= #{query.start}</if>
        <if test="query.end != null">and m.create_time &lt; #{query.end}</if>
        ${query.params.dataScope}
        """;

    @Select("""
        select exists(select 1 from sys_dept where dept_id = #{id} and status = '0' and del_flag = '0')
        """)
    boolean validDepartment(@Param("id") long id);

    @Insert("""
        insert into portal_message (guest_name, phone_ciphertext, phone_lookup, masked_phone, company,
            product_id, product_name, source_type, submit_ip, content, privacy_version, dept_id,
            create_time, update_time)
        values (#{item.guestName}, #{item.phoneCiphertext}, #{item.phoneLookup}, #{item.maskedPhone}, #{item.company},
            #{item.productId}, #{item.productName}, #{item.sourceType}, #{item.submitIp}, #{item.content},
            #{item.privacyVersion}, #{item.deptId}, utc_timestamp(6), utc_timestamp(6))
        """)
    void insert(@Param("item") MessageSubmission item);

    @Select("<script>select " + COLUMNS + """
        from portal_message m left join sys_user u on u.user_id = m.handle_by where m.del_flag = '0'
        """ + FILTER + """
        order by m.create_time desc, m.id desc
        <if test="limit != null">limit #{limit} offset #{offset}</if>
        </script>
        """)
    List<VisitorMessage> list(@Param("query") MessageQuery query, @Param("limit") Integer limit, @Param("offset") long offset);

    @Select("<script>select count(*) from portal_message m where m.del_flag = '0' " + FILTER + "</script>")
    long count(@Param("query") MessageQuery query);

    @Select("select " + COLUMNS + """
        from portal_message m left join sys_user u on u.user_id = m.handle_by
        where m.id = #{id} and m.del_flag = '0' ${query.params.dataScope}
        """)
    VisitorMessage detail(@Param("query") MessageQuery query, @Param("id") long id);

    @Select("""
        select m.version from portal_message m where m.id = #{id} and m.del_flag = '0'
        ${query.params.dataScope} for update
        """)
    Long lockVersion(@Param("query") MessageQuery query, @Param("id") long id);

    @Update("""
        <script>
        update portal_message
        <set>
            <if test="status != null">
                status = #{status}, handle_by = #{operatorId}, handle_time = utc_timestamp(6),
            </if>
            <if test="remark != null">handle_remark = #{remark},</if>
            version = version + 1, update_by = #{operator}, update_time = utc_timestamp(6)
        </set>
        where id = #{id} and version = #{version} and del_flag = '0'
        </script>
        """)
    int handle(@Param("id") long id, @Param("version") long version, @Param("status") Integer status,
        @Param("remark") String remark, @Param("operatorId") long operatorId, @Param("operator") String operator);

    @Update("""
        update portal_message set del_flag = '2', version = version + 1, update_by = #{operator},
            update_time = utc_timestamp(6) where id = #{id} and del_flag = '0'
        """)
    int delete(@Param("id") long id, @Param("operator") String operator);
}
