package com.instrument.system.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Param;
import com.instrument.common.core.domain.entity.SysDept;

/**
 * 部门管理 数据层
 * 
 * @author instrument
 */
public interface SysDeptMapper
{
    /**
     * 查询部门管理数据
     * 
     * @param dept 部门信息
     * @return 部门信息集合
     */
    public List<SysDept> selectDeptList(SysDept dept);

    /**
     * 根据角色ID查询部门树信息
     * 
     * @param roleId 角色ID
     * @return 选中部门列表
     */
    public List<Long> selectDeptListByRoleId(@Param("roleId") Long roleId);

    /**
     * 根据部门ID查询信息
     * 
     * @param deptId 部门ID
     * @return 部门信息
     */
    public SysDept selectDeptById(Long deptId);

    SysDept lockDept(@Param("id") Long id);

    List<SysDept> lockDeptTree();

    int insertDept(SysDept dept);

    int updateDept(SysDept dept);

    int updateDeptAncestors(SysDept dept);

    int updateDeptStatus(SysDept dept);

    boolean hasUsers(@Param("id") long id);

    boolean hasRoleGrants(@Param("id") long id);

}
