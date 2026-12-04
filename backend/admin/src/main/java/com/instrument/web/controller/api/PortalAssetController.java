package com.instrument.web.controller.api;

import java.io.IOException;
import java.util.Arrays;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import com.instrument.common.annotation.Log;
import com.instrument.common.core.domain.ApiResponse;
import com.instrument.common.enums.BusinessType;
import com.instrument.common.exception.ApiException;
import com.instrument.common.utils.ApiIds;
import com.instrument.common.utils.SecurityUtils;
import com.instrument.portal.domain.PortalAsset;
import com.instrument.portal.domain.PortalAsset.Purpose;
import com.instrument.portal.service.PortalAssetService;

@RestController
public class PortalAssetController
{
    private static final int MAX_BYTES = 5 * 1024 * 1024;

    private final PortalAssetService assets;

    public PortalAssetController(PortalAssetService assets)
    {
        this.assets = assets;
    }

    @PostMapping("/api/admin/assets/images")
    @Log(title = "门户图片", businessType = BusinessType.INSERT, isSaveRequestData = false)
    public ApiResponse<UploadResult> upload(@RequestParam("file") MultipartFile file,
        @RequestParam("purpose") Purpose purpose) throws IOException
    {
        String prefix = permissionPrefix(purpose);
        requirePermission(prefix + ":add", prefix + ":edit");
        ImageUpload image = ImageUpload.inspect(file, MAX_BYTES);
        try (var input = file.getInputStream())
        {
            PortalAsset asset = assets.store(purpose, image.extension(), image.contentType(), file.getSize(), input,
                SecurityUtils.getUserId(), SecurityUtils.getUsername());
            return ApiResponse.ok(new UploadResult(Long.toString(asset.id()), PortalAsset.adminUrl(asset.id()),
                asset.mimeType(), asset.sizeBytes()));
        }
    }

    @GetMapping("/api/admin/assets/images/{id}")
    public ResponseEntity<Resource> adminContent(@PathVariable String id) throws IOException
    {
        requirePermission("catalog:category:add", "catalog:category:edit", "catalog:category:query",
            "catalog:product:add", "catalog:product:edit", "catalog:product:query", "catalog:product:preview");
        PortalAsset asset = assets.find(ApiIds.parse(id), false);
        String prefix = permissionPrefix(asset.purpose());
        if (asset.purpose() == Purpose.CATEGORY_COVER)
        {
            requirePermission(prefix + ":add", prefix + ":edit", prefix + ":query");
        }
        else
        {
            requirePermission(prefix + ":add", prefix + ":edit", prefix + ":query", prefix + ":preview");
        }
        return image(asset);
    }

    @GetMapping("/api/public/assets/images/{id}")
    public ResponseEntity<Resource> publicContent(@PathVariable String id) throws IOException
    {
        return image(assets.find(ApiIds.parse(id), true));
    }

    private ResponseEntity<Resource> image(PortalAsset asset) throws IOException
    {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(asset.mimeType())).contentLength(asset.sizeBytes())
            .cacheControl(CacheControl.noStore()).body(assets.content(asset));
    }

    private String permissionPrefix(Purpose purpose)
    {
        return purpose == Purpose.CATEGORY_COVER ? "catalog:category" : "catalog:product";
    }

    private void requirePermission(String... anyOf)
    {
        if (Arrays.stream(anyOf).noneMatch(SecurityUtils::hasPermi))
        {
            throw new ApiException(403, "FORBIDDEN", "没有权限访问该用途的图片");
        }
    }

    public record UploadResult(String assetId, String previewUrl, String contentType, long sizeBytes)
    {
    }
}
