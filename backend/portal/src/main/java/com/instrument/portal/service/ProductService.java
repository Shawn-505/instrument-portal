package com.instrument.portal.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.instrument.common.exception.ApiException;
import com.instrument.portal.domain.Category;
import com.instrument.portal.domain.PortalAsset;
import com.instrument.portal.domain.PortalAsset.Purpose;
import com.instrument.portal.domain.Product;
import com.instrument.portal.domain.ProductFields;
import com.instrument.portal.domain.ProductFilter;
import com.instrument.portal.domain.ProductImage;
import com.instrument.portal.mapper.AssetMapper;
import com.instrument.portal.mapper.CatalogRevisionMapper;
import com.instrument.portal.mapper.CategoryMapper;
import com.instrument.portal.mapper.ProductMapper;

@Service
public class ProductService
{
    private static final int DRAFT = 0;
    private static final int PUBLISHED = 1;
    private static final int UNPUBLISHED = 2;

    private final ProductMapper products;
    private final CategoryMapper categories;
    private final AssetMapper assets;
    private final PortalAssetService imageStorage;
    private final CatalogRevisionMapper revision;

    public ProductService(ProductMapper products, CategoryMapper categories, AssetMapper assets,
            PortalAssetService imageStorage, CatalogRevisionMapper revision)
    {
        this.products = products;
        this.categories = categories;
        this.assets = assets;
        this.imageStorage = imageStorage;
        this.revision = revision;
    }

    @Transactional(readOnly = true)
    public Page<ProductDetails> adminList(Long categoryId, String name, Integer status, LocalDateTime start,
            LocalDateTime end, int pageNum, int pageSize)
    {
        Map<Long, Category> indexed = categoryIndex();
        ProductFilter filter = new ProductFilter(descendants(indexed, categoryId), name, status, start, end, pageSize,
            (pageNum - 1L) * pageSize);
        List<Product> rows = products.listAdmin(filter);
        Map<Long, List<Long>> images = imageIds(rows.stream().map(Product::id).toList());
        return new Page<>(rows.stream().map(product -> details(product, indexed, images, List.of())).toList(),
            products.countAdmin(filter));
    }

    @Transactional(readOnly = true)
    public ProductDetails adminDetail(long id)
    {
        return details(requireProduct(id, false), categoryIndex(), imageIds(List.of(id)), List.of());
    }

    @Transactional
    public long create(ProductFields request, String operator)
    {
        revision.lock();
        validate(request, 0);
        ProductFields fields = new ProductFields(request.categoryId(), request.name(), request.subTitle(),
            request.mainAssetId(), request.detailAssetIds(), request.sortNum() == null ? 0 : request.sortNum(),
            request.remark(), request.confirmDuplicateName());
        products.insert(fields, operator);
        long id = products.lastId();
        replaceImages(id, fields.detailAssetIds(), operator);
        revision.increment(operator);
        return id;
    }

    @Transactional
    public int update(long id, long version, ProductFields request, String operator)
    {
        revision.lock();
        Product current = requireProduct(id, false);
        requireVersion(current, version);
        validate(request, id);
        ProductFields fields = new ProductFields(request.categoryId(), request.name(),
            request.subTitle() == null ? current.subTitle() : request.subTitle(), request.mainAssetId(),
            request.detailAssetIds(), request.sortNum() == null ? current.sortNum() : request.sortNum(),
            request.remark() == null ? current.remark() : request.remark(), request.confirmDuplicateName());
        requireSaved(products.update(id, version, fields, operator), current);
        replaceImages(id, request.detailAssetIds(), operator);
        revision.increment(operator);
        return 1;
    }

    @Transactional
    public int changeStatus(long id, long version, int target, long operatorId, String operator)
    {
        revision.lock();
        Product current = requireProduct(id, false);
        requireVersion(current, version);
        if (target == PUBLISHED && (current.status() == DRAFT || current.status() == UNPUBLISHED))
        {
            Map<Long, Category> indexed = categoryIndex();
            Category category = indexed.get(current.categoryId());
            if (category == null || !"C".equals(category.nodeType()) || !visible(indexed, category.id())
                    || current.name() == null || current.name().isBlank() || !hasPurpose(current.mainAssetId(), Purpose.PRODUCT_MAIN))
            {
                throw new ApiException(409, "INCOMPLETE_PRODUCT", "产品缺少上架所需名称、分类或主图");
            }
        }
        else if (target != UNPUBLISHED || current.status() != PUBLISHED)
        {
            throw invalidStatus();
        }
        requireSaved(products.status(id, version, target, operator), current);
        products.recordStatus(id, current.status(), target, operatorId, operator);
        revision.increment(operator);
        return 1;
    }

    @Transactional
    public int delete(List<Long> ids, String operator)
    {
        revision.lock();
        Set<Long> imageIds = new HashSet<>();
        for (Long id : ids)
        {
            Product product = requireProduct(id, false);
            if (product.status() == PUBLISHED)
            {
                throw invalidStatus();
            }
            imageIds.add(product.mainAssetId());
        }
        if (!ids.isEmpty())
        {
            products.images(ids).forEach(image -> imageIds.add(image.assetId()));
        }
        for (Long id : ids)
        {
            products.clearImages(id, operator);
            products.delete(id, operator);
        }
        imageStorage.queueUnreferencedProductImages(imageIds, operator);
        revision.increment(operator);
        return ids.size();
    }

    @Transactional(readOnly = true)
    public Page<Product> publicList(Long categoryId, String keyword, int pageNum)
    {
        Map<Long, Category> indexed = categoryIndex();
        if (categoryId != null && !visible(indexed, categoryId))
        {
            throw unavailableCategory();
        }
        ProductFilter filter = new ProductFilter(descendants(indexed, categoryId), keyword, null,
            null, null, 12, (pageNum - 1L) * 12);
        return new Page<>(products.listPublic(filter), products.countPublic(filter));
    }

    @Transactional(readOnly = true)
    public ProductDetails publicDetail(long id)
    {
        Product product = requireProduct(id, true);
        Map<Long, Category> indexed = categoryIndex();
        if (!visible(indexed, product.categoryId()))
        {
            throw unavailableCategory();
        }
        return details(product, indexed, imageIds(List.of(id)), products.related(product.categoryId(), id));
    }

    @Transactional(readOnly = true)
    public List<HomeGroup> homeGroups()
    {
        List<Category> all = categories.list();
        Map<Long, Category> indexed = all.stream().collect(Collectors.toMap(Category::id, Function.identity()));
        Map<Long, List<Product>> byRoot = products.homeProducts().stream()
            .collect(Collectors.groupingBy(product -> path(indexed, product.categoryId()).get(0).id()));
        return all.stream().filter(category -> category.parentId() == 0 && byRoot.containsKey(category.id()))
            .map(category -> new HomeGroup(category, byRoot.get(category.id()))).toList();
    }

    private void validate(ProductFields request, long id)
    {
        if (request.name().length() < 2 || request.name().length() > 100)
        {
            throw new ApiException(400, "BAD_REQUEST", "产品名称须为 2–100 字");
        }
        Map<Long, Category> indexed = categoryIndex();
        Category category = indexed.get(request.categoryId());
        if (category == null || !"C".equals(category.nodeType()) || !visible(indexed, category.id()))
        {
            throw new ApiException(409, "INVALID_CATEGORY", "只能选择有效的末级分类");
        }
        List<Long> details = request.detailAssetIds();
        if (!hasPurpose(request.mainAssetId(), Purpose.PRODUCT_MAIN)
                || details != null && details.stream().anyMatch(assetId -> !hasPurpose(assetId, Purpose.PRODUCT_DETAIL)))
        {
            throw new ApiException(409, "ASSET_UNAVAILABLE", "图片资源不存在或用途不符");
        }
        if (!request.confirmDuplicateName() && products.sameName(request, id))
        {
            throw new ApiException(409, "DUPLICATE_PRODUCT_NAME", "该分类下有同名产品，请确认");
        }
    }

    private boolean hasPurpose(long id, Purpose purpose)
    {
        PortalAsset asset = assets.find(id);
        return asset != null && asset.purpose() == purpose;
    }

    private void replaceImages(long id, List<Long> imageIds, String operator)
    {
        if (imageIds != null)
        {
            products.clearImages(id, operator);
            for (int index = 0; index < imageIds.size(); index++)
            {
                products.insertImage(id, imageIds.get(index), index + 1, operator);
            }
        }
    }

    private Map<Long, List<Long>> imageIds(List<Long> productIds)
    {
        return productIds.isEmpty() ? Map.of() : products.images(productIds).stream()
            .collect(Collectors.groupingBy(ProductImage::productId,
                Collectors.mapping(ProductImage::assetId, Collectors.toList())));
    }

    private ProductDetails details(Product product, Map<Long, Category> indexed, Map<Long, List<Long>> imageIds,
            List<Product> related)
    {
        return new ProductDetails(product, path(indexed, product.categoryId()), imageIds.getOrDefault(product.id(), List.of()), related);
    }

    private Map<Long, Category> categoryIndex()
    {
        return categories.list().stream().collect(Collectors.toMap(Category::id, Function.identity()));
    }

    private List<Category> path(Map<Long, Category> indexed, long categoryId)
    {
        List<Category> path = new ArrayList<>();
        for (Category current = indexed.get(categoryId); current != null; current = indexed.get(current.parentId()))
        {
            path.add(current);
        }
        Collections.reverse(path);
        return path;
    }

    private List<Long> descendants(Map<Long, Category> indexed, Long id)
    {
        if (id == null)
        {
            return null;
        }
        return indexed.values().stream().filter(category -> path(indexed, category.id()).stream()
            .anyMatch(ancestor -> ancestor.id() == id)).map(Category::id).toList();
    }

    private boolean visible(Map<Long, Category> indexed, long id)
    {
        List<Category> path = path(indexed, id);
        return !path.isEmpty() && path.get(0).parentId() == 0 && path.stream().allMatch(category -> category.status() == 0);
    }

    private Product requireProduct(long id, boolean publicView)
    {
        Product product = products.find(id);
        if (product == null || publicView && product.status() == DRAFT)
        {
            throw new ApiException(404, publicView ? "PRODUCT_NOT_FOUND" : "NOT_FOUND", "产品不存在");
        }
        if (publicView && product.status() == UNPUBLISHED)
        {
            throw new ApiException(404, "PRODUCT_UNPUBLISHED", "该产品已下架");
        }
        return product;
    }

    private void requireVersion(Product product, long version)
    {
        if (version != product.version())
        {
            throw stale(product);
        }
    }

    private void requireSaved(int affected, Product current)
    {
        if (affected != 1)
        {
            throw stale(current);
        }
    }

    private ApiException stale(Product product)
    {
        return new ApiException(409, "STALE_VERSION", "记录已更新，请重新读取", Map.of("currentVersion", product.version()));
    }

    private ApiException invalidStatus()
    {
        return new ApiException(409, "INVALID_PRODUCT_STATUS", "当前产品状态不允许该操作");
    }

    private ApiException unavailableCategory()
    {
        return new ApiException(404, "CATEGORY_UNAVAILABLE", "分类不存在或已停用");
    }

    public record Page<T>(List<T> rows, long total)
    {
    }

    public record ProductDetails(Product product, List<Category> path, List<Long> images, List<Product> related)
    {
    }

    public record HomeGroup(Category category, List<Product> products)
    {
    }
}
