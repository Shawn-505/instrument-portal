package com.instrument.web.controller.api;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.core.type.TypeReference;
import com.instrument.common.annotation.Log;
import com.instrument.common.core.domain.ApiResponse;
import com.instrument.common.enums.BusinessType;
import com.instrument.common.exception.ApiException;
import com.instrument.common.utils.ApiIds;
import com.instrument.common.utils.SecurityUtils;
import com.instrument.portal.domain.Category;
import com.instrument.portal.domain.CategoryFields;
import com.instrument.portal.domain.PortalAsset;
import com.instrument.portal.service.CategoryService;
import com.instrument.portal.service.CategoryService.Node;

@RestController
public class CatalogCategoryController
{
    private final CategoryService categories;
    private final CatalogReadCache cache;

    public CatalogCategoryController(CategoryService categories, CatalogReadCache cache)
    {
        this.categories = categories;
        this.cache = cache;
    }

    @GetMapping("/api/public/categories")
    public ApiResponse<List<PublicCategory>> publicTree(HttpServletResponse response)
    {
        response.setHeader("Cache-Control", "no-store");
        return ApiResponse.ok(cache.get("categories", new TypeReference<List<PublicCategory>>() {},
            () -> categories.publicTree().stream().map(PublicCategory::from).toList()));
    }

    @GetMapping("/api/admin/catalog/categories/tree")
    @PreAuthorize("@ss.hasPermi('catalog:category:list')")
    public ApiResponse<List<AdminCategory>> tree(@RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status)
    {
        if (keyword != null && keyword.length() > 50 || status != null && status != 0 && status != 1)
        {
            throw new ApiException(400, "BAD_REQUEST", "分类查询条件无效");
        }
        return ApiResponse.ok(categories.adminTree(keyword, status).stream().map(AdminCategory::from).toList());
    }

    @GetMapping("/api/admin/catalog/categories/{id}")
    @PreAuthorize("@ss.hasPermi('catalog:category:query')")
    public ApiResponse<AdminCategory> detail(@PathVariable String id)
    {
        return ApiResponse.ok(AdminCategory.from(categories.detail(ApiIds.parse(id))));
    }

    @PostMapping("/api/admin/catalog/categories")
    @PreAuthorize("@ss.hasPermi('catalog:category:add')")
    @Log(title = "产品分类", businessType = BusinessType.INSERT)
    public ApiResponse<Map<String, String>> create(@Valid @RequestBody Create request)
    {
        CategoryFields fields = new CategoryFields(request.name().trim(), request.nodeType(), request.orderNum(),
            request.icon(), optionalId(request.coverAssetId()), request.remark());
        long id = categories.create(parentId(request.parentId()), fields, SecurityUtils.getUsername());
        return ApiResponse.ok(Map.of("id", Long.toString(id)));
    }

    @PutMapping("/api/admin/catalog/categories/{id}")
    @PreAuthorize("@ss.hasPermi('catalog:category:edit')")
    @Log(title = "产品分类", businessType = BusinessType.UPDATE)
    public ApiResponse<Map<String, Integer>> update(@PathVariable String id, @Valid @RequestBody Edit request)
    {
        CategoryFields fields = new CategoryFields(request.name.trim(), request.nodeType, request.orderNum,
            request.icon, optionalId(request.coverAssetId), request.remark);
        return affected(categories.update(ApiIds.parse(id), fields, request.coverSupplied, SecurityUtils.getUsername()));
    }

    @PutMapping("/api/admin/catalog/categories/{id}/status")
    @PreAuthorize("@ss.hasPermi('catalog:category:status')")
    @Log(title = "产品分类", businessType = BusinessType.UPDATE)
    public ApiResponse<Map<String, Integer>> changeStatus(@PathVariable String id, @Valid @RequestBody Status status)
    {
        return affected(categories.changeStatus(ApiIds.parse(id), status.status(), SecurityUtils.getUsername()));
    }

    @PutMapping("/api/admin/catalog/categories/{id}/position")
    @PreAuthorize("@ss.hasPermi('catalog:category:edit')")
    @Log(title = "产品分类", businessType = BusinessType.UPDATE)
    public ApiResponse<Map<String, Integer>> move(@PathVariable String id, @Valid @RequestBody Position position)
    {
        return affected(categories.move(ApiIds.parse(id), parentId(position.targetParentId()),
            ApiIds.parseDistinct(position.orderedIds()), SecurityUtils.getUsername()));
    }

    @DeleteMapping("/api/admin/catalog/categories/{id}")
    @PreAuthorize("@ss.hasPermi('catalog:category:remove')")
    @Log(title = "产品分类", businessType = BusinessType.DELETE)
    public ApiResponse<Map<String, Integer>> delete(@PathVariable String id)
    {
        return affected(categories.delete(ApiIds.parse(id), SecurityUtils.getUsername()));
    }

    private static ApiResponse<Map<String, Integer>> affected(int count)
    {
        return ApiResponse.ok(Map.of("affected", count));
    }

    private static long parentId(String value)
    {
        return "0".equals(value) ? 0 : ApiIds.parse(value);
    }

    private static Long optionalId(String value)
    {
        return value == null ? null : ApiIds.parse(value);
    }

    private static OffsetDateTime localTime(LocalDateTime utc)
    {
        return utc == null ? null : utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(ZoneId.of("Asia/Shanghai"))
            .toOffsetDateTime();
    }

    public record Create(@NotBlank String parentId, @NotBlank @Size(max = 50) String name,
        @NotBlank @Pattern(regexp = "[MC]") String nodeType, @Min(0) Integer orderNum, @Size(max = 100) String icon,
        String coverAssetId, @Size(max = 200) String remark)
    {
    }

    public static class Edit
    {
        @NotBlank
        @Size(max = 50)
        public String name;
        @NotBlank
        @Pattern(regexp = "[MC]")
        public String nodeType;
        @Min(0)
        public Integer orderNum;
        @Size(max = 100)
        public String icon;
        @Size(max = 200)
        public String remark;
        private String coverAssetId;
        private boolean coverSupplied;

        @JsonSetter("coverAssetId")
        public void setCoverAssetId(String coverAssetId)
        {
            this.coverAssetId = coverAssetId;
            this.coverSupplied = true;
        }
    }

    public record Status(@NotNull @Min(0) @Max(1) Integer status)
    {
    }

    public record Position(@NotBlank String targetParentId, @NotEmpty List<String> orderedIds)
    {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AdminCategory(String id, String parentId, String name, String nodeType, int orderNum, String icon,
        String coverAssetId, String coverUrl, int status, String remark, OffsetDateTime createTime,
        OffsetDateTime updateTime, List<AdminCategory> children)
    {
        static AdminCategory from(Node node)
        {
            Category category = node.value();
            Long cover = category.coverAssetId();
            return new AdminCategory(Long.toString(category.id()), Long.toString(category.parentId()),
                category.name(), category.nodeType(), category.orderNum(), category.icon(),
                cover == null ? null : cover.toString(), cover == null ? null : PortalAsset.adminUrl(cover),
                category.status(), category.remark(), localTime(category.createTime()), localTime(category.updateTime()),
                node.children().stream().map(AdminCategory::from).toList());
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PublicCategory(String id, String name, String nodeType, String icon, String coverUrl,
        List<PublicCategory> children)
    {
        static PublicCategory from(Node node)
        {
            Category category = node.value();
            return new PublicCategory(Long.toString(category.id()), category.name(), category.nodeType(),
                category.icon(), category.coverAssetId() == null ? null : PortalAsset.publicUrl(category.coverAssetId()),
                node.children().stream().map(PublicCategory::from).toList());
        }
    }
}
