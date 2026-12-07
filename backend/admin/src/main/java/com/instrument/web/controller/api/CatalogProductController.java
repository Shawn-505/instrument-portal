package com.instrument.web.controller.api;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.type.TypeReference;
import com.instrument.common.annotation.Log;
import com.instrument.common.core.domain.ApiPage;
import com.instrument.common.core.redis.RedisCache;
import com.instrument.common.core.domain.ApiResponse;
import com.instrument.common.enums.BusinessType;
import com.instrument.common.exception.ApiException;
import com.instrument.common.utils.ApiIds;
import com.instrument.common.utils.SecurityUtils;
import com.instrument.portal.domain.Category;
import com.instrument.portal.domain.PortalAsset;
import com.instrument.portal.domain.Product;
import com.instrument.portal.domain.ProductFields;
import com.instrument.portal.service.ProductService;
import com.instrument.portal.service.ProductService.ProductDetails;

@RestController
public class CatalogProductController
{
    private static final String ADMIN = "/api/admin/catalog/products";
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private static final Logger log = LoggerFactory.getLogger(CatalogProductController.class);
    private static final int PUBLIC_SEARCH_PER_MINUTE = 240;

    private final ProductService products;
    private final CatalogReadCache cache;
    private final RedisCache redis;

    public CatalogProductController(ProductService products, CatalogReadCache cache, RedisCache redis)
    {
        this.products = products;
        this.cache = cache;
        this.redis = redis;
    }

    @GetMapping(ADMIN)
    @PreAuthorize("@ss.hasPermi('catalog:product:list')")
    public ApiPage<AdminProduct> list(@Valid @ModelAttribute Filter filter,
        @RequestParam(defaultValue = "1") int pageNum, @RequestParam(defaultValue = "10") int pageSize)
    {
        if (pageNum < 1 || !List.of(10, 20, 50).contains(pageSize))
        {
            throw new ApiException(400, "BAD_REQUEST", "页码从 1 开始，每页支持 10、20 或 50 条");
        }
        if (filter.startDate() != null && filter.endDate() != null && filter.startDate().isAfter(filter.endDate()))
        {
            throw new ApiException(400, "BAD_REQUEST", "开始日期不能晚于结束日期");
        }
        var page = products.adminList(optionalId(filter.categoryId()), filter.name(), filter.status(),
            startOfDay(filter.startDate()), startOfDay(filter.endDate() == null ? null : filter.endDate().plusDays(1)),
            pageNum, pageSize);
        return ApiPage.ok(page.rows().stream().map(item -> AdminProduct.from(item, false)).toList(), page.total());
    }

    @GetMapping(ADMIN + "/{id}")
    @PreAuthorize("@ss.hasPermi('catalog:product:query')")
    public ApiResponse<AdminProduct> detail(@PathVariable String id)
    {
        return ApiResponse.ok(AdminProduct.from(products.adminDetail(ApiIds.parse(id)), true));
    }

    @GetMapping(ADMIN + "/{id}/preview")
    @PreAuthorize("@ss.hasPermi('catalog:product:query')")
    public ApiResponse<ProductPage> preview(@PathVariable String id)
    {
        return ApiResponse.ok(ProductPage.from(products.adminDetail(ApiIds.parse(id)), false));
    }

    @PostMapping(ADMIN)
    @PreAuthorize("@ss.hasPermi('catalog:product:add')")
    @Log(title = "产品管理", businessType = BusinessType.INSERT)
    public ApiResponse<Map<String, Object>> create(@Valid @RequestBody ProductRequest request)
    {
        long id = products.create(request.fields(), SecurityUtils.getUsername());
        return ApiResponse.ok(Map.of("id", Long.toString(id), "version", 1));
    }

    @PutMapping(ADMIN + "/{id}")
    @PreAuthorize("@ss.hasPermi('catalog:product:edit')")
    @Log(title = "产品管理", businessType = BusinessType.UPDATE)
    public ApiResponse<Map<String, Integer>> update(@PathVariable String id, @Valid @RequestBody ProductRequest request)
    {
        if (request.version() == null)
        {
            throw new ApiException(400, "BAD_REQUEST", "请提供产品版本");
        }
        return affected(products.update(ApiIds.parse(id), request.version(), request.fields(), SecurityUtils.getUsername()));
    }

    @PutMapping(ADMIN + "/{id}/status")
    @Log(title = "产品发布", businessType = BusinessType.UPDATE)
    public ApiResponse<Map<String, Integer>> status(@PathVariable String id, @Valid @RequestBody Status request)
    {
        String permission = request.status() == 1 ? "catalog:product:publish" : "catalog:product:unpublish";
        if (!SecurityUtils.hasPermi(permission))
        {
            throw new ApiException(403, "FORBIDDEN", "没有权限执行当前发布操作");
        }
        return affected(products.changeStatus(ApiIds.parse(id), request.version(), request.status(),
            SecurityUtils.getUserId(), SecurityUtils.getUsername()));
    }

    @DeleteMapping(ADMIN + "/{id}")
    @PreAuthorize("@ss.hasPermi('catalog:product:remove')")
    @Log(title = "产品管理", businessType = BusinessType.DELETE)
    public ApiResponse<Map<String, Integer>> delete(@PathVariable String id)
    {
        return affected(products.delete(List.of(ApiIds.parse(id)), SecurityUtils.getUsername()));
    }

    @PostMapping(ADMIN + "/batch-delete")
    @PreAuthorize("@ss.hasPermi('catalog:product:remove')")
    @Log(title = "产品管理", businessType = BusinessType.DELETE)
    public ApiResponse<Map<String, Integer>> batchDelete(@Valid @RequestBody Batch request)
    {
        return affected(products.delete(ApiIds.parseDistinct(request.ids()), SecurityUtils.getUsername()));
    }

    @GetMapping("/api/public/products")
    public ApiPage<Card> publicList(@RequestParam(required = false) String categoryId,
        @RequestParam(required = false) String keyword, @RequestParam(defaultValue = "1") int pageNum,
        HttpServletRequest request, HttpServletResponse response)
    {
        if (pageNum < 1 || keyword != null && keyword.length() > 100)
        {
            throw new ApiException(400, "BAD_REQUEST", "产品搜索条件无效");
        }
        limitPublicSearch(request.getRemoteAddr());
        response.setHeader("Cache-Control", "no-store");
        var page = products.publicList(optionalId(categoryId), keyword == null ? null : keyword.trim(), pageNum);
        return ApiPage.ok(page.rows().stream().map(Card::from).toList(), page.total());
    }

    @GetMapping("/api/public/products/{id}")
    public ApiResponse<ProductPage> publicDetail(@PathVariable String id, HttpServletResponse response)
    {
        response.setHeader("Cache-Control", "no-store");
        long productId = ApiIds.parse(id);
        return ApiResponse.ok(cache.get("product:" + productId, new TypeReference<ProductPage>() {},
            () -> ProductPage.from(products.publicDetail(productId), true)));
    }

    @GetMapping("/api/public/home/product-groups")
    public ApiResponse<List<HomeGroup>> homeGroups(HttpServletResponse response)
    {
        response.setHeader("Cache-Control", "no-store");
        return ApiResponse.ok(cache.get("home", new TypeReference<List<HomeGroup>>() {},
            () -> products.homeGroups().stream().map(group -> new HomeGroup(Long.toString(group.category().id()),
                group.category().name(), group.products().stream().map(Card::from).toList())).toList()));
    }

    /**
     * 公开搜索直查数据库，按 IP 做宽松限流防止穿透；Redis 不可用时放行，保持目录可浏览。
     */
    private void limitPublicSearch(String ip)
    {
        String key = "catalog_public_search_rate:" + ip;
        long count;
        try
        {
            count = redis.incrementWindow(key, 60);
        }
        catch (RuntimeException error)
        {
            log.warn("官网搜索限流不可用，放行请求");
            return;
        }
        if (count > PUBLIC_SEARCH_PER_MINUTE)
        {
            throw new ApiException(429, "RATE_LIMITED", "搜索过于频繁，请稍后再试",
                Map.of("retryAfter", Math.max(redis.getExpire(key), 1)));
        }
    }

    private static ApiResponse<Map<String, Integer>> affected(int value)
    {
        return ApiResponse.ok(Map.of("affected", value));
    }

    private static Long optionalId(String text)
    {
        return text == null ? null : ApiIds.parse(text);
    }

    private static LocalDateTime startOfDay(LocalDate day)
    {
        return day == null ? null : day.atStartOfDay(BUSINESS_ZONE).withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime();
    }

    private static OffsetDateTime businessTime(LocalDateTime time)
    {
        return time == null ? null : time.atOffset(ZoneOffset.UTC).atZoneSameInstant(BUSINESS_ZONE).toOffsetDateTime();
    }

    private static List<Breadcrumb> breadcrumbs(List<Category> path)
    {
        return path.stream().map(category -> new Breadcrumb(Long.toString(category.id()), category.name())).toList();
    }

    public record ProductRequest(@NotBlank String categoryId, @NotBlank @Size(min = 2, max = 100) String name,
        @Size(max = 200) String subTitle, @NotBlank String mainAssetId, @Size(max = 20) List<String> detailAssetIds,
        @Min(0) Integer sortNum, @Size(max = 200) String remark, boolean confirmDuplicateName, @Min(1) Long version)
    {
        ProductFields fields()
        {
            List<Long> details = detailAssetIds == null ? null : detailAssetIds.isEmpty()
                ? List.of() : ApiIds.parseDistinct(detailAssetIds);
            return new ProductFields(ApiIds.parse(categoryId), name.trim(), subTitle, ApiIds.parse(mainAssetId),
                details, sortNum, remark, confirmDuplicateName);
        }
    }

    public record Filter(String categoryId, @Size(max = 100) String name, @Min(0) @Max(2) Integer status,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate)
    {
    }

    public record Status(@NotNull @Min(1) @Max(2) Integer status, @NotNull @Min(1) Long version)
    {
    }

    public record Batch(@NotEmpty List<String> ids)
    {
    }

    public record Breadcrumb(String id, String name)
    {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AdminProduct(String id, String categoryId, String name, String subTitle, String mainImageUrl, int status,
        long version, List<Breadcrumb> categoryPath, int detailImageCount, int sortNum, OffsetDateTime publishedAt,
        OffsetDateTime unpublishedAt, OffsetDateTime createTime, OffsetDateTime updateTime, String mainAssetId,
        List<String> detailAssetIds, List<String> detailImageUrls, String remark)
    {
        static AdminProduct from(ProductDetails item, boolean full)
        {
            Product product = item.product();
            return new AdminProduct(Long.toString(product.id()), Long.toString(product.categoryId()), product.name(),
                product.subTitle(), PortalAsset.adminUrl(product.mainAssetId()), product.status(), product.version(),
                breadcrumbs(item.path()), item.images().size(), product.sortNum(), businessTime(product.publishedAt()),
                businessTime(product.unpublishedAt()), businessTime(product.createTime()), businessTime(product.updateTime()),
                full ? Long.toString(product.mainAssetId()) : null,
                full ? item.images().stream().map(String::valueOf).toList() : null,
                full ? item.images().stream().map(PortalAsset::adminUrl).toList() : null,
                full ? product.remark() : null);
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ProductPage(String id, String categoryId, String name, String subTitle, String mainImageUrl,
        List<Breadcrumb> categoryPath, List<String> detailImageUrls, List<Card> relatedProducts)
    {
        static ProductPage from(ProductDetails item, boolean publicView)
        {
            Product product = item.product();
            return new ProductPage(Long.toString(product.id()), Long.toString(product.categoryId()), product.name(),
                product.subTitle(), publicView ? PortalAsset.publicUrl(product.mainAssetId()) : PortalAsset.adminUrl(product.mainAssetId()),
                breadcrumbs(item.path()), item.images().stream()
                    .map(id -> publicView ? PortalAsset.publicUrl(id) : PortalAsset.adminUrl(id)).toList(),
                item.related().stream().map(Card::from).toList());
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Card(String id, String categoryId, String name, String subTitle, String mainImageUrl)
    {
        static Card from(Product product)
        {
            return new Card(Long.toString(product.id()), Long.toString(product.categoryId()), product.name(),
                product.subTitle(), PortalAsset.publicUrl(product.mainAssetId()));
        }
    }

    public record HomeGroup(String categoryId, String categoryName, List<Card> products)
    {
    }
}
