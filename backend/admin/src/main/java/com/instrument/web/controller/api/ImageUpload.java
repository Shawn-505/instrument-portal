package com.instrument.web.controller.api;

import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.springframework.web.multipart.MultipartFile;
import com.instrument.common.exception.ApiException;

record ImageUpload(String extension, String contentType)
{
    static ImageUpload inspect(MultipartFile file, int maxBytes)
    {
        if (file.isEmpty())
        {
            throw new ApiException(400, "BAD_REQUEST", "请选择图片");
        }
        if (file.getSize() > maxBytes)
        {
            throw new ApiException(413, "FILE_TOO_LARGE", "图片超过单张大小限制");
        }
        try (var input = file.getInputStream(); var image = new MemoryCacheImageInputStream(input))
        {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(image);
            if (readers.hasNext())
            {
                ImageReader reader = readers.next();
                try
                {
                    String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                    if ("png".equals(format) || "jpeg".equals(format))
                    {
                        reader.setInput(image);
                        reader.getWidth(0);
                        reader.getHeight(0);
                        return "png".equals(format) ? new ImageUpload(".png", "image/png") : new ImageUpload(".jpg", "image/jpeg");
                    }
                }
                finally
                {
                    reader.dispose();
                }
            }
        }
        catch (IOException ignored)
        {
            // Treat unreadable image metadata like an unsupported format.
        }
        throw new ApiException(415, "UNSUPPORTED_MEDIA", "请上传 JPG 或 PNG 图片");
    }
}
