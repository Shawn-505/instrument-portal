package com.instrument.web.controller.api;

import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.instrument.common.annotation.Log;
import com.instrument.common.core.domain.ApiResponse;
import com.instrument.common.core.domain.entity.SysDept;
import com.instrument.common.enums.BusinessType;
import com.instrument.common.utils.ApiIds;
import com.instrument.system.service.impl.AdminDeptService;

@RestController
@RequestMapping("/api/admin/system/dept")
public class AdminDeptController
{
    private final AdminDeptService departments;

    public AdminDeptController(AdminDeptService departments)
    {
        this.departments = departments;
    }

    @GetMapping("/tree")
    @PreAuthorize("@ss.hasPermi('system:dept:list')")
    public ApiResponse<List<DeptNode>> tree()
    {
        return ApiResponse.ok(departments.tree().stream().map(DeptNode::from).toList());
    }

    @PostMapping
    @PreAuthorize("@ss.hasPermi('system:dept:add')")
    @Log(title = "部门管理", businessType = BusinessType.INSERT)
    public ApiResponse<Map<String, String>> create(@Valid @RequestBody DeptRequest request)
    {
        return ApiResponse.ok(Map.of("id", Long.toString(departments.create(request.toDept()))));
    }

    @PutMapping("/{deptId}")
    @PreAuthorize("@ss.hasPermi('system:dept:edit')")
    @Log(title = "部门管理", businessType = BusinessType.UPDATE)
    public ApiResponse<Map<String, Integer>> update(@PathVariable String deptId, @Valid @RequestBody DeptRequest request)
    {
        SysDept dept = request.toDept();
        dept.setDeptId(ApiIds.parse(deptId));
        return ApiResponse.ok(Map.of("affected", departments.update(dept)));
    }

    @PutMapping("/{deptId}/status")
    @PreAuthorize("@ss.hasPermi('system:dept:edit')")
    @Log(title = "部门管理", businessType = BusinessType.UPDATE)
    public ApiResponse<Map<String, Integer>> changeStatus(@PathVariable String deptId, @Valid @RequestBody StatusRequest request)
    {
        return ApiResponse.ok(Map.of("affected", departments.changeStatus(ApiIds.parse(deptId), request.status().toString())));
    }

    public record DeptRequest(@NotBlank String parentId, @NotBlank @Size(max = 30) String deptName,
        @NotNull @Min(0) Integer orderNum)
    {
        SysDept toDept()
        {
            SysDept dept = new SysDept();
            dept.setParentId("0".equals(parentId) ? 0L : ApiIds.parse(parentId));
            dept.setDeptName(deptName.strip());
            dept.setOrderNum(orderNum);
            return dept;
        }
    }

    public record StatusRequest(@NotNull @Min(0) @Max(1) Integer status)
    {
    }

    public record DeptNode(String deptId, String parentId, String deptName, int orderNum, int status, List<DeptNode> children)
    {
        static DeptNode from(SysDept dept)
        {
            return new DeptNode(dept.getDeptId().toString(), dept.getParentId().toString(), dept.getDeptName(),
                dept.getOrderNum(), dept.getStatus() == null ? 0 : Integer.parseInt(dept.getStatus()),
                dept.getChildren().stream().map(DeptNode::from).toList());
        }
    }
}
