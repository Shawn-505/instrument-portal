package com.instrument.web.controller.api;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import com.instrument.common.annotation.Log;
import com.instrument.common.config.InstrumentConfig;
import com.instrument.common.core.domain.ApiResponse;
import com.instrument.common.enums.BusinessType;

@RestController
public class AdminAvatarController
{
    private static final int MAX_BYTES = 2 * 1024 * 1024;

    @PostMapping("/api/admin/assets/avatars")
    @PreAuthorize("@ss.hasAnyPermi('system:user:add,system:user:edit')")
    @Log(title = "用户头像", businessType = BusinessType.INSERT, isSaveRequestData = false)
    public ApiResponse<Avatar> upload(@RequestParam("file") MultipartFile file) throws IOException
    {
        ImageUpload image = ImageUpload.inspect(file, MAX_BYTES);
        String filename = UUID.randomUUID() + image.extension();
        Path directory = Files.createDirectories(Path.of(InstrumentConfig.getAvatarPath()));
        Path target = directory.resolve(filename);
        try (var input = file.getInputStream())
        {
            Files.copy(input, target);
        }
        catch (IOException error)
        {
            Files.deleteIfExists(target);
            throw error;
        }
        return ApiResponse.ok(new Avatar("/profile/avatar/" + filename, image.contentType(), file.getSize()));
    }

    public record Avatar(String url, String contentType, long sizeBytes)
    {
    }
}
