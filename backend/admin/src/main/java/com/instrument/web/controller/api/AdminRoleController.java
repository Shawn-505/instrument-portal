package com.instrument.web.controller.api;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import com.instrument.common.annotation.Log;
import com.instrument.common.core.domain.ApiPage;
import com.instrument.common.core.domain.ApiResponse;
import com.instrument.common.core.domain.entity.SysDept;
import com.instrument.common.core.domain.entity.SysRole;
import com.instrument.common.enums.BusinessType;
import com.instrument.common.exception.ApiException;
import com.instrument.common.utils.ApiIds;
import com.instrument.common.utils.SecurityUtils;
import com.instrument.system.service.ISysDeptService;
import com.instrument.system.service.ISysMenuService;
import com.instrument.system.service.ISysRoleService;
import com.instrument.system.service.impl.AdminRoleService;
import com.instrument.web.controller.api.AdminUserController.SelectNode;

@RestController
@RequestMapping("/api/admin/system")
public class AdminRoleController
{
    private final AdminRoleService management;
    private final ISysRoleService roles;
    private final ISysMenuService menus;
    private final ISysDeptService departments;

    public AdminRoleController(AdminRoleService management, ISysRoleService roles, ISysMenuService menus,
            ISysDeptService departments)
    {
        this.management = management;
        this.roles = roles;
        this.menus = menus;
        this.departments = departments;
    }

    @GetMapping("/role/list")
    @PreAuthorize("@ss.hasPermi('system:role:list')")
    public ApiPage<RoleView> list(@Valid @ModelAttribute RoleFilter filter,
            @RequestParam(defaultValue = "1") int pageNum, @RequestParam(defaultValue = "10") int pageSize)
    {
        if (pageNum < 1 || !List.of(10, 20, 50).contains(pageSize))
        {
            throw new ApiException(400, "BAD_REQUEST", "页码从 1 开始，每页支持 10、20 或 50 条");
        }
        SysRole query = filter.toRole();
        PageHelper.startPage(pageNum, pageSize).setReasonable(false);
        try
        {
            List<SysRole> matched = roles.selectRoleList(query);
            return ApiPage.ok(matched.stream().map(RoleView::summary).toList(), new PageInfo<>(matched).getTotal());
        }
        finally
        {
            PageHelper.clearPage();
        }
    }

    @GetMapping("/role/{roleId}")
    @PreAuthorize("@ss.hasPermi('system:role:query')")
    public ApiResponse<RoleView> detail(@PathVariable String roleId)
    {
        long id = ApiIds.parse(roleId);
        SysRole role = management.find(id);
        return ApiResponse.ok(RoleView.from(role, strings(menus.selectMenuListByRoleId(id)),
            strings(departments.selectDeptListByRoleId(id)), roles.countUserRoleByRoleId(id)));
    }

    @PostMapping("/role")
    @PreAuthorize("@ss.hasPermi('system:role:add')")
    @Log(title = "角色管理", businessType = BusinessType.INSERT)
    public ApiResponse<Map<String, String>> create(@Valid @RequestBody SaveRole request)
    {
        if (request.dataScope() == null)
        {
            throw new ApiException(400, "BAD_REQUEST", "请选择数据范围");
        }
        SysRole role = request.toRole();
        if (role.getRoleSort() == null)
        {
            role.setRoleSort(0);
        }
        if (role.getStatus() == null)
        {
            role.setStatus("0");
        }
        if (role.getMenuIds() == null)
        {
            role.setMenuIds(new Long[0]);
        }
        return ApiResponse.ok(Map.of("id", Long.toString(management.create(role))));
    }

    @PutMapping("/role")
    @PreAuthorize("@ss.hasPermi('system:role:edit')")
    @Log(title = "角色管理", businessType = BusinessType.UPDATE)
    public ApiResponse<Map<String, Integer>> update(@Valid @RequestBody SaveRole request)
    {
        SysRole role = request.toRole();
        role.setRoleId(ApiIds.parse(request.roleId()));
        return affected(management.update(role));
    }

    @DeleteMapping("/role/{roleId}")
    @PreAuthorize("@ss.hasPermi('system:role:remove')")
    @Log(title = "角色管理", businessType = BusinessType.DELETE)
    public ApiResponse<Map<String, Integer>> delete(@PathVariable String roleId)
    {
        return affected(management.delete(ApiIds.parseDistinct(Arrays.asList(roleId.split(",", -1)))));
    }

    @PutMapping("/role/changeStatus")
    @PreAuthorize("@ss.hasPermi('system:role:edit')")
    @Log(title = "角色管理", businessType = BusinessType.UPDATE)
    public ApiResponse<Map<String, Integer>> changeStatus(@Valid @RequestBody ChangeStatus request)
    {
        SysRole role = new SysRole(ApiIds.parse(request.roleId()));
        role.setStatus(request.status().toString());
        return affected(management.changeStatus(role));
    }

    @PutMapping("/role/dataScope")
    @PreAuthorize("@ss.hasPermi('system:role:edit')")
    @Log(title = "角色管理", businessType = BusinessType.UPDATE)
    public ApiResponse<Map<String, Integer>> dataScope(@Valid @RequestBody ChangeScope request)
    {
        SysRole role = new SysRole(ApiIds.parse(request.roleId()));
        role.setDataScope(request.dataScope().toString());
        role.setDeptIds(scopeDepartments(request.dataScope(), request.deptIds()));
        return affected(management.changeScope(role));
    }

    @GetMapping("/role/deptTree/{roleId}")
    @PreAuthorize("@ss.hasPermi('system:role:query')")
    public ApiResponse<Map<String, Object>> deptTree(@PathVariable String roleId)
    {
        long id = ApiIds.parse(roleId);
        management.find(id);
        return ApiResponse.ok(Map.of("checkedKeys", strings(departments.selectDeptListByRoleId(id)),
            "depts", departments.selectDeptTreeList(new SysDept()).stream().map(SelectNode::from).toList()));
    }

    @GetMapping("/menu/roleMenuTreeselect/{roleId}")
    @PreAuthorize("@ss.hasPermi('system:role:query')")
    public ApiResponse<Map<String, Object>> menuTree(@PathVariable String roleId)
    {
        long id = ApiIds.parse(roleId);
        management.find(id);
        var nodes = menus.buildMenuTreeSelect(menus.selectMenuList(SecurityUtils.getUserId()).stream()
            .filter(node -> !node.requiresSuperAdmin()).toList());
        return ApiResponse.ok(Map.of("checkedKeys", strings(menus.selectMenuListByRoleId(id)),
            "menus", nodes.stream().map(SelectNode::from).toList()));
    }

    @GetMapping("/role/optionselect")
    @PreAuthorize("@ss.hasPermi('system:role:query')")
    public ApiResponse<List<Option>> options()
    {
        SysRole filter = new SysRole();
        filter.setStatus("0");
        return ApiResponse.ok(roles.selectRoleList(filter).stream()
            .filter(role -> !role.isAdmin() && "0".equals(role.getStatus()))
            .map(role -> new Option(role.getRoleId().toString(), role.getRoleName())).toList());
    }

    private static Long[] scopeDepartments(Integer scope, List<String> ids)
    {
        return scope == null || scope != 2 ? new Long[0] : optionalIds(ids);
    }

    private static Long[] optionalIds(List<String> ids)
    {
        return ids == null || ids.isEmpty() ? new Long[0] : ApiIds.parseDistinct(ids).toArray(Long[]::new);
    }

    private static List<String> strings(List<Long> ids)
    {
        return ids.stream().map(String::valueOf).toList();
    }

    private static ApiResponse<Map<String, Integer>> affected(int count)
    {
        return ApiResponse.ok(Map.of("affected", count));
    }

    public record SaveRole(String roleId, @NotBlank @Size(min = 2, max = 30) String roleName,
        @NotBlank @Pattern(regexp = "[a-z0-9:]{2,50}") String roleKey, @Min(0) Integer roleSort,
        @Min(1) @Max(5) Integer dataScope, List<String> menuIds, List<String> deptIds,
        @Min(0) @Max(1) Integer status, @Size(max = 200) String remark)
    {
        SysRole toRole()
        {
            SysRole role = new SysRole();
            role.setRoleName(roleName);
            role.setRoleKey(roleKey);
            role.setRoleSort(roleSort);
            role.setStatus(status == null ? null : status.toString());
            role.setRemark(remark);
            role.setDataScope(dataScope == null ? null : dataScope.toString());
            role.setMenuIds(menuIds == null ? null : optionalIds(menuIds));
            role.setDeptIds(scopeDepartments(dataScope, deptIds));
            return role;
        }
    }

    public record ChangeStatus(@NotBlank String roleId, @NotNull @Min(0) @Max(1) Integer status)
    {
    }

    public record ChangeScope(@NotBlank String roleId, @NotNull @Min(1) @Max(5) Integer dataScope,
        List<String> deptIds)
    {
    }

    public record RoleFilter(@Size(max = 30) String roleName, @Size(max = 50) String roleKey,
        @Min(0) @Max(1) Integer status, @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate)
    {
        SysRole toRole()
        {
            if (startDate != null && endDate != null && startDate.isAfter(endDate))
            {
                throw new ApiException(400, "BAD_REQUEST", "开始日期不能晚于结束日期");
            }
            SysRole role = new SysRole();
            role.setRoleName(roleName);
            role.setRoleKey(roleKey);
            role.setStatus(status == null ? null : status.toString());
            role.getParams().put("beginTime", startDate == null ? null : startDate.toString());
            role.getParams().put("endTime", endDate == null ? null : endDate.toString());
            return role;
        }
    }

    public record Option(String roleId, String roleName)
    {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record RoleView(String roleId, String roleName, String roleKey, Integer roleSort, int dataScope,
        List<String> menuIds, List<String> deptIds, int status, String remark, Integer userCount,
        OffsetDateTime createTime, OffsetDateTime updateTime)
    {
        static RoleView summary(SysRole role)
        {
            return from(role, null, null, null);
        }

        static RoleView from(SysRole role, List<String> menuIds, List<String> deptIds, Integer count)
        {
            return new RoleView(role.getRoleId().toString(), role.getRoleName(), role.getRoleKey(), role.getRoleSort(),
                Integer.parseInt(role.getDataScope()), menuIds, deptIds, Integer.parseInt(role.getStatus()),
                role.getRemark(), count, AdminUserController.timestamp(role.getCreateTime()),
                AdminUserController.timestamp(role.getUpdateTime()));
        }
    }
}
