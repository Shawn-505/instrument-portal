package com.instrument.system.service.impl;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.instrument.common.core.domain.entity.SysMenu;
import com.instrument.common.exception.ApiException;
import com.instrument.common.utils.SecurityUtils;
import com.instrument.system.mapper.SysMenuMapper;
import com.instrument.system.service.ISysMenuService;

@Service
public class AdminMenuService
{
    private static final Pattern PERMISSION = Pattern.compile("[A-Za-z0-9_]+(?::[A-Za-z0-9_]+){2}");

    private final ISysMenuService menus;
    private final SysMenuMapper mapper;

    public AdminMenuService(ISysMenuService menus, SysMenuMapper mapper)
    {
        this.menus = menus;
        this.mapper = mapper;
    }

    public SysMenu find(long id)
    {
        SysMenu node = menus.selectMenuById(id);
        if (node == null)
        {
            throw new ApiException(404, "NOT_FOUND", "菜单不存在");
        }
        checkAccess(id);
        return node;
    }

    @Transactional
    public long create(SysMenu request)
    {
        validateFields(request);
        Map<Long, SysMenu> tree = lockTree();
        checkPlacement(tree, request, request.getParentId());
        checkPermissionId(tree, request, null);
        request.setCreateBy(SecurityUtils.getUsername());
        menus.insertMenu(request);
        return request.getMenuId();
    }

    @Transactional
    public int update(SysMenu request)
    {
        Map<Long, SysMenu> tree = lockTree();
        SysMenu current = requireNode(tree, request.getMenuId());
        inheritMissingFields(request, current);
        validateFields(request);
        checkPlacement(tree, request, request.getParentId());
        for (SysMenu child : children(tree, current.getMenuId()))
        {
            if (!canContain(request.getMenuType(), child.getMenuType()))
            {
                throw conflict("当前类型不能包含原有子节点");
            }
        }
        checkPermissionId(tree, request, current);
        request.setUpdateBy(SecurityUtils.getUsername());
        return menus.updateMenu(request);
    }

    @Transactional
    public int move(long id, long parentId, List<Long> orderedIds)
    {
        Map<Long, SysMenu> tree = lockTree();
        SysMenu current = requireNode(tree, id);
        checkPlacement(tree, current, parentId);
        long originalParent = current.getParentId();
        Set<Long> expected = children(tree, parentId).stream().map(SysMenu::getMenuId).collect(Collectors.toSet());
        expected.add(id);
        if (!expected.equals(new HashSet<>(orderedIds)))
        {
            throw conflict("同级菜单已变更，请刷新后重试");
        }
        orderedIds.forEach(this::checkAccess);
        if (originalParent != parentId)
        {
            List<Long> originalSiblings = children(tree, originalParent).stream()
                .map(SysMenu::getMenuId).filter(sibling -> sibling != id).toList();
            originalSiblings.forEach(this::checkAccess);
            reorder(originalParent, originalSiblings);
        }
        reorder(parentId, orderedIds);
        return orderedIds.size();
    }

    @Transactional
    public int delete(long id)
    {
        Map<Long, SysMenu> tree = lockTree();
        requireNode(tree, id);
        if (!children(tree, id).isEmpty())
        {
            throw conflict("菜单仍有子节点");
        }
        mapper.deleteMenuGrants(id);
        return menus.deleteMenuById(id);
    }

    private Map<Long, SysMenu> lockTree()
    {
        return mapper.lockMenuTree().stream().collect(Collectors.toMap(SysMenu::getMenuId, Function.identity()));
    }

    private SysMenu requireNode(Map<Long, SysMenu> tree, long id)
    {
        SysMenu menu = tree.get(id);
        if (menu == null)
        {
            throw new ApiException(404, "NOT_FOUND", "菜单不存在");
        }
        checkAccess(id);
        return menu;
    }

    private void checkAccess(long id)
    {
        if (!SecurityUtils.isAdmin() && menus.selectMenuList(SecurityUtils.getUserId()).stream()
                .noneMatch(menu -> menu.getMenuId() == id))
        {
            throw new ApiException(403, "FORBIDDEN", "没有权限访问该菜单");
        }
    }

    private void checkPlacement(Map<Long, SysMenu> tree, SysMenu node, long parent)
    {
        SysMenu targetParent = parent == 0 ? null : requireNode(tree, parent);
        if (!canContain(targetParent == null ? "M" : targetParent.getMenuType(), node.getMenuType()))
        {
            throw conflict("菜单类型与父节点不匹配");
        }
        Set<Long> ancestors = new HashSet<>();
        for (SysMenu ancestor = targetParent; ancestor != null; ancestor = tree.get(ancestor.getParentId()))
        {
            long id = ancestor.getMenuId();
            if (Objects.equals(node.getMenuId(), id) || !ancestors.add(id))
            {
                throw conflict("菜单不能移动到自身或子节点下");
            }
        }
        if (children(tree, parent).stream().anyMatch(sibling -> !Objects.equals(sibling.getMenuId(), node.getMenuId())
                && sibling.getMenuName().equalsIgnoreCase(node.getMenuName())))
        {
            throw conflict("同级菜单名称已存在");
        }
    }

    private boolean canContain(String parentType, String type)
    {
        return switch (parentType)
        {
            case "M" -> "M".equals(type) || "C".equals(type);
            case "C" -> "F".equals(type);
            default -> false;
        };
    }

    private void validateFields(SysMenu node)
    {
        if ("F".equals(node.getMenuType()))
        {
            if (node.getPerms() == null || node.getPerms().isBlank())
            {
                throw new ApiException(400, "BAD_REQUEST", "按钮须填写权限标识");
            }
            node.setPath("");
            node.setComponent("");
            return;
        }
        else if (node.getPath() == null || node.getPath().isBlank()
                || "C".equals(node.getMenuType()) && (node.getComponent() == null || node.getComponent().isBlank()))
        {
            throw new ApiException(400, "BAD_REQUEST", "目录和页面须填写路由，页面还须填写组件路径");
        }
        String path = node.getPath().trim();
        if (!path.startsWith("/"))
        {
            path = "/" + path;
        }
        if (path.length() > 200 || path.startsWith("//") || path.contains("\\")
                || path.contains(":") || path.contains("?") || path.contains("#")
                || path.chars().anyMatch(Character::isWhitespace))
        {
            throw new ApiException(400, "BAD_REQUEST", "请填写有效的内部路由地址");
        }
        node.setPath(path);
        if ("M".equals(node.getMenuType()))
        {
            node.setComponent("");
        }
    }

    private void checkPermissionId(Map<Long, SysMenu> tree, SysMenu input, SysMenu current)
    {
        String permission = input.getPerms();
        if (permission == null || permission.isBlank() || current != null && permission.equals(current.getPerms()))
        {
            return;
        }
        if (!PERMISSION.matcher(permission).matches())
        {
            throw new ApiException(400, "BAD_REQUEST", "权限标识须采用模块:资源:操作格式");
        }
        if (!SecurityUtils.isAdmin() && !SecurityUtils.getLoginUser().getPermissions().contains(permission))
        {
            throw new ApiException(403, "FORBIDDEN", "不能设置超出当前账号权限的标识");
        }
        if (tree.values().stream().anyMatch(node -> !Objects.equals(node.getMenuId(), input.getMenuId())
            && permission.equalsIgnoreCase(node.getPerms())))
        {
            throw conflict("菜单权限标识已存在");
        }
    }

    private void inheritMissingFields(SysMenu input, SysMenu current)
    {
        if (input.getPath() == null)
        {
            input.setPath(current.getPath());
        }
        if (input.getComponent() == null)
        {
            input.setComponent(current.getComponent());
        }
        if (input.getPerms() == null)
        {
            input.setPerms(current.getPerms());
        }
    }

    private List<SysMenu> children(Map<Long, SysMenu> tree, long parent)
    {
        return tree.values().stream().filter(node -> node.getParentId() == parent)
            .sorted(Comparator.comparing(SysMenu::getOrderNum).thenComparing(SysMenu::getMenuId)).toList();
    }

    private void reorder(long parent, List<Long> ids)
    {
        String operator = SecurityUtils.getUsername();
        for (int index = 0; index < ids.size(); index++)
        {
            mapper.writeMenuPosition(ids.get(index), parent, index + 1, operator);
        }
    }

    private ApiException conflict(String message)
    {
        return new ApiException(409, "CONFLICT", message);
    }
}
