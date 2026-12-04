package com.instrument.portal.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import com.instrument.common.config.InstrumentConfig;
import com.instrument.common.exception.ApiException;
import com.instrument.portal.domain.PortalAsset;
import com.instrument.portal.domain.PortalAsset.Purpose;
import com.instrument.portal.mapper.AssetMapper;

@Service
public class PortalAssetService
{
    private static final Logger log = LoggerFactory.getLogger(PortalAssetService.class);

    private final AssetMapper assets;
    private final String storagePath;

    public PortalAssetService(AssetMapper assets, @Value("${portal.assets.storage-path:}") String storagePath)
    {
        this.assets = assets;
        this.storagePath = storagePath;
    }

    @Transactional(rollbackFor = IOException.class)
    public PortalAsset store(Purpose purpose, String extension, String contentType, long size, InputStream input,
            long uploaderId, String operator) throws IOException
    {
        String key = UUID.randomUUID() + extension;
        Path path = assetPath(key, true);
        try
        {
            Files.copy(input, path);
        }
        catch (IOException error)
        {
            Files.deleteIfExists(path);
            throw error;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization()
        {
            @Override
            public void afterCompletion(int status)
            {
                if (status == STATUS_ROLLED_BACK)
                {
                    try
                    {
                        Files.deleteIfExists(path);
                    }
                    catch (IOException error)
                    {
                        log.warn("无法清理已回滚的图片文件 {}", key, error);
                    }
                }
            }
        });
        assets.insert(new PortalAsset(0, key, purpose, contentType, size, uploaderId), operator);
        return new PortalAsset(assets.lastId(), key, purpose, contentType, size, uploaderId);
    }

    public PortalAsset find(long id, boolean publicView)
    {
        PortalAsset asset = publicView ? assets.findPublic(id) : assets.find(id);
        if (asset == null)
        {
            throw new ApiException(404, "NOT_FOUND", "图片资源不存在或不可访问");
        }
        return asset;
    }

    public Resource content(PortalAsset asset) throws IOException
    {
        Path path = assetPath(asset.objectKey(), false);
        if (!Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS))
        {
            throw new ApiException(404, "NOT_FOUND", "图片文件不存在");
        }
        return new FileSystemResource(path);
    }

    private Path assetPath(String key, boolean createDirectory) throws IOException
    {
        if (!key.matches("[0-9a-f-]{36}\\.(?:png|jpg)"))
        {
            throw new ApiException(404, "NOT_FOUND", "图片资源不可用");
        }
        Path profile = Path.of(InstrumentConfig.getProfile()).toAbsolutePath().normalize();
        Path root = storagePath.isBlank() ? profile.resolveSibling("portal-objects")
            : Path.of(storagePath).toAbsolutePath().normalize();
        if (root.startsWith(profile))
        {
            throw new IllegalStateException("Portal assets storage must be outside instrument.profile");
        }
        if (createDirectory)
        {
            Files.createDirectories(root);
        }
        if (Files.exists(root) && Files.exists(profile) && root.toRealPath().startsWith(profile.toRealPath()))
        {
            throw new IllegalStateException("Portal assets storage must not resolve inside instrument.profile");
        }
        return root.resolve(key);
    }
}
