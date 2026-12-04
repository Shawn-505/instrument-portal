package com.instrument.portal.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.instrument.common.exception.ApiException;
import com.instrument.portal.domain.Category;
import com.instrument.portal.domain.CategoryFields;
import com.instrument.portal.mapper.CatalogRevisionMapper;
import com.instrument.portal.mapper.CategoryMapper;

@Service
public class CategoryService
{
    private static final int MAX_DEPTH = 3;

    private final CategoryMapper categories;
    private final CatalogRevisionMapper revision;

    public CategoryService(CategoryMapper categories, CatalogRevisionMapper revision)
    {
        this.categories = categories;
        this.revision = revision;
    }

    public List<Node> adminTree(String keyword, Integer status)
    {
        String search = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        return tree(0, children(categories.list()), node -> (status == null || node.status() == status)
            && node.name().toLowerCase(Locale.ROOT).contains(search));
    }

    public Node detail(long id)
    {
        List<Category> all = categories.list();
        Category category = require(index(all), id);
        return new Node(category, tree(id, children(all), node -> true));
    }

    public List<Node> publicTree()
    {
        Map<Long, List<Category>> enabled = children(categories.list().stream()
            .filter(category -> category.status() == 0).toList());
        return tree(0, enabled, node -> true);
    }

    @Transactional
    public long create(long parentId, CategoryFields fields, String operator)
    {
        revision.lock();
        Map<Long, Category> all = index(categories.list());
        int depth = parentDepth(all, parentId, 0);
        if (depth >= MAX_DEPTH)
        {
            throw invalidMove("分类最多支持三级");
        }
        checkCover(fields.coverAssetId());
        try
        {
            categories.insert(parentId, fields, fields.orderNum() == null ? 0 : fields.orderNum(), operator);
        }
        catch (DuplicateKeyException error)
        {
            throw duplicate();
        }
        long id = categories.lastId();
        revision.increment(operator);
        return id;
    }

    @Transactional
    public int update(long id, CategoryFields fields, boolean coverSupplied, String operator)
    {
        revision.lock();
        List<Category> all = categories.list();
        Category current = require(index(all), id);
        if (!current.nodeType().equals(fields.nodeType()))
        {
            validateTyping(id, fields.nodeType(), children(all).getOrDefault(id, List.of()).size());
        }
        Long cover = coverSupplied ? fields.coverAssetId() : current.coverAssetId();
        checkCover(cover);
        CategoryFields replacement = new CategoryFields(fields.name(), fields.nodeType(), fields.orderNum(),
            fields.icon() == null ? current.icon() : fields.icon(), cover,
            fields.remark() == null ? current.remark() : fields.remark());
        int affected;
        try
        {
            affected = categories.update(id, replacement,
                fields.orderNum() == null ? current.orderNum() : fields.orderNum(), operator);
        }
        catch (DuplicateKeyException error)
        {
            throw duplicate();
        }
        revision.increment(operator);
        return affected;
    }

    @Transactional
    public int changeStatus(long id, int status, String operator)
    {
        revision.lock();
        Category current = require(index(categories.list()), id);
        if (current.status() == status)
        {
            return 0;
        }
        int affected = categories.status(id, status, operator);
        revision.increment(operator);
        return affected;
    }

    @Transactional
    public int move(long id, long targetParentId, List<Long> orderedIds, String operator)
    {
        revision.lock();
        List<Category> all = categories.list();
        Map<Long, Category> indexed = index(all);
        Map<Long, List<Category>> byParent = children(all);
        Category node = require(indexed, id);
        if (parentDepth(indexed, targetParentId, id) + subtreeDepth(id, byParent) > MAX_DEPTH)
        {
            throw invalidMove("移动后的子树超过三级");
        }
        Set<Long> expected = byParent.getOrDefault(targetParentId, List.of()).stream().map(Category::id)
            .collect(Collectors.toSet());
        expected.add(id);
        if (orderedIds.size() != expected.size() || !expected.equals(new HashSet<>(orderedIds)))
        {
            throw new ApiException(409, "SIBLING_SET_CHANGED", "同级分类已变更，请刷新后重试");
        }
        try
        {
            if (node.parentId() != targetParentId)
            {
                List<Long> oldSiblings = byParent.getOrDefault(node.parentId(), List.of()).stream()
                    .map(Category::id).filter(other -> other != id).toList();
                reorder(node.parentId(), oldSiblings, operator);
            }
            reorder(targetParentId, orderedIds, operator);
        }
        catch (DuplicateKeyException error)
        {
            throw duplicate();
        }
        revision.increment(operator);
        return orderedIds.size();
    }

    @Transactional
    public int delete(long id, String operator)
    {
        revision.lock();
        List<Category> all = categories.list();
        require(index(all), id);
        int childCount = children(all).getOrDefault(id, List.of()).size();
        int productCount = categories.countProducts(id);
        if (childCount != 0 || productCount != 0)
        {
            throw new ApiException(409, "CATEGORY_IN_USE", "分类仍包含子节点或产品",
                Map.of("childCount", childCount, "productCount", productCount));
        }
        int affected = categories.delete(id, operator);
        revision.increment(operator);
        return affected;
    }

    private void validateTyping(long id, String type, int childCount)
    {
        if ("C".equals(type) && childCount > 0 || "M".equals(type) && categories.countProducts(id) > 0)
        {
            throw new ApiException(409, "CATEGORY_IN_USE", "当前依赖不允许变更分类类型");
        }
    }

    private void checkCover(Long coverAssetId)
    {
        if (coverAssetId != null && !categories.validCover(coverAssetId))
        {
            throw new ApiException(409, "ASSET_UNAVAILABLE", "分类封面资源不可用");
        }
    }

    private int parentDepth(Map<Long, Category> all, long parentId, long movingId)
    {
        if (parentId != 0 && !"M".equals(require(all, parentId).nodeType()))
        {
            throw invalidMove("末级分类不能包含子节点");
        }
        int depth = 0;
        Set<Long> visited = new HashSet<>();
        for (long current = parentId; current != 0; current = require(all, current).parentId())
        {
            if (current == movingId || !visited.add(current))
            {
                throw invalidMove("分类不能移动到自身或后代下");
            }
            depth++;
        }
        return depth;
    }

    private int subtreeDepth(long id, Map<Long, List<Category>> byParent)
    {
        return 1 + byParent.getOrDefault(id, List.of()).stream()
            .mapToInt(child -> subtreeDepth(child.id(), byParent)).max().orElse(0);
    }

    private void reorder(long parent, List<Long> ids, String operator)
    {
        for (int index = 0; index < ids.size(); index++)
        {
            categories.position(ids.get(index), parent, index + 1, operator);
        }
    }

    private List<Node> tree(long parent, Map<Long, List<Category>> byParent, java.util.function.Predicate<Category> filter)
    {
        List<Node> result = new ArrayList<>();
        for (Category category : byParent.getOrDefault(parent, List.of()))
        {
            List<Node> nested = tree(category.id(), byParent, filter);
            if (filter.test(category) || !nested.isEmpty())
            {
                result.add(new Node(category, nested));
            }
        }
        return List.copyOf(result);
    }

    private Map<Long, List<Category>> children(List<Category> all)
    {
        return all.stream().collect(Collectors.groupingBy(Category::parentId));
    }

    private Map<Long, Category> index(List<Category> all)
    {
        return all.stream().collect(Collectors.toMap(Category::id, Function.identity()));
    }

    private Category require(Map<Long, Category> all, long id)
    {
        Category category = all.get(id);
        if (category == null)
        {
            throw new ApiException(404, "NOT_FOUND", "分类不存在");
        }
        return category;
    }

    private ApiException invalidMove(String message)
    {
        return new ApiException(409, "INVALID_TREE_MOVE", message);
    }

    private ApiException duplicate()
    {
        return new ApiException(409, "CONFLICT", "同级分类名称已存在");
    }

    public record Node(Category value, List<Node> children)
    {
    }
}
