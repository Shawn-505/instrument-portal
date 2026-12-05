package com.instrument.web.controller.api;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.instrument.common.annotation.Log;
import com.instrument.common.core.domain.ApiResponse;
import com.instrument.common.core.domain.entity.SysMenu;
import com.instrument.common.enums.BusinessType;
import com.instrument.common.exception.ApiException;
import com.instrument.common.utils.ApiIds;
import com.instrument.common.utils.SecurityUtils;
import com.instrument.system.service.ISysMenuService;
import com.instrument.system.service.impl.AdminMenuService;
import com.instrument.web.controller.api.AdminUserController.SelectNode;

@RestController
@RequestMapping("/api/admin/system/menu")
public class AdminMenuController
{
    private final AdminMenuService management;
    private final ISysMenuService menus;

    public AdminMenuController(AdminMenuService management, ISysMenuService menus)
    {
        this.management = management;
        this.menus = menus;
    }

    @GetMapping("/list")
    @PreAuthorize("@ss.hasPermi('system:menu:list')")
    public ApiResponse<List<MenuView>> list(@RequestParam(required = false) String menuName,
            @RequestParam(required = false) Integer status)
    {
        if (menuName != null && menuName.length() > 50 || status != null && status != 0 && status != 1)
        {
            throw new ApiException(400, "BAD_REQUEST", "菜单查询条件无效");
        }
        SysMenu query = new SysMenu();
        query.setMenuName(menuName);
        query.setStatus(status == null ? null : status.toString());
        return ApiResponse.ok(menus.selectMenuList(query, SecurityUtils.getUserId()).stream()
            .map(MenuView::from).toList());
    }

    @GetMapping("/{menuId}")
    @PreAuthorize("@ss.hasPermi('system:menu:query')")
    public ApiResponse<MenuView> detail(@PathVariable String menuId)
    {
        return ApiResponse.ok(MenuView.from(management.find(ApiIds.parse(menuId))));
    }

    @GetMapping("/treeselect")
    @PreAuthorize("@ss.hasPermi('system:menu:list')")
    public ApiResponse<List<SelectNode>> tree(@RequestParam(defaultValue = "false") boolean assignable)
    {
        List<SysMenu> nodes = menus.selectMenuList(SecurityUtils.getUserId());
        if (assignable)
        {
            nodes = nodes.stream().filter(node -> !node.requiresSuperAdmin()).toList();
        }
        return ApiResponse.ok(menus.buildMenuTreeSelect(nodes).stream()
            .map(SelectNode::from).toList());
    }

    @PostMapping
    @PreAuthorize("@ss.hasPermi('system:menu:add')")
    @Log(title = "菜单管理", businessType = BusinessType.INSERT)
    public ApiResponse<Map<String, String>> create(@Valid @RequestBody MenuRequest request)
    {
        return ApiResponse.ok(Map.of("id", Long.toString(management.create(request.toMenu()))));
    }

    @PutMapping
    @PreAuthorize("@ss.hasPermi('system:menu:edit')")
    @Log(title = "菜单管理", businessType = BusinessType.UPDATE)
    public ApiResponse<Map<String, Integer>> update(@Valid @RequestBody MenuRequest request)
    {
        SysMenu menu = request.toMenu();
        menu.setMenuId(ApiIds.parse(request.menuId()));
        return affected(management.update(menu));
    }

    @PutMapping("/{menuId}/position")
    @PreAuthorize("@ss.hasPermi('system:menu:edit')")
    @Log(title = "菜单管理", businessType = BusinessType.UPDATE)
    public ApiResponse<Map<String, Integer>> move(@PathVariable String menuId, @Valid @RequestBody Position position)
    {
        long parentId = parseParent(position.targetParentId());
        return affected(management.move(ApiIds.parse(menuId), parentId, ApiIds.parseDistinct(position.orderedIds())));
    }

    @DeleteMapping("/{menuId}")
    @PreAuthorize("@ss.hasPermi('system:menu:remove')")
    @Log(title = "菜单管理", businessType = BusinessType.DELETE)
    public ApiResponse<Map<String, Integer>> delete(@PathVariable String menuId)
    {
        return affected(management.delete(ApiIds.parse(menuId)));
    }

    private static long parseParent(String parentId)
    {
        return "0".equals(parentId) ? 0 : ApiIds.parse(parentId);
    }

    private static ApiResponse<Map<String, Integer>> affected(int count)
    {
        return ApiResponse.ok(Map.of("affected", count));
    }

    public record MenuRequest(String menuId, @NotBlank String parentId, @NotBlank @Size(max = 50) String menuName,
        @NotBlank @Pattern(regexp = "[MCF]") String menuType, @Min(0) Integer orderNum,
        @Size(max = 200) String path, @Size(max = 255) String component, @Size(max = 100) String perms,
        @Size(max = 100) String icon, @Min(0) @Max(1) Integer isCache, @Min(0) @Max(1) Integer visible,
        @Min(0) @Max(1) Integer status)
    {
        SysMenu toMenu()
        {
            SysMenu menu = new SysMenu();
            menu.setParentId(parseParent(parentId));
            menu.setMenuName(menuName.trim());
            menu.setMenuType(menuType);
            menu.setOrderNum(orderNum);
            menu.setPath(path);
            menu.setComponent(component);
            menu.setPerms(perms == null ? null : perms.trim());
            menu.setIcon(icon);
            menu.setIsCache(isCache == null ? null : isCache.toString());
            menu.setVisible(visible == null ? null : visible.toString());
            menu.setStatus(status == null ? null : status.toString());
            return menu;
        }
    }

    public record Position(@NotBlank String targetParentId, @NotEmpty List<String> orderedIds)
    {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record MenuView(String menuId, String parentId, String menuName, String menuType, Integer orderNum,
        String path, String component, String perms, String icon, Integer isCache, Integer visible, int status,
        OffsetDateTime createTime)
    {
        static MenuView from(SysMenu node)
        {
            return new MenuView(node.getMenuId().toString(), node.getParentId().toString(), node.getMenuName(),
                node.getMenuType(), node.getOrderNum(), node.getPath(), node.getComponent(), node.getPerms(),
                node.getIcon(), numeric(node.getIsCache()), numeric(node.getVisible()), Integer.parseInt(node.getStatus()),
                AdminUserController.timestamp(node.getCreateTime()));
        }

        private static Integer numeric(String value)
        {
            return value == null || value.isEmpty() ? null : Integer.valueOf(value);
        }
    }
}
