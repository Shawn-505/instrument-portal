package com.instrument.web.controller.api;

import java.io.IOException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Map;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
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
import org.springframework.web.multipart.MultipartFile;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.github.pagehelper.PageHelper;
import com.github.pagehelper.PageInfo;
import com.instrument.common.annotation.Log;
import com.instrument.common.core.domain.ApiPage;
import com.instrument.common.core.domain.ApiResponse;
import com.instrument.common.core.domain.TreeSelect;
import com.instrument.common.core.domain.entity.SysDept;
import com.instrument.common.core.domain.entity.SysRole;
import com.instrument.common.core.domain.entity.SysUser;
import com.instrument.common.enums.BusinessType;
import com.instrument.common.exception.ApiException;
import com.instrument.common.utils.ApiIds;
import com.instrument.common.utils.poi.ExcelUtil;
import com.instrument.system.service.ISysDeptService;
import com.instrument.system.service.ISysRoleService;
import com.instrument.system.service.ISysUserService;
import com.instrument.system.service.impl.AdminUserService;

@RestController
@RequestMapping("/api/admin/system/user")
public class AdminUserController
{
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final AdminUserService userManagement;
    private final ISysUserService users;
    private final ISysRoleService roles;
    private final ISysDeptService departments;
    private final AdminUserSpreadsheet spreadsheet;

    public AdminUserController(AdminUserService userManagement, ISysUserService users,
            ISysRoleService roles, ISysDeptService departments, AdminUserSpreadsheet spreadsheet)
    {
        this.userManagement = userManagement;
        this.users = users;
        this.roles = roles;
        this.departments = departments;
        this.spreadsheet = spreadsheet;
    }

    @GetMapping("/list")
    @PreAuthorize("@ss.hasPermi('system:user:list')")
    public ApiPage<UserView> list(@Valid @ModelAttribute UserFilter filter,
            @RequestParam(defaultValue = "1") int pageNum, @RequestParam(defaultValue = "10") int pageSize)
    {
        if (pageNum < 1 || !List.of(10, 20, 50).contains(pageSize))
        {
            throw new ApiException(400, "BAD_REQUEST", "页码从 1 开始，每页支持 10、20 或 50 条");
        }
        SysUser query = filter.toUser();
        PageHelper.startPage(pageNum, pageSize).setReasonable(false);
        try
        {
            List<SysUser> matched = users.selectUserList(query);
            long total = new PageInfo<>(matched).getTotal();
            PageHelper.clearPage();
            userManagement.loadRoles(matched);
            return ApiPage.ok(matched.stream().map(UserView::from).toList(), total);
        }
        finally
        {
            PageHelper.clearPage();
        }
    }

    @GetMapping("/{userId}")
    @PreAuthorize("@ss.hasPermi('system:user:query')")
    public ApiResponse<UserView> detail(@PathVariable String userId)
    {
        return ApiResponse.ok(UserView.from(userManagement.find(ApiIds.parse(userId))));
    }

    @PostMapping
    @PreAuthorize("@ss.hasPermi('system:user:add')")
    @Log(title = "用户管理", businessType = BusinessType.INSERT, isSaveRequestData = false)
    public ApiResponse<Map<String, String>> create(@Valid @RequestBody UserCreate request)
    {
        SysUser user = profile(request);
        user.setUserName(request.userName());
        user.setPassword(request.password());
        return ApiResponse.ok(Map.of("id", Long.toString(userManagement.create(user))));
    }

    @PutMapping
    @PreAuthorize("@ss.hasPermi('system:user:edit')")
    @Log(title = "用户管理", businessType = BusinessType.UPDATE, isSaveRequestData = false)
    public ApiResponse<Map<String, Integer>> update(@Valid @RequestBody UserUpdate request)
    {
        SysUser user = profile(request);
        user.setUserId(ApiIds.parse(request.userId()));
        return affected(userManagement.update(user));
    }

    @DeleteMapping("/{userId}")
    @PreAuthorize("@ss.hasPermi('system:user:remove')")
    @Log(title = "用户管理", businessType = BusinessType.DELETE)
    public ApiResponse<Map<String, Integer>> delete(@PathVariable String userId)
    {
        return affected(userManagement.delete(ApiIds.parseDistinct(Arrays.asList(userId.split(",", -1)))));
    }

    @PutMapping("/changeStatus")
    @PreAuthorize("@ss.hasPermi('system:user:edit')")
    @Log(title = "用户管理", businessType = BusinessType.UPDATE)
    public ApiResponse<Map<String, Integer>> changeStatus(@Valid @RequestBody StatusChange request)
    {
        return affected(userManagement.changeStatus(ApiIds.parse(request.userId()), request.status().toString()));
    }

    @PostMapping("/batch-disable")
    @PreAuthorize("@ss.hasPermi('system:user:edit')")
    @Log(title = "用户管理", businessType = BusinessType.UPDATE)
    public ApiResponse<Map<String, Integer>> disable(@Valid @RequestBody BatchRequest request)
    {
        return affected(userManagement.disable(ApiIds.parseDistinct(request.ids())));
    }

    @GetMapping("/authRole/{userId}")
    @PreAuthorize("@ss.hasPermi('system:user:query')")
    public ApiResponse<RoleAssignments> getRoleAssignments(@PathVariable String userId)
    {
        SysUser target = userManagement.find(ApiIds.parse(userId));
        List<RoleOption> options = roles.selectRoleList(new SysRole()).stream()
            .filter(role -> target.isAdmin() || !role.isAdmin())
            .map(role -> new RoleOption(role.getRoleId().toString(), role.getRoleName(), Integer.parseInt(role.getStatus())))
            .toList();
        return ApiResponse.ok(new RoleAssignments(target.getUserId().toString(), roleIds(target), options));
    }

    @PutMapping("/authRole")
    @PreAuthorize("@ss.hasPermi('system:user:edit')")
    @Log(title = "用户管理", businessType = BusinessType.GRANT)
    public ApiResponse<Map<String, Integer>> assignRoles(@Valid @RequestBody AssignRoles request)
    {
        return affected(userManagement.assignRoles(ApiIds.parse(request.userId()),
            ApiIds.parseDistinct(request.roleIds()).toArray(Long[]::new)));
    }

    @GetMapping("/deptTree")
    @PreAuthorize("@ss.hasPermi('system:user:list')")
    public ApiResponse<List<SelectNode>> departmentTree(@RequestParam(required = false) String deptName,
            @RequestParam(required = false) Integer status)
    {
        if (deptName != null && deptName.length() > 30 || status != null && status != 0 && status != 1)
        {
            throw new ApiException(400, "BAD_REQUEST", "部门查询条件无效");
        }
        SysDept query = new SysDept();
        query.setDeptName(deptName);
        query.setStatus(status == null ? null : status.toString());
        return ApiResponse.ok(departments.selectDeptTreeList(query).stream().map(SelectNode::from).toList());
    }

    @PostMapping("/export")
    @PreAuthorize("@ss.hasPermi('system:user:export')")
    @Log(title = "用户管理", businessType = BusinessType.EXPORT, isSaveRequestData = false)
    public void export(@Valid @RequestBody UserFilter filter, HttpServletResponse response)
    {
        List<SysUser> rows = users.selectUserList(filter.toUser());
        attachment(response, "users.xlsx");
        new ExcelUtil<>(SysUser.class).exportExcel(response, rows, "用户");
    }

    @PostMapping("/importTemplate")
    @PreAuthorize("@ss.hasPermi('system:user:import')")
    public void importTemplate(HttpServletResponse response) throws IOException
    {
        spreadsheet.template(response);
    }

    @PostMapping("/importData")
    @PreAuthorize("@ss.hasPermi('system:user:import')")
    @Log(title = "用户管理", businessType = BusinessType.IMPORT, isSaveRequestData = false)
    public ApiResponse<AdminUserSpreadsheet.ImportResult> importData(@RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "false") boolean updateSupport) throws IOException
    {
        return ApiResponse.ok(spreadsheet.importFile(file, updateSupport));
    }

    static void attachment(HttpServletResponse response, String name)
    {
        response.setContentType(XLSX);
        response.setHeader("Content-Disposition", "attachment; filename=\"" + name + "\"");
        response.setHeader("Cache-Control", "no-store");
    }

    private static ApiResponse<Map<String, Integer>> affected(int count)
    {
        return ApiResponse.ok(Map.of("affected", count));
    }

    static SysUser profile(ProfileFields request)
    {
        SysUser user = new SysUser();
        user.setNickName(request.nickName());
        user.setDeptId(ApiIds.parse(request.deptId()));
        user.setPhonenumber(request.phonenumber());
        user.setEmail(request.email());
        user.setSex(request.sex() == null ? null : request.sex().toString());
        user.setStatus(request.status() == null ? null : request.status().toString());
        user.setRoleIds(ApiIds.parseDistinct(request.roleIds()).toArray(Long[]::new));
        user.setAvatar(request.avatar());
        user.setRemark(request.remark());
        return user;
    }

    private static List<String> roleIds(SysUser user)
    {
        return user.getRoles() == null ? List.of()
            : user.getRoles().stream().map(role -> role.getRoleId().toString()).toList();
    }

    static OffsetDateTime timestamp(Date date)
    {
        return date == null ? null : date.toInstant().atZone(BUSINESS_ZONE).toOffsetDateTime();
    }

    interface ProfileFields
    {
        String nickName();
        String deptId();
        String phonenumber();
        String email();
        Integer sex();
        Integer status();
        List<String> roleIds();
        String avatar();
        String remark();
    }

    public record UserCreate(@NotBlank @Pattern(regexp = "[A-Za-z0-9_]{4,30}") String userName,
        @NotBlank @Size(min = 8, max = 20) String password, @NotBlank @Size(min = 2, max = 30) String nickName,
        @NotBlank String deptId, @Pattern(regexp = "(?:1[3-9][0-9]{9})?") String phonenumber,
        @Email @Size(max = 50) String email, @Min(0) @Max(2) Integer sex, @Min(0) @Max(1) Integer status,
        @NotEmpty List<String> roleIds, @Size(max = 255) String avatar, @Size(max = 200) String remark)
        implements ProfileFields
    {
    }

    public record UserUpdate(@NotBlank String userId, @NotBlank @Size(min = 2, max = 30) String nickName,
        @NotBlank String deptId, @Pattern(regexp = "(?:1[3-9][0-9]{9})?") String phonenumber,
        @Email @Size(max = 50) String email, @Min(0) @Max(2) Integer sex, @Min(0) @Max(1) Integer status,
        @NotEmpty List<String> roleIds, @Size(max = 255) String avatar, @Size(max = 200) String remark)
        implements ProfileFields
    {
    }

    public record UserFilter(@Size(max = 30) String userName, @Size(max = 30) String nickName,
        @Size(max = 11) String phonenumber, String deptId, String roleId, @Min(0) @Max(1) Integer status,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate)
    {
        SysUser toUser()
        {
            if (startDate != null && endDate != null && startDate.isAfter(endDate))
            {
                throw new ApiException(400, "BAD_REQUEST", "开始日期不能晚于结束日期");
            }
            SysUser user = new SysUser();
            user.setUserName(userName);
            user.setNickName(nickName);
            user.setPhonenumber(phonenumber);
            user.setDeptId(deptId == null ? null : ApiIds.parse(deptId));
            user.setRoleId(roleId == null ? null : ApiIds.parse(roleId));
            user.setStatus(status == null ? null : status.toString());
            user.getParams().put("beginTime", startDate == null ? null : startDate.toString());
            user.getParams().put("endTime", endDate == null ? null : endDate.toString());
            return user;
        }
    }

    public record StatusChange(@NotBlank String userId, @NotNull @Min(0) @Max(1) Integer status)
    {
    }

    public record BatchRequest(@NotEmpty List<String> ids)
    {
    }

    public record AssignRoles(@NotBlank String userId, @NotEmpty List<String> roleIds)
    {
    }

    public record RoleAssignments(String userId, List<String> roleIds, List<RoleOption> roles)
    {
    }

    public record RoleOption(String roleId, String roleName, int status)
    {
    }

    public record SelectNode(String id, String label, boolean disabled, List<SelectNode> children)
    {
        static SelectNode from(TreeSelect node)
        {
            List<SelectNode> children = node.getChildren() == null ? List.of()
                : node.getChildren().stream().map(SelectNode::from).toList();
            return new SelectNode(node.getId().toString(), node.getLabel(), node.isDisabled(), children);
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record UserView(String userId, String userName, String nickName, String deptId, String phonenumber,
        String email, Integer sex, int status, String avatar, String remark, String deptName,
        List<String> roleIds, List<String> roleNames, OffsetDateTime loginDate, OffsetDateTime createTime,
        OffsetDateTime updateTime, boolean mustChangePassword)
    {
        static UserView from(SysUser user)
        {
            List<String> roles = user.getRoles() == null ? List.of()
                : user.getRoles().stream().map(SysRole::getRoleName).toList();
            return new UserView(user.getUserId().toString(), user.getUserName(), user.getNickName(),
                user.getDeptId() == null || user.getDeptId() == 0 ? null : user.getDeptId().toString(),
                user.getPhonenumber(), user.getEmail(), user.getSex() == null ? null : Integer.valueOf(user.getSex()),
                Integer.parseInt(user.getStatus()), user.getAvatar(), user.getRemark(),
                user.getDept() == null ? null : user.getDept().getDeptName(), AdminUserController.roleIds(user),
                roles, timestamp(user.getLoginDate()), timestamp(user.getCreateTime()), timestamp(user.getUpdateTime()),
                user.isMustChangePassword());
        }
    }
}
