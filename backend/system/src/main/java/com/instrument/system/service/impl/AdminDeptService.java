package com.instrument.system.service.impl;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.instrument.common.constant.UserConstants;
import com.instrument.common.core.domain.entity.SysDept;
import com.instrument.common.exception.ApiException;
import com.instrument.common.utils.SecurityUtils;
import com.instrument.system.mapper.SysDeptMapper;
import com.instrument.system.service.ISysDeptService;

@Service
public class AdminDeptService
{
    private static final long ROOT = 0L;
    private static final int MAX_ANCESTORS_LENGTH = 50;

    private final SysDeptMapper mapper;
    private final ISysDeptService departments;
    private final long messageDepartmentId;

    public AdminDeptService(SysDeptMapper mapper, ISysDeptService departments,
            @Value("${portal.messages.department-id:0}") long messageDepartmentId)
    {
        this.mapper = mapper;
        this.departments = departments;
        this.messageDepartmentId = messageDepartmentId;
    }

    public List<SysDept> tree()
    {
        return departments.buildDeptTree(departments.selectDeptList(new SysDept()));
    }

    @Transactional
    public long create(SysDept input)
    {
        Map<Long, SysDept> tree = lockTree();
        checkSiblingName(tree, input);
        input.setAncestors(pathForParent(tree, input.getParentId()));
        input.setCreateBy(SecurityUtils.getUsername());
        mapper.insertDept(input);
        return input.getDeptId();
    }

    @Transactional
    public int update(SysDept input)
    {
        Map<Long, SysDept> tree = lockTree();
        SysDept current = requireDept(tree, input.getDeptId());
        checkSiblingName(tree, input);
        String operator = SecurityUtils.getUsername();
        input.setUpdateBy(operator);
        input.setAncestors(current.getAncestors());
        if (!Objects.equals(input.getParentId(), current.getParentId()))
        {
            checkMove(tree, current.getDeptId(), input.getParentId());
            input.setAncestors(pathForParent(tree, input.getParentId()));
            Map<Long, List<SysDept>> children = tree.values().stream()
                .filter(dept -> dept.getParentId() != null)
                .collect(Collectors.groupingBy(SysDept::getParentId));
            updateDescendantPaths(children, input, operator);
        }
        return mapper.updateDept(input);
    }

    @Transactional
    public int changeStatus(long id, String status)
    {
        Map<Long, SysDept> tree = lockTree();
        SysDept current = requireDept(tree, id);
        if (status.equals(current.getStatus()))
        {
            return 0;
        }
        if (UserConstants.DEPT_NORMAL.equals(status))
        {
            pathForParent(tree, current.getParentId());
        }
        else
        {
            checkCanDisable(tree, id);
        }
        current.setStatus(status);
        current.setUpdateBy(SecurityUtils.getUsername());
        return mapper.updateDeptStatus(current);
    }

    private Map<Long, SysDept> lockTree()
    {
        return mapper.lockDeptTree().stream().collect(Collectors.toMap(SysDept::getDeptId, Function.identity()));
    }

    private SysDept requireDept(Map<Long, SysDept> tree, long id)
    {
        SysDept dept = tree.get(id);
        if (dept == null)
        {
            throw new ApiException(404, "NOT_FOUND", "部门不存在");
        }
        return dept;
    }

    private void checkSiblingName(Map<Long, SysDept> tree, SysDept input)
    {
        if (tree.values().stream().anyMatch(dept -> !dept.getDeptId().equals(input.getDeptId())
                && Objects.equals(dept.getParentId(), input.getParentId())
                && input.getDeptName().equalsIgnoreCase(dept.getDeptName())))
        {
            throw conflict("同一上级下已存在同名部门");
        }
    }

    private void checkMove(Map<Long, SysDept> tree, long id, long parentId)
    {
        Set<Long> visited = new HashSet<>();
        for (long ancestor = parentId; ancestor != ROOT; ancestor = requireDept(tree, ancestor).getParentId())
        {
            if (ancestor == id || !visited.add(ancestor))
            {
                throw conflict("部门不能移动到自身或下属部门下");
            }
        }
    }

    private String pathForParent(Map<Long, SysDept> tree, long parentId)
    {
        if (parentId == ROOT)
        {
            return Long.toString(ROOT);
        }
        SysDept parent = requireDept(tree, parentId);
        if (!UserConstants.DEPT_NORMAL.equals(parent.getStatus()))
        {
            throw conflict("上级部门已停用");
        }
        return childPath(parent);
    }

    private String childPath(SysDept parent)
    {
        String path = parent.getAncestors() + "," + parent.getDeptId();
        if (path.length() > MAX_ANCESTORS_LENGTH)
        {
            throw conflict("部门层级太深，超过祖先路径长度限制");
        }
        return path;
    }

    private void updateDescendantPaths(Map<Long, List<SysDept>> children, SysDept parent, String operator)
    {
        for (SysDept child : children.getOrDefault(parent.getDeptId(), List.of()))
        {
            child.setAncestors(childPath(parent));
            child.setUpdateBy(operator);
            mapper.updateDeptAncestors(child);
            updateDescendantPaths(children, child, operator);
        }
    }

    private void checkCanDisable(Map<Long, SysDept> tree, long id)
    {
        if (id == messageDepartmentId)
        {
            throw conflict("该部门接收门户留言，请先变更留言接收部门");
        }
        if (tree.values().stream().anyMatch(dept -> UserConstants.DEPT_NORMAL.equals(dept.getStatus())
                && dept.getAncestors() != null && List.of(dept.getAncestors().split(",")).contains(Long.toString(id))))
        {
            throw conflict("请先停用该部门下仍启用的部门");
        }
        if (mapper.hasUsers(id))
        {
            throw conflict("该部门仍有用户，请先调整用户归属");
        }
        if (mapper.hasRoleGrants(id))
        {
            throw conflict("该部门仍用于角色的自定义数据范围，请先调整授权");
        }
    }

    private ApiException conflict(String message)
    {
        return new ApiException(409, "CONFLICT", message);
    }
}
